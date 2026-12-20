package com.ouac.app.agent.sandbox

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.ouac.app.device.DeviceController
import com.ouac.app.device.DeviceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * 真实 Linux 发行版沙盒管理器。
 *
 * 与轻量沙盒（SandboxEngine，仅路径隔离 + Android 自带 sh）不同，这里提供一个**真正的 Linux 用户态**：
 *  1. 从 assets 部署 proot 运行时（proot + loader + 动态库，移植自 Termux，GPLv2）
 *  2. 下载 Alpine minirootfs（musl + busybox，约 3-4MB）并解压到应用私有目录
 *  3. 通过 Shizuku 以 proot 挂载 rootfs，在里面运行真实的 /bin/sh、apk、coreutils 等
 *
 * 边界（诚实说明）：
 *  - proot 是用户态 chroot 模拟，不是内核级隔离；逃逸面由「危险命令黑名单 + 受限 bind 挂载」收敛。
 *  - 需在「可调试 / Root 模式 Shizuku」下运行，因为 shell 用户需读取应用私有目录里的二进制。
 *  - debug 包默认 debuggable，adb shell 可访问，故可正常工作；release 包需 root 模式 Shizuku。
 */
class DistroManager private constructor(private val context: Context, private val device: DeviceController) {

    /** 发行版安装状态 */
    enum class State { NOT_INSTALLED, DOWNLOADING, EXTRACTING, READY, FAILED }

    data class Status(
        val state: State,
        val message: String = "",
        val progress: Int = 0,
        val distroName: String = "Alpine Linux 3.20",
        val arch: String = ""
    )

    /** 架构映射：Android ABI → Termux proot 目录 / Alpine rootfs 名 */
    private data class Arch(val abi: String, val alpine: String, val label: String)

    private val arch: Arch by lazy {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        when {
            abi.startsWith("arm64") -> Arch("arm64-v8a", "aarch64", "ARM64")
            abi.startsWith("armeabi") -> Arch("armeabi-v7a", "armv7", "ARMv7")
            abi.startsWith("x86_64") -> Arch("x86_64", "x86_64", "x86_64")
            else -> Arch("x86_64", "x86_64", "x86")
        }
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences("distro", Context.MODE_PRIVATE)
    }

    /** 发行版根目录（应用私有，其它 App 无法访问） */
    val distroRoot: File by lazy { File(context.filesDir, "distro").apply { mkdirs() } }
    private val runtimeDir: File get() = File(distroRoot, "runtime")
    private val rootfsDir: File get() = File(distroRoot, "rootfs")
    private val tarball: File get() = File(distroRoot, "rootfs.tar.gz")

    private val alpineVersion = "3.20.3"
    private val rootfsUrl: String
        get() = "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/${arch.alpine}/" +
            "alpine-minirootfs-$alpineVersion-${arch.alpine}.tar.gz"

    private val client = OkHttpClient()

    /** 当前持久化状态 */
    fun status(): Status {
        val saved = loadState()
        val actuallyReady = runtimeDeployed() && rootfsInstalled()
        if (actuallyReady && saved.state != State.READY) {
            saveStatus(Status(State.READY, arch.label, 100, arch = arch.label))
            return Status(State.READY, arch.label, 100, arch = arch.label)
        }
        if (saved.state == State.READY && !actuallyReady) {
            saveStatus(Status(State.NOT_INSTALLED, "环境文件缺失，请重新安装", 0, arch = arch.label))
            return Status(State.NOT_INSTALLED, "环境文件缺失，请重新安装", 0, arch = arch.label)
        }
        return saved.copy(arch = arch.label)
    }

    private fun loadState(): Status {
        val name = prefs.getString("state", State.NOT_INSTALLED.name) ?: State.NOT_INSTALLED.name
        val state = try { State.valueOf(name) } catch (_: Exception) { State.NOT_INSTALLED }
        return Status(
            state = state,
            message = prefs.getString("message", "") ?: "",
            progress = prefs.getInt("progress", 0),
            arch = prefs.getString("arch", "") ?: ""
        )
    }

    private fun saveStatus(s: Status) {
        prefs.edit()
            .putString("state", s.state.name)
            .putString("message", s.message)
            .putInt("progress", s.progress)
            .putString("arch", s.arch)
            .apply()
    }

    private fun runtimeDeployed(): Boolean {
        val proot = File(runtimeDir, "proot")
        val loader = File(runtimeDir, "loader")
        val talloc = File(runtimeDir, "libtalloc.so.2")
        val shmem = File(runtimeDir, "libandroid-shmem.so")
        return proot.exists() && proot.length() > 0 && loader.exists() &&
            talloc.exists() && shmem.exists()
    }

