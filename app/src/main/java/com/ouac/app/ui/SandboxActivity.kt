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
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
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
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun SandboxScreen(sandbox: SandboxEngine, onBack: () -> Unit) {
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
                Text(
                    "隔离环境 · ${sandbox.root.absolutePath}",
                    fontSize = 10.sp, color = dim, maxLines = 1
                )
            }
        }

        TabRow(selectedTabIndex = tab) {
            listOf("终端", "文件", "审计").forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) }
                )
            }
        }

        when (tab) {
            0 -> TerminalTab(sandbox, green, dim)
            1 -> FileTab(sandbox, dim)
            2 -> AuditTab(sandbox, dim)
        }
    }
}

@Composable
private fun TerminalTab(sandbox: SandboxEngine, green: Color, dim: Color) {
    val lines = remember { mutableStateListOf<TermLine>() }
    val inputState = remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    if (lines.isEmpty()) {
        lines += TermLine("OuA.c Sandbox v1.0 — 隔离 shell 环境", green)
        lines += TermLine("输入 help 查看可用命令。危险命令与越界路径会被自动拦截。", dim)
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
                Text(line.text, color = line.color, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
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
                placeholder = { Text("输入命令…", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    submitSandboxCommand(inputState.value, lines, sandbox, green, dim)
                    inputState.value = ""
                })
            )
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.FloatingActionButton(
                onClick = {
                    submitSandboxCommand(inputState.value, lines, sandbox, green, dim)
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

/** 提交一条终端命令（普通函数，避免 Composable lambda 内的类型推断问题） */
private fun submitSandboxCommand(
    cmd: String,
    lines: androidx.compose.runtime.snapshots.SnapshotStateList<TermLine>,
    sandbox: SandboxEngine,
    green: Color,
    dim: Color
) {
    if (cmd.isBlank()) return
    lines += TermLine("${sandbox.currentDir()} $ cmd", green)
    when (cmd.trim()) {
        "help" -> {
            lines += TermLine("内建：cd <dir>、pwd、clear、help", dim)
            lines += TermLine("shell 命令：ls cat echo mkdir touch cp mv rm grep find head tail date uname 等", dim)
        }
        "clear" -> lines.clear()
        else -> {
            val r = sandbox.execute(cmd)
            if (r.blocked) {
                lines += TermLine("⛔ ${r.reason}", Color(0xFFF87171))
            } else {
                val color = if (r.success) Color(0xFFE5E7EB) else Color(0xFFF87171)
                r.output.lines().forEach { l -> lines += TermLine(l, color) }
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
            Text("路径：/$path", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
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
                        log, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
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
