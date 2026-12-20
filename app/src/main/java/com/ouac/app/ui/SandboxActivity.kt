package com.ouac.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ouac.app.ui.theme.AppFonts
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.ouac.app.OuAApplication
import com.ouac.app.agent.sandbox.SandboxEngine
import com.ouac.app.ui.theme.OuACTheme
import kotlinx.coroutines.launch

class SandboxActivity : ComponentActivity() {

    private val sandbox by lazy {
        val app = application as OuAApplication
        app.deviceController.sandbox()
    }

    private val distro by lazy {
        val app = application as OuAApplication
        app.deviceController.distro()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vm = ViewModelProvider(this)[MainViewModel::class.java]
        setContent {
            val tm by vm.themeMode.collectAsState()
            val asd by vm.accentSeed.collectAsState()
            val ps by vm.paletteStyle.collectAsState()
            val pb by vm.pureBlack.collectAsState()
            OuACTheme(tm, asd, ps, pb) {
                SandboxScreen(
                    sandbox = sandbox,
                    distro = distro,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun SandboxScreen(
    sandbox: SandboxEngine,
    distro: com.ouac.app.agent.sandbox.DistroManager,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val green = Color(0xFF4ADE80)
    val dim = Color(0xFF9CA3AF)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 顶部标题栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            }
            Icon(Icons.Default.Terminal, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("AI 沙盒", fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                val envLabel = when (sandbox.activeMode()) {
                    "distro" -> "真实 Linux · Alpine（proot）"
                    else -> "轻量隔离环境"
                }
                Text(
                    "$envLabel · ${sandbox.root.absolutePath}",
                    fontSize = 10.sp, color = dim, maxLines = 1
                )
            }
        }

        TabRow(selectedTabIndex = tab) {
            listOf("终端", "文件", "审计", "发行版").forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) }
                )
            }
        }

        when (tab) {
            0 -> TerminalTab(sandbox, distro, green, dim)
            1 -> FileTab(sandbox, dim)
            2 -> AuditTab(sandbox, dim)
            3 -> DistroTab(sandbox, distro, dim)
        }
    }
}

@Composable
private fun TerminalTab(
    sandbox: SandboxEngine,
    distro: com.ouac.app.agent.sandbox.DistroManager,
    green: Color,
    dim: Color
) {
    val lines = remember { mutableStateListOf<TermLine>() }
    val inputState = remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    if (lines.isEmpty()) {
        val env = when (sandbox.activeMode()) {
            "distro" -> "真实 Linux（Alpine / proot）"
            else -> "轻量隔离 shell"
        }
        lines += TermLine("OuA.c Sandbox v1.2 — $env", green)
        lines += TermLine("输入 help 查看可用命令。危险命令与越界路径会被自动拦截。", dim)
        lines += TermLine("到「发行版」标签安装 Alpine 可获得完整 Linux 用户态与 apk 包管理。", dim)
        lines += TermLine("", dim)
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0B0E14))
                .padding(12.dp)
                .horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(lines) { line ->
                Text(line.text, color = line.color, fontSize = 12.sp, fontFamily = AppFonts.Mono)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputState.value,
                onValueChange = { newValue: String -> inputState.value = newValue },
                modifier = Modifier.weight(1f).height(56.dp),
                placeholder = { Text("输入命令…", fontFamily = AppFonts.Mono) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = AppFonts.Mono,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    submitSandboxCommand(inputState.value, lines, sandbox, distro, scope, green, dim)
                    inputState.value = ""
                })
            )
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.FloatingActionButton(
                onClick = {
                    submitSandboxCommand(inputState.value, lines, sandbox, distro, scope, green, dim)
                    inputState.value = ""
                },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.Send, "执行")
            }
        }
    }
}

data class TermLine(val text: String, val color: Color)

/** 检测输入是否为 Python 代码而非 shell 命令 */
private fun looksLikePython(cmd: String): Boolean {
    val t = cmd.trim()
    if (t.isEmpty()) return false
    // 已经是显式 shell 调用则不算
    if (Regex("""^(python3?|node|sh|bash)\b""").containsMatchIn(t)) return false
    return Regex(
        """^(print\s*\(|import\s+\w|from\s+\w+\s+import|def\s+\w+\s*\(|class\s+\w+|for\s+\w+\s+in\s+|while\s+|if\s+__name__|lambda\s+|\[.*\]\s*$|\{.*\}\s*$)"""
    ).containsMatchIn(t)
}