    private fun rootfsInstalled(): Boolean {
        // bin/sh 是指向 /bin/busybox 的绝对路径符号链接，在宿主上会断链，不能用来判断
        val busybox = File(rootfsDir, "bin/busybox")
        val etc = File(rootfsDir, "etc")
        val loader = File(rootfsDir, "lib/ld-musl-${arch.alpine}.so.1").takeIf { it.exists() }
            ?: File(rootfsDir, "lib").listFiles()?.firstOrNull { it.name.startsWith("ld-musl") }
        return busybox.exists() && busybox.length() > 0 && etc.isDirectory && loader != null
    }

    /** 下载进度回调：stage 阶段名，percent 0-100 */
    suspend fun install(onProgress: (stage: String, percent: Int) -> Unit): Status = withContext(Dispatchers.IO) {
        try {
            saveStatus(Status(State.DOWNLOADING, "准备运行时…", 0, arch = arch.label))
            onProgress("部署 proot 运行时", 0)

            // 1) 从 assets 部署 proot 运行时到私有目录并赋可执行权限
            deployRuntime()
            onProgress("部署 proot 运行时", 100)

            // 2) 下载 Alpine minirootfs
            saveStatus(Status(State.DOWNLOADING, "下载 Alpine rootfs…", 0, arch = arch.label))
            onProgress("下载 Alpine rootfs", 0)
            downloadRootfs { pct ->
                onProgress("下载 Alpine rootfs", pct)
                saveStatus(Status(State.DOWNLOADING, "下载 Alpine rootfs…", pct, arch = arch.label))
            }

            // 3) 解压 rootfs
            saveStatus(Status(State.EXTRACTING, "解压文件系统…", 0, arch = arch.label))
            onProgress("解压文件系统", 0)
            if (rootfsDir.exists()) rootfsDir.deleteRecursively()
            rootfsDir.mkdirs()
            extractTarGz(tarball, rootfsDir)
            onProgress("解压文件系统", 100)

            // 4) 写入标志文件，完成
            val ok = runtimeDeployed() && rootfsInstalled()
            val result = if (ok) {
                Status(State.READY, "Alpine Linux ${alpineVersion} 已就绪（${arch.label}）", 100, arch = arch.label)
            } else {
                Status(State.FAILED, "环境校验失败：缺少关键文件", 0, arch = arch.label)
            }
            saveStatus(result)
            result
        } catch (e: Throwable) {
            val result = Status(State.FAILED, "安装失败：${e.javaClass.simpleName}: ${e.message}", 0, arch = arch.label)
            saveStatus(result)
            result
        }
    }

    /** 从 assets 复制 proot 二进制并 chmod +x */
    private fun deployRuntime() {
        runtimeDir.mkdirs()
        val files = listOf("proot", "loader", "loader32", "libtalloc.so.2", "libandroid-shmem.so")
        for (name in files) {
            val out = File(runtimeDir, name)
            try {
                val input: InputStream = context.assets.open("proot/${arch.abi}/$name")
                input.use { it.copyTo(FileOutputStream(out)) }
            } catch (_: Exception) {
                // loader32 在 32 位 ABI 不存在，属正常
                continue
            }
            // Java 层设置可执行位；部分 ROM 需要 shell chmod，执行时也会兜底
            out.setExecutable(true, false)
        }
        // 通过 Shizuku 兜底 chmod（确保 shell 用户可执行）
        try {
            device.executeProcess(
                arrayOf("/system/bin/chmod", "755", runtimeDir.absolutePath, runtimeDir.absolutePath + "/proot"),
                null, null
            )
        } catch (_: Throwable) { }
    }

