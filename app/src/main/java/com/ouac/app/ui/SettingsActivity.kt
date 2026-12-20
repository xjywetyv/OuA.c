package com.ouac.app.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.ai.FreeProviders
import com.ouac.app.ai.ProviderConfig
import com.ouac.app.ui.theme.AccentSeed
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.PaletteStyle
import com.ouac.app.ui.theme.Teal40
import com.ouac.app.ui.theme.ThemeMode
import java.util.UUID

class SettingsActivity : ComponentActivity() {
    private lateinit var vm: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val accentSeed by vm.accentSeed.collectAsStateWithLifecycle()
            val paletteStyle by vm.paletteStyle.collectAsStateWithLifecycle()
            val pureBlack by vm.pureBlack.collectAsStateWithLifecycle()
            OuACTheme(
                themeMode = themeMode,
                accentSeed = accentSeed,
                paletteStyle = paletteStyle,
                pureBlack = pureBlack
            ) {
                SettingsScreen(vm = vm, onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val accentSeed by vm.accentSeed.collectAsStateWithLifecycle()
    val paletteStyle by vm.paletteStyle.collectAsStateWithLifecycle()
    val pureBlack by vm.pureBlack.collectAsStateWithLifecycle()
    val sandboxEnabled by vm.sandboxEnabled.collectAsStateWithLifecycle()

    // 服务商列表用版本号触发刷新（Repository 直接读 Store）
    var refreshKey by remember { mutableStateOf(0) }
    val providers = remember(refreshKey) { vm.providers() }
    val primaryId = remember(refreshKey) { vm.primaryId() }

    var editing by remember { mutableStateOf<ProviderConfig?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 主题（外观配置移植自 Eta）
            SectionCard(
                icon = Icons.Default.Palette,
                title = "外观",
                subtitle = "主题、强调色与配色风格"
            ) {
                Text("主题模式", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { vm.setThemeMode(mode) },
                            label = {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "跟随系统"
                                        ThemeMode.LIGHT -> "浅色"
                                        ThemeMode.DARK -> "深色"
                                    }
                                )
                            }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("强调色", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AccentSeed.entries.forEach { seed ->
                        val color = if (seed.seed != null)
                            androidx.compose.ui.graphics.Color(seed.seed)
                        else MaterialTheme.colorScheme.primary
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { vm.setAccentSeed(seed) }
                                .then(
                                    if (accentSeed == seed) Modifier.padding(2.dp) else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (accentSeed == seed) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = seed.label,
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("配色风格", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PaletteStyle.entries.forEach { style ->
                        FilterChip(
                            selected = paletteStyle == style,
                            onClick = { vm.setPaletteStyle(style) },
                            label = { Text(style.label) }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("纯黑背景（AMOLED 省电）", modifier = Modifier.weight(1f))
                    Switch(checked = pureBlack, onCheckedChange = { vm.setPureBlack(it) })
                }
            }

            // AI 沙盒
            SectionCard(
                icon = Icons.Default.Terminal,
                title = "AI 执行沙盒",
                subtitle = "受限环境 · 路径隔离 · 危险拦截 · 全程审计"
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("启用沙盒（推荐）", modifier = Modifier.weight(1f))
                    Switch(checked = sandboxEnabled, onCheckedChange = { vm.setSandboxEnabled(it) })
                }
                Text(
                    "开启后，AI 的 shell 命令在应用私有目录的隔离环境中执行，禁止访问系统敏感路径，危险命令会被自动拦截，所有命令写入审计日志。关闭则命令直接经 Shizuku 执行（不推荐）。",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { context.startActivity(android.content.Intent(context, com.ouac.app.ui.SandboxActivity::class.java)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("打开沙盒终端 / 文件 / 审计")
                }
            }

            // 模型服务商（BYOK）
            SectionCard(
                icon = Icons.Default.SmartToy,
                title = "模型服务商",
                subtitle = "自带 Key，自由接入任意 OpenAI 兼容接口"
            ) {
                Text(
                    FreeProviders.DISCLAIMER,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(12.dp))

                providers.forEach { p ->
                    ProviderRow(
                        config = p,
                        isPrimary = p.id == primaryId,
                        onEdit = {
                            editing = p
                            showEditor = true
                        },
                        onDelete = {
                            vm.removeProvider(p.id)
                            refreshKey++
                        },
                        onSetPrimary = {
                            vm.setPrimary(p.id)
                            refreshKey++
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }

                FilledTonalButton(
                    onClick = {
                        editing = null
                        showEditor = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("添加自定义 API")
                }
            }

            // 高权限通道
            SectionCard(
                icon = Icons.Default.Extension,
                title = "高权限通道",
                subtitle = "设备操控依赖的能力"
            ) {
                FilledTonalButton(
                    onClick = {
                        try {
                            val intent = context.packageManager
                                .getLaunchIntentForPackage("moe.shizuku.privileged.api")
                            if (intent != null) context.startActivity(intent)
                            else Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {
                            Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("连接 Shizuku") }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("开启无障碍服务") }
            }

            // 额度统计
            SectionCard(
                icon = Icons.Default.CheckCircle,
                title = "额度状态",
                subtitle = "各服务商的成功/失败与限额"
            ) {
                val report = remember(refreshKey) { vm.usageReport() }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        report.ifBlank { "暂无调用记录" },
                        modifier = Modifier.padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = {
                    vm.resetUsage()
                    refreshKey++
                }) { Text("重置统计") }
            }

            // 关于（正规化信息 + GPL 署名 + 免责声明）
            SectionCard(
                icon = Icons.Default.Info,
                title = "关于 OuA.c",
                subtitle = "版本 1.0 · 本机智能助手"
            ) {
                Text(
                    "OuA.c 是一款运行在设备本地的 AI 智能助手，通过自然语言调用工具完成手机操作。" +
                    "支持自带 API Key（BYOK）、多模型服务商、无障碍与 Shizuku 双通道操控，所有推理与配置保存在本机。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "开源致谢",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "本项目的部分设计灵感与功能模块（配色与主题系统、Agent 工作过程时间线、" +
                    "多协议服务商架构、设备状态控制、长期记忆、定时任务、联网搜索的思路）" +
                    "参考自开源项目 Eta（Mangi-11/Eta），该项目采用 GPL-3.0 许可证。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Eta 仓库：https://github.com/Mangi-11/Eta\n许可证：GNU GPL v3.0",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { showAbout = !showAbout }) {
                    Text(if (showAbout) "收起法律与隐私声明" else "查看法律与隐私声明")
                }
                if (showAbout) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("隐私说明", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "API Key、对话记录、记忆与配置均存储在本机，不会上传至第三方服务器。" +
                                "对话内容仅发送给你所选的模型服务商。联网搜索会向公开搜索引擎发送查询关键词。",
                                fontSize = 11.sp, lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("免责声明", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "本工具仅供个人在自有设备上使用。使用高权限操作（Shizuku/无障碍）前请确保已获得设备合法授权。" +
                                "危险操作会二次确认，但请自行判断后果。免费额度来自各厂商官方公开政策，请遵守其服务条款。" +
                                "开发者不对因使用本工具造成的任何损失负责。",
                                fontSize = 11.sp, lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("开源许可", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "涉及 Eta 灵感来源的部分遵循其 GPL-3.0 开源精神；OuA.c 自身代码以开源方式发布。" +
                                "Shizuku 为独立开源项目（Apache-2.0）。",
                                fontSize = 11.sp, lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        ProviderEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { config ->
                vm.addOrUpdateProvider(config)
                showEditor = false
                refreshKey++
            }
        )
    }
}

@Composable
private fun SectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun ProviderRow(
    config: ProviderConfig,
    isPrimary: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetPrimary: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (config.isConfigured) Teal40 else MaterialTheme.colorScheme.onSurfaceVariant)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        config.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (isPrimary) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "首选",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                val proto = if (config.isCustom) " [${config.protocol.name}]" else ""
                Text(
                    "${config.model} · ${config.baseUrl}$proto",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            if (!isPrimary) {
                IconButton(onClick = onSetPrimary, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "设为首选",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
            }
            if (config.isCustom) {
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig?,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig) -> Unit
) {
    var name by remember { mutableStateOf(initial?.displayName ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "") }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var model by remember { mutableStateOf(initial?.model ?: "") }
    var keyless by remember { mutableStateOf(initial?.keyless ?: false) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var protocol by remember { mutableStateOf(initial?.protocol ?: com.ouac.app.ai.ApiProtocol.OPENAI_CHAT) }
    var systemPrompt by remember { mutableStateOf(initial?.systemPrompt ?: "") }
    var headersText by remember {
        mutableStateOf(initial?.customHeaders?.joinToString("\n") { "${it.name}: ${it.value}" } ?: "")
    }
    var showAdvanced by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加自定义 API" else "编辑服务商") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                // 协议选择（移植自 Eta 的多协议支持）
                Text("请求协议", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    com.ouac.app.ai.ApiProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = { protocol = p },
                            label = { Text(p.name.replace("_", " "), fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = {
                        Text(when (protocol) {
                            com.ouac.app.ai.ApiProtocol.ANTHROPIC_MESSAGES -> "https://api.anthropic.com/v1"
                            com.ouac.app.ai.ApiProtocol.GEMINI -> "https://generativelanguage.googleapis.com/v1beta"
                            else -> "https://api.example.com/v1"
                        })
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keyless, onCheckedChange = { keyless = it })
                    Text("免密网关（使用 public 凭据，无需 Key）", fontSize = 13.sp)
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(if (protocol == com.ouac.app.ai.ApiProtocol.GEMINI) "API Key（URL 查询参数）" else "API Key") },
                    singleLine = true,
                    enabled = !keyless,
                    visualTransformation = if (keyless) androidx.compose.ui.text.input.VisualTransformation.None
                                           else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型名称") },
                    placeholder = { Text("gpt-4o-mini") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "收起高级选项" else "高级选项（System Prompt / 自定义 Headers）")
                }
                if (showAdvanced) {
                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it },
                        label = { Text("系统提示词（可选）") },
                        placeholder = { Text("你是一个有帮助的助手…") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = headersText,
                        onValueChange = { headersText = it },
                        label = { Text("自定义请求头（每行 Name: Value）") },
                        placeholder = { Text("X-Custom: value") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    "支持 OpenAI Chat / Responses、Anthropic Messages、Gemini 四类协议，可接入官方 API、自建中转、Ollama 等本地服务。",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val headers = headersText.lines().mapNotNull { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) com.ouac.app.ai.CustomHeader(
                            line.substring(0, idx).trim(),
                            line.substring(idx + 1).trim()
                        ) else null
                    }
                    val config = ProviderConfig(
                        id = initial?.id ?: "custom_${UUID.randomUUID().toString().take(8)}",
                        displayName = name.ifBlank { "自定义服务商" },
                        baseUrl = baseUrl.trim(),
                        apiKey = if (keyless) "public" else apiKey.trim(),
                        model = model.trim(),
                        note = note.trim(),
                        isFree = false,
                        keyless = keyless,
                        isCustom = true,
                        protocol = protocol,
                        customHeaders = headers,
                        systemPrompt = systemPrompt.trim()
                    )
                    onSave(config)
                },
                enabled = baseUrl.isNotBlank() && model.isNotBlank() && (keyless || apiKey.isNotBlank())
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