/** 提交一条终端命令（普通函数，避免 Composable lambda 内的类型推断问题） */
private fun submitSandboxCommand(
    cmd: String,
    lines: androidx.compose.runtime.snapshots.SnapshotStateList<TermLine>,
    sandbox: SandboxEngine,
    distro: com.ouac.app.agent.sandbox.DistroManager,
    scope: kotlinx.coroutines.CoroutineScope,
    green: Color,
    dim: Color
) {
    if (cmd.isBlank()) return
    lines += TermLine("${sandbox.currentDir()} $ cmd", green)
    when (cmd.trim()) {
        "help" -> {
            lines += TermLine("内建：cd <dir>、pwd、clear、help", dim)
            lines += TermLine("shell 命令：ls cat echo mkdir touch cp mv rm grep find head tail date uname 等", dim)
            lines += TermLine("Python：直接输入 print(\"Hello\") 等代码，自动在 Alpine 中用 python3 运行", dim)
        }
        "clear" -> lines.clear()
        else -> {
            // 智能识别：Python 代码走 CodeRunner（自动装 python3），其余走 shell
            if (looksLikePython(cmd)) {
                if (!distro.isReady()) {
                    lines += TermLine("运行 Python 需先安装 Linux 环境：切到「发行版」标签下载 Alpine。", Color(0xFFFBBF24))
                } else {
                    lines += TermLine("检测到 Python 代码，正在 Alpine 中运行…", Color(0xFFFBBF24))
                    scope.launch {
                        val r = CodeRunner.run(distro, "python", cmd)
                        val color = if (r.success) Color(0xFFE5E7EB) else Color(0xFFF87171)
                        r.output.lines().forEach { l -> lines += TermLine(l, color) }
                        lines += TermLine("", dim)
                    }
                }
            } else {
                val r = sandbox.execute(cmd)
                if (r.blocked) {
                    lines += TermLine("⛔ ${r.reason}", Color(0xFFF87171))
                } else {
                    val color = if (r.success) Color(0xFFE5E7EB) else Color(0xFFF87171)
                    r.output.lines().forEach { l -> lines += TermLine(l, color) }
                }
            }
        }
    }
    lines += TermLine("", dim)
}