    /** 流式下载 rootfs，带进度 */
    private suspend fun downloadRootfs(onProgress: (Int) -> Unit) {
        val request = Request.Builder().url(rootfsUrl).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body ?: throw IllegalStateException("响应体为空")
            val total = body.contentLength()
            val sink = FileOutputStream(tarball)
            body.byteStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var read: Int
                var downloaded = 0L
                var lastPct = -1
                while (input.read(buf).also { read = it } != -1) {
                    sink.write(buf, 0, read)
                    downloaded += read
                    if (total > 0) {
                        val pct = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) { onProgress(pct); lastPct = pct }
                    }
                }
            }
            sink.close()
        }
    }

    /** 解压 tar.gz：支持普通文件、目录、符号链接、GNU 长文件名 */
    private fun extractTarGz(tgz: File, dest: File) {
        val gz = GZIPInputStream(BufferedInputStream(FileInputStream(tgz)))
        val tar = TarInputStream(gz)
        tar.use { stream ->
            var pendingLongName: String? = null
            while (true) {
                val header = stream.nextEntry() ?: break
                var name = header.name
                if (pendingLongName != null) { name = pendingLongName!!; pendingLongName = null }
                // 归一化：去掉开头的 ./
                name = name.removePrefix("./")
                if (name.isEmpty() || name == ".") continue
                val target = File(dest, name).canonicalFile
                // 防目录逃逸
                if (!target.path.startsWith(dest.canonicalFile.path)) continue
                when (header.typeFlag) {
                    TarHeader.TYPE_DIR -> target.mkdirs()
                    TarHeader.TYPE_SYMLINK -> {
                        target.parentFile?.mkdirs()
                        try {
                            java.nio.file.Files.createSymbolicLink(
                                target.toPath(), java.nio.file.Paths.get(header.linkName)
                            )
                        } catch (_: Throwable) { }
                    }
                    TarHeader.TYPE_LONGNAME -> {
                        // GNU 长名字：内容即下一个条目的名字
                        pendingLongName = String(stream.readEntryBytes(), Charsets.UTF_8).trim('\u0000')
                    }
                    else -> {
                        target.parentFile?.mkdirs()
                        val out = FileOutputStream(target)
                        stream.copyEntryTo(out)
                        out.close()
                        // 还原 tar 权限位：mode 低 9 位为 rwxrwxrwx
                        val readable = (header.mode and 0x144) != 0
                        val writable = (header.mode and 0x092) != 0
                        val executable = (header.mode and 0x049) != 0
                        if (readable) target.setReadable(true, false)
                        if (writable) target.setWritable(true, false)
                        if (executable) target.setExecutable(true, false)
                    }
                }
            }
        }
        // 常见 busybox 软链兜底（防止部分 tar 实现未保留）
        val sh = File(rootfsDir, "bin/sh")
        if (!sh.exists()) {
            val busybox = File(rootfsDir, "bin/busybox")
            if (busybox.exists()) {
                busybox.setExecutable(true, false)
                try { java.nio.file.Files.createSymbolicLink(sh.toPath(), busybox.toPath()) } catch (_: Throwable) { }
            }
        }
    }

    /** 把中断残留的「下载中/解压中」状态重置为未安装，避免按钮永久禁用 */
    fun resetStale(): Status {
        val result = Status(State.NOT_INSTALLED, "已重置中断的安装，可重新下载", 0, arch = arch.label)
        saveStatus(result)
        return result
    }

    /** 是否已就绪 */
    fun isReady(): Boolean = status().state == State.READY && runtimeDeployed() && rootfsInstalled()

    /**
     * 在真实 Linux 发行版中执行命令。
     * 通过 proot 挂载 rootfs 并注入 musl 环境，运行 /bin/sh -c "command"。
     */
    fun execute(command: String): DeviceResult {
        if (!isReady()) {
            return DeviceResult.fail(
                "真实 Linux 发行版尚未安装。请到「AI 沙盒 → 发行版」标签下载安装 Alpine Linux。"
            )
        }
        val proot = File(runtimeDir, "proot").absolutePath
        val loader = File(runtimeDir, "loader").absolutePath
        val loader32 = File(runtimeDir, "loader32").absolutePath
        val root = rootfsDir.absolutePath

        val argv = mutableListOf(
            proot,
            "-r", root,                       // rootfs 根目录
            "-0",                             // 映射当前用户为 guest root
            "-b", "/dev:/dev",                // 绑定必要设备节点
            "-b", "/proc:/proc",
            "-b", "/sys:/sys",
            "-b", "/sdcard:/sdcard",          // 允许访问共享存储
            "-w", "/root",                    // guest 工作目录
            "/bin/sh", "-c", command
        )
        val env = mutableListOf(
            "PROOT_LOADER=$loader",
            "LD_LIBRARY_PATH=$runtimeDir",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "HOME=/root",
            "TERM=xterm",
            "TMPDIR=/tmp"
        )
        if (File(runtimeDir, "loader32").exists()) env.add("PROOT_LOADER_32=$loader32")

        // 优先用 app 自身进程执行：proot 位于本 app 私有目录，自身有完整执行权限，
        // 这正是 Termux 的做法，无需 Shizuku/shell 身份，从根源避免
        // "Cannot run program /data/user/0/... (Permission denied)"。
        val local = device.executeLocalProcess(argv.toTypedArray(), env.toTypedArray(), null)
        if (local.success) return local

        // 本地执行失败（个别 ROM 把私有目录挂载为 noexec）时，回退 Shizuku。
        // executeProcess 内部已有 run-as 兜底，可覆盖 shell 无法访问私有目录的情况。
        val viaShizuku = device.executeProcess(argv.toTypedArray(), env.toTypedArray(), null)
        if (viaShizuku.success) return viaShizuku

        // 两者都失败：返回本地的真实错误（更贴近 rootfs/proot 本身的问题），并附上 Shizuku 结果。
        val detail = local.error ?: local.output
        return DeviceResult.fail(
            "$detail\n[Shizuku 兜底] ${viaShizuku.error ?: viaShizuku.output}"
        )
    }

    /** 卸载发行版（保留运行时以便快速重装） */
    fun uninstall(): Status {
        try { tarball.delete() } catch (_: Throwable) { }
        try { rootfsDir.deleteRecursively() } catch (_: Throwable) { }
        val result = Status(State.NOT_INSTALLED, "发行版已卸载", 0, arch = arch.label)
        saveStatus(result)
        return result
    }

    /** 给 AI 的能力说明 */
    fun capabilityPrompt(): String = buildString {
        if (isReady()) {
            append("【真实 Linux 环境】当前已安装 Alpine Linux ${alpineVersion}（${arch.label}），")
            append("shell 工具在此发行版的 proot 沙盒中运行，可使用真实 /bin/sh、busybox、apk 包管理等。\n")
            append("这是用户态隔离环境，危险命令仍会被拦截，系统级操作请用专用工具。\n")
        } else {
            append("【真实 Linux 环境】尚未安装。可提示用户到「AI 沙盒 → 发行版」下载 Alpine Linux，")
            append("以获得完整的 apk 包管理与真实 Linux 用户态。当前 shell 在轻量沙盒中运行。\n")
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: DistroManager? = null
        fun get(context: Context, device: DeviceController): DistroManager =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: DistroManager(context.applicationContext, device).also { INSTANCE = it }
            }
    }
}

