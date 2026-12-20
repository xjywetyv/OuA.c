package com.ouac.app.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.ouac.app.ai.ToolDefinition
import com.ouac.app.device.RiskLevel
import com.ouac.app.ui.theme.AppFonts
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

/**
 * 工具箱：把 AI 能调用的全部真实工具展示给用户，可按风险分组浏览、搜索、并直接运行。
 * 直接运行与 AI 调用走完全相同的「风险评估 → 授权确认 → 设备执行」链路。
 */
class ToolsActivity : ComponentActivity() {

    private lateinit var vm: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        setContent {
            val tm by vm.themeMode.collectAsState()
            val asd by vm.accentSeed.collectAsState()
            val ps by vm.paletteStyle.collectAsState()
            val pb by vm.pureBlack.collectAsState()
            OuACTheme(tm, asd, ps, pb) {
                ToolsScreen(vm = vm, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ToolsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tools = remember { vm.allTools() }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Pair<ToolDefinition, RiskLevel>?>(null) }
    val approval by vm.approval.collectAsState()

    val filtered = remember(query) {
        if (query.isBlank()) tools
        else tools.filter {
            it.first.name.contains(query, true) || it.first.description.contains(query, true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 标题栏
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Icon(Icons.Default.Build, null, tint = EtaColors.Blue)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("工具箱", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${tools.size} 个真实工具 · 与 AI 共用同一执行链路",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 搜索框
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            placeholder = { Text("搜索工具名称或功能…", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val groups = listOf(
                Triple("低风险 · 可直接执行", RiskLevel.SAFE, EtaColors.Green),
                Triple("中风险 · 执行前确认", RiskLevel.MODERATE, EtaColors.Amber),
                Triple("高风险 · 必须确认", RiskLevel.DANGEROUS, EtaColors.Red)
            )
            groups.forEach { (label, level, color) ->
                val inGroup = filtered.filter { it.second == level }
                if (inGroup.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text("${inGroup.size}", fontSize = 11.sp, color = color, fontFamily = AppFonts.Mono)
                        }
                    }
                    items(inGroup) { (def, risk) ->
                        ToolCard(def, risk) { selected = def to risk }
                    }
                }
            }
        }
    }

    // 参数输入 + 执行对话框
    selected?.let { (def, risk) ->
        ToolRunDialog(
            def = def,
            risk = risk,
            schema = vm.toolSchema(def.name),
            onDismiss = { selected = null },
            onRun = { args ->
                selected = null
                scope.launch {
                    val result = vm.runTool(def.name, args)
                    Toast.makeText(context, resultText(result.success, result.output, result.error), Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    // 授权确认弹窗（与 AI 调用共用）
    approval?.let { req ->
        ToolApprovalDialog(request = req) { approved, remember ->
            vm.resolveApproval(approved, remember)
        }
    }
}

private fun resultText(success: Boolean, output: String, error: String?): String =
    if (success) "✓ ${output.take(160)}" else "✗ ${(error ?: output).take(160)}"

@Composable
private fun ToolCard(def: ToolDefinition, risk: RiskLevel, onClick: () -> Unit) {
    val (riskColor, riskLabel) = when (risk) {
        RiskLevel.SAFE -> EtaColors.Green to "安全"
        RiskLevel.MODERATE -> EtaColors.Amber to "确认"
        RiskLevel.DANGEROUS -> EtaColors.Red to "高危"
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(riskColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (risk == RiskLevel.DANGEROUS) Icons.Default.Shield else Icons.Default.Bolt,
                    null, tint = riskColor, modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(def.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFonts.Mono)
                Text(def.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(riskColor.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(riskLabel, fontSize = 10.sp, color = riskColor, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToolRunDialog(
    def: ToolDefinition,
    risk: RiskLevel,
    schema: MainViewModel.ToolSchema,
    onDismiss: () -> Unit,
    onRun: (Map<String, String>) -> Unit
) {
    val values = remember { mutableStateListOf(*Array(schema.properties.size) { "" }) }
    var running by remember { mutableStateOf(false) }
    val riskColor = when (risk) {
        RiskLevel.SAFE -> EtaColors.Green
        RiskLevel.MODERATE -> EtaColors.Amber
        RiskLevel.DANGEROUS -> EtaColors.Red
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("运行工具", fontSize = 16.sp) },
        text = {
            Column {
                Text(def.name, fontSize = 13.sp, fontFamily = AppFonts.Mono, fontWeight = FontWeight.SemiBold)
                Text(def.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(riskColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when (risk) {
                            RiskLevel.SAFE -> "安全工具，直接执行"
                            RiskLevel.MODERATE -> "会改变设备状态，执行前将确认"
                            RiskLevel.DANGEROUS -> "高危操作，执行前必须确认"
                        }, fontSize = 11.sp, color = riskColor
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (schema.properties.isEmpty()) {
                    Text("该工具无需参数，点击运行即可执行。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    schema.properties.forEachIndexed { index, prop ->
                        OutlinedTextField(
                            value = values[index],
                            onValueChange = { values[index] = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(
                                    prop.name + if (prop.name in schema.required) " *" else "",
                                    fontSize = 12.sp
                                )
                            },
                            placeholder = { Text(prop.description.take(40), fontSize = 11.sp) },
                            singleLine = true
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val args = schema.properties.mapIndexed { i, p -> p.name to values[i] }.toMap()
                    onRun(args)
                },
                enabled = !running
            ) {
                if (running) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("运行")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun ToolApprovalDialog(request: UiApproval, onDecide: (Boolean, Boolean) -> Unit) {
    var remember by remember { mutableStateOf(false) }
    val danger = request.risk == RiskLevel.DANGEROUS
    val riskColor = when (request.risk) {
        RiskLevel.DANGEROUS -> MaterialTheme.colorScheme.error
        RiskLevel.MODERATE -> EtaColors.Amber
        else -> EtaColors.Green
    }
    AlertDialog(
        onDismissRequest = { onDecide(false, false) },
        icon = { Icon(Icons.Default.Shield, null, tint = riskColor, modifier = Modifier.size(30.dp)) },
        title = { Text(if (danger) "危险操作确认" else "操作确认") },
        text = {
            Column {
                Text("工具请求执行：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                    Text(request.describe, modifier = Modifier.padding(12.dp), fontFamily = AppFonts.Mono, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.clickable { remember = !remember }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = remember, onCheckedChange = { remember = it })
                    Text("本次会话内不再询问", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDecide(true, remember) }) { Text("允许") }
        },
        dismissButton = { TextButton(onClick = { onDecide(false, false) }) { Text("拒绝") } }
    )
}