@Composable
private fun FileTab(sandbox: SandboxEngine, dim: Color) {
    var path by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(sandbox.listDir("")) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(path, refresh) { entries = sandbox.listDir(path) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("虚拟文件系统", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text("根目录：${sandbox.root.absolutePath}", fontSize = 10.sp, color = dim)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("路径：/$path", fontSize = 12.sp, fontFamily = AppFonts.Mono)
            Spacer(Modifier.weight(1f))
            if (path.isNotBlank()) {
                Text("↑ 上级", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        path = path.substringBeforeLast("/", "").also { refresh++ }
                    })
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(entries) { e ->
                val child = if (path.isBlank()) e.name else "$path/${e.name}"
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (e.isDir) { path = child; refresh++ }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            if (e.isDir) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                            null, tint = MaterialTheme.colorScheme.primary
                        )
                        Text(e.name, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            if (e.isDir) "目录" else "${e.size}B",
                            fontSize = 11.sp, color = dim
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditTab(sandbox: SandboxEngine, dim: Color) {
    var logs by remember { mutableStateOf(sandbox.auditLog(200)) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) { logs = sandbox.auditLog(200) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("执行审计日志", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("记录 AI 执行过的所有命令，可追溯", fontSize = 10.sp, color = dim)
            }
            IconButton(onClick = {
                sandbox.clearAudit(); refresh++
            }) { Icon(Icons.Default.Delete, null) }
            IconButton(onClick = { refresh++ }) {
                Text("↻", fontSize = 20.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (logs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无审计记录", color = dim, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(logs) { log ->
                    Text(
                        log, fontSize = 10.sp, fontFamily = AppFonts.Mono,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    )
                }
            }
        }
    }
}

/** 真实 Linux 发行版管理标签 */
@Composable
private fun DistroTab(
    sandbox: SandboxEngine,
    distro: com.ouac.app.agent.sandbox.DistroManager,
    dim: Color
) {
    val scope = rememberCoroutineScope()
    var status by remember {
        mutableStateOf(distro.status())
    }
    var busy by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(sandbox.mode()) }
    var lastError by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        status = distro.status()
        // 从中断中恢复：若持久状态是下载中但环境未就绪，重置为未安装
        if (status.state == com.ouac.app.agent.sandbox.DistroManager.State.DOWNLOADING ||
            status.state == com.ouac.app.agent.sandbox.DistroManager.State.EXTRACTING) {
            status = distro.resetStale()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 发行版卡片
        Card(
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Terminal,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Alpine Linux 3.20", fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("minirootfs · musl + busybox · 约 4MB", fontSize = 11.sp, color = dim)
                    }
                }
                Text(
                    "真正的 Linux 用户态：通过 proot 挂载 rootfs，可运行真实的 /bin/sh、apk 包管理、coreutils 等。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("状态：", fontSize = 12.sp, color = dim)
                    val (label, color) = when {
                        busy -> "安装中" to Color(0xFFFBBF24)
                        else -> when (status.state) {
                            com.ouac.app.agent.sandbox.DistroManager.State.READY -> "已就绪" to Color(0xFF4ADE80)
                            com.ouac.app.agent.sandbox.DistroManager.State.FAILED -> "失败" to Color(0xFFF87171)
                            com.ouac.app.agent.sandbox.DistroManager.State.DOWNLOADING,
                            com.ouac.app.agent.sandbox.DistroManager.State.EXTRACTING -> "安装中" to Color(0xFFFBBF24)
                            else -> "未安装" to dim
                        }
                    }
                    Text(label, fontSize = 12.sp, color = color, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    if (status.arch.isNotBlank()) {
                        Text(" · ${status.arch}", fontSize = 11.sp, color = dim)
                    }
                }
                // 安装中：实时显示阶段与百分比；完成后显示结果信息
                if (busy) {
                    Text("$stage ${percent}%", fontSize = 11.sp, color = Color(0xFFFBBF24))
                    LinearProgressIndicator(
                        progress = { (percent.coerceIn(0, 100)) / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (status.message.isNotBlank()) {
                    Text(status.message, fontSize = 11.sp, color = if (status.state == com.ouac.app.agent.sandbox.DistroManager.State.FAILED) Color(0xFFF87171) else dim)
                }
                if (lastError.isNotBlank()) {
                    Text("⚠ $lastError", fontSize = 11.sp, color = Color(0xFFF87171))
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            lastError = ""
                            stage = "准备中"
                            percent = 0
                            busy = true
                            scope.launch {
                                val result = distro.install { s, p -> stage = s; percent = p }
                                status = result
                                busy = false
                                if (result.state != com.ouac.app.agent.sandbox.DistroManager.State.READY) {
                                    lastError = result.message
                                }
                            }
                        },
                        enabled = !busy
                    ) {
                        Text(if (status.state == com.ouac.app.agent.sandbox.DistroManager.State.READY) "重新安装" else "下载并安装")
                    }
                    if (status.state == com.ouac.app.agent.sandbox.DistroManager.State.READY) {
                        OutlinedButton(onClick = {
                            distro.uninstall()
                            status = distro.status()
                        }) { Text("卸载") }
                    }
                }
            }
        }

        // 执行模式卡片
        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("执行模式", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(
                    "auto=发行版就绪时自动用真实 Linux；lite=轻量沙盒；distro=强制真实 Linux。",
                    fontSize = 11.sp, color = dim
                )
                listOf(
                    "auto" to "自动（推荐）",
                    "lite" to "轻量沙盒",
                    "distro" to "真实 Linux"
                ).forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                sandbox.setMode(value)
                                mode = value
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = mode == value,
                            onClick = { sandbox.setMode(value); mode = value }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, fontSize = 13.sp)
                    }
                }
                Text(
                    "当前实际环境：${when (sandbox.activeMode()) { "distro" -> "真实 Linux（Alpine）"; else -> "轻量沙盒" }}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // 说明卡片
        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("关于真实 Linux 沙盒", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(
                    "• proot 运行时移植自 Termux（GPLv2），Alpine rootfs 来自 alpinelinux.org。\n" +
                    "• 首次安装需联网下载约 4MB 的 rootfs，并需要 Shizuku 授权以执行 proot。\n" +
                    "• 这是用户态隔离，不是内核级容器；危险命令仍会被拦截，系统级操作走专用工具并二次确认。",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