/** 极简 tar 头（GNU/USTAR 兼容） */
private data class TarHeader(
    val name: String,
    val mode: Int,
    val size: Long,
    val typeFlag: Byte,
    val linkName: String
) {
    companion object {
        const val TYPE_DIR: Byte = '5'.code.toByte()
        const val TYPE_SYMLINK: Byte = '2'.code.toByte()
        const val TYPE_LONGNAME: Byte = 'L'.code.toByte()
    }
}

/** 极简 tar 输入流：逐条目读取 header，提供条目字节流 */
private class TarInputStream(private val src: InputStream) : java.io.Closeable {
    private val buf = ByteArray(512)

    fun nextEntry(): TarHeader? {
        if (!readFully(buf, 0, 512)) return null
        // 全 0 块 → 结束
        if (buf.all { it == 0.toByte() }) return null
        val name = parseString(buf, 0, 100)
        val prefix = parseString(buf, 345, 155)
        val fullName = if (prefix.isNotBlank()) "$prefix/$name" else name
        val mode = parseOctal(buf, 100, 8).toInt()
        val size = parseOctal(buf, 124, 12)
        val typeFlag = buf[156]
        val linkName = parseString(buf, 157, 100)
        currentSize = size
        currentRead = 0
        return TarHeader(fullName, mode, size, typeFlag, linkName)
    }

    private var currentSize = 0L
    private var currentRead = 0L

    fun readEntryBytes(): ByteArray {
        val out = ByteArray(currentSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        var off = 0
        while (off < out.size) {
            val n = src.read(out, off, out.size - off)
            if (n <= 0) break
            off += n
        }
        skipPadding(currentSize)
        currentRead = currentSize
        return out
    }

    fun copyEntryTo(out: FileOutputStream) {
        val data = ByteArray(64 * 1024)
        var remaining = currentSize
        while (remaining > 0) {
            val n = src.read(data, 0, minOf(data.size.toLong(), remaining).toInt())
            if (n <= 0) break
            out.write(data, 0, n)
            remaining -= n
        }
        skipPadding(currentSize)
    }

    private fun skipPadding(size: Long) {
        val pad = (512 - (size % 512)) % 512
        var skipped = 0L
        while (skipped < pad) {
            val n = src.skip(pad - skipped)
            if (n <= 0) { src.read(); skipped++ } else skipped += n
        }
    }

    private fun readFully(b: ByteArray, off: Int, len: Int): Boolean {
        var o = off
        while (o < off + len) {
            val n = src.read(b, o, off + len - o)
            if (n <= 0) return false
            o += n
        }
        return true
    }

    private fun parseString(b: ByteArray, off: Int, len: Int): String {
        val end = (off until off + len).firstOrNull { b[it] == 0.toByte() } ?: (off + len)
        return String(b, off, end - off, Charsets.UTF_8)
    }

    private fun parseOctal(b: ByteArray, off: Int, len: Int): Long {
        var result = 0L
        for (i in off until off + len) {
            val c = b[i].toInt()
            if (c == 0 || c == 32) continue
            if (c in 48..55) result = result * 8 + (c - 48)
        }
        return result
    }

    override fun close() { src.close() }
}
