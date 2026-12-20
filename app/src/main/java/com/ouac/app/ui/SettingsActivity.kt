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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.ouac.app.ui.theme.AppFonts
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.ai.FreeProviders
import com.ouac.app.ai.ModelFetcher
import com.ouac.app.ai.ProviderConfig
import kotlinx.coroutines.launch
import com.ouac.app.ui.theme.AccentSeed
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.PaletteStyle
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
            OuACTheme(themeMode, accentSeed, paletteStyle, pureBlack) {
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

    var refreshKey by remember { mutableStateOf(0) }
    val providers = remember(refreshKey) { vm.providers() }
    val primaryId = remember(refreshKey) { vm.primaryId() }

    var editing by remember { mutableStateOf<ProviderConfig?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var pickingModelFor by remember { mutableStateOf<ProviderConfig?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // ===== 模型提供商 =====
            EtaSectionLabel("LLM 提供商")
            EtaCard {
                EtaRow(
                    icon = Icons.Default.SmartToy,
                    iconColor = EtaColors.Blue,
                    title = "模型服务商",
                    subtitle = "自带 Key，自由接入任意 OpenAI 兼容接口",
                    showArrow = true
                )
                EtaDivider()
                // 服务商列表
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(FreeProviders.DISCLAIMER, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    providers.forEach { p ->
                        ProviderRow(
                            config = p,
                            isPrimary = p.id == primaryId,
                            onEdit = { editing = p; showEditor = true },
                            onDelete = { vm.removeProvider(p.id); refreshKey++ },
                            onSetPrimary = { vm.setPrimary(p.id); refreshKey++ },
                            onPickModel = { pickingModelFor = p }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = { editing = null; showEditor = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("添加自定义 API")
                    }
                }
            }

            // ===== 外观 =====
            EtaSectionLabel("外观")
            EtaCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    SettingLabel("主题模式")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { vm.setThemeMode(mode) },
                                label = {
                                    Text(when (mode) {
                                        ThemeMode.SYSTEM -> "跟随系统"
                                        ThemeMode.LIGHT -> "浅色"
                                        ThemeMode.DARK -> "深色"
                                    })
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SettingLabel("强调色")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        AccentSeed.entries.forEach { seed ->
                            val color = if (seed.seed != null) Color(seed.seed) else MaterialTheme.colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .clickable { vm.setAccentSeed(seed) }
                                    .padding(if (accentSeed == seed) 3.dp else 0.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (accentSeed == seed) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = seed.label, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SettingLabel("配色风格")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PaletteStyle.entries.forEach { style ->
                            FilterChip(selected = paletteStyle == style, onClick = { vm.setPaletteStyle(style) }, label = { Text(style.label) })
                        }
                    }
                }
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.Palette,
                    iconColor = EtaColors.Purple,
                    title = "纯黑背景（AMOLED 省电）",
                    trailing = { Switch(checked = pureBlack, onCheckedChange = { vm.setPureBlack(it) }) }
                )
            }

            // ===== 上下文与扩展 =====
            EtaSectionLabel("上下文与扩展")
            EtaCard {
                EtaRow(
                    icon = Icons.Default.Extension,
                    iconColor = EtaColors.Green,
                    title = "技能中心",
                    subtitle = "安装 / 管理 Skills（GitHub · ZIP · Markdown）",
                    onClick = { context.startActivity(Intent(context, SkillsActivity::class.java)) },
                    showArrow = true
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.Build,
                    iconColor = EtaColors.Teal,
                    title = "工具箱",
                    subtitle = "浏览并直接运行 AI 可调用的全部真实设备工具",
                    onClick = { context.startActivity(Intent(context, ToolsActivity::class.java)) },
                    showArrow = true
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.Terminal,
                    iconColor = EtaColors.Amber,
                    title = "AI 执行沙盒",
                    subtitle = "受限环境 · 路径隔离 · 危险拦截 · 全程审计",
                    trailing = { Switch(checked = sandboxEnabled, onCheckedChange = { vm.setSandboxEnabled(it) }) }
                )
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    Text(
                        "开启后 AI 的 shell 命令在应用私有目录的隔离环境执行，禁止访问系统敏感路径，危险命令自动拦截并写入审计日志。",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(context, SandboxActivity::class.java)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("打开沙盒终端 / 文件 / 审计") }
                }
            }

            // ===== v3.0 感知与自动化 =====
            EtaSectionLabel("感知与自动化（v3.0）")
            EtaCard {
                val voiceReply by vm.voiceReplyEnabled.collectAsStateWithLifecycle()
                val visionEnabled by vm.visionEnabled.collectAsStateWithLifecycle()
                EtaRow(
                    icon = Icons.Default.Mic,
                    iconColor = EtaColors.Purple,
                    title = "语音播报回复",
                    subtitle = "AI 回复后自动朗读（需设备支持 TTS）",
                    trailing = { Switch(checked = voiceReply, onCheckedChange = { vm.setVoiceReplyEnabled(it) }) }
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.Visibility,
                    iconColor = EtaColors.Blue,
                    title = "视觉能力（see_screen）",
                    subtitle = "让 AI 截图并看懂屏幕，需模型支持图片输入",
                    trailing = { Switch(checked = visionEnabled, onCheckedChange = { vm.setVisionEnabled(it) }) }
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.AutoAwesome,
                    iconColor = EtaColors.Indigo,
                    title = "自动化流程",
                    subtitle = "把多个工具串成一条可触发的工作流",
                    onClick = { context.startActivity(Intent(context, AutomationsActivity::class.java)) },
                    showArrow = true
                )
            }

            // ===== 工具 =====
            EtaSectionLabel("工具")
            EtaCard {
                EtaRow(
                    icon = Icons.Default.Bolt,
                    iconColor = EtaColors.Blue,
                    title = "连接 Shizuku",
                    subtitle = "免 Root 的 ADB 级高权限通道",
                    onClick = {
                        try {
                            val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                            if (intent != null) context.startActivity(intent)
                            else Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {
                            Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                        }
                    },
                    showArrow = true
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.CheckCircle,
                    iconColor = EtaColors.Cyan,
                    title = "开启无障碍服务",
                    subtitle = "用于点击、滑动、输入等界面操控",
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    showArrow = true
                )
            }

            // ===== 额度状态 =====
            EtaSectionLabel("额度状态")
            EtaCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    val report = remember(refreshKey) { vm.usageReport() }
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            report.ifBlank { "暂无调用记录" },
                            modifier = Modifier.padding(12.dp),
                            fontFamily = AppFonts.Mono, fontSize = 12.sp, lineHeight = 18.sp
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { vm.resetUsage(); refreshKey++ }) { Text("重置统计") }
                }
            }

            // ===== 关于 =====
            EtaSectionLabel("关于")
            EtaCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EtaIconBox(Icons.Default.Info, EtaColors.Slate)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("OuA.c", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("版本 1.1 · 本机智能助手", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "运行在设备本地的 AI 智能助手，通过自然语言调用工具完成手机操作。支持 BYOK、多模型服务商、无障碍与 Shizuku 双通道操控，所有推理与配置保存在本机。",
                        fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("开源致谢", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "本项目的部分设计灵感与功能模块（配色与主题系统、Agent 工作过程时间线、多协议服务商架构、设备状态控制、长期记忆、定时任务、联网搜索、Skills 安装的思路）参考自开源项目 Eta（Mangi-11/Eta，GPL-3.0）。",
                        fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Eta 仓库：https://github.com/Mangi-11/Eta\n许可证：GNU GPL v3.0",
                        fontSize = 11.sp, fontFamily = AppFonts.Mono, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showAbout = !showAbout }) {
                        Text(if (showAbout) "收起法律与隐私声明" else "查看法律与隐私声明")
                    }
                    if (showAbout) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("隐私说明", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "API Key、对话记录、记忆、技能与配置均存储在本机，不会上传至第三方。对话内容仅发送给你所选的模型服务商；联网搜索会向公开搜索引擎发送查询关键词。",
                                    fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("免责声明", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "本工具仅供个人在自有设备上使用。使用高权限操作（Shizuku/无障碍）前请确保已获得设备合法授权。危险操作会二次确认，但请自行判断后果。免费额度来自各厂商官方公开政策，请遵守其服务条款。",
                                    fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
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

    // 快捷切换模型弹窗
    pickingModelFor?.let { config ->
        ModelPickDialog(
            config = config,
            onDismiss = { pickingModelFor = null },
            onPick = { chosen ->
                vm.addOrUpdateProvider(config.copy(model = chosen))
                pickingModelFor = null
                refreshKey++
                Toast.makeText(context, "已切换模型：$chosen", Toast.LENGTH_SHORT).show()
            },
            onFetch = { fetched ->
                vm.addOrUpdateProvider(config.copy(modelCandidates = (config.modelCandidates + fetched).distinct()))
                refreshKey++
            }
        )
    }
}

/** 快捷模型选择弹窗：列出候选，可现场从远端拉取补充 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ModelPickDialog(
    config: ProviderConfig,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onFetch: (List<String>) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isFetching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val candidates = config.candidates

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("切换模型") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("服务商：${config.displayName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    scope.launch {
                        isFetching = true
                        message = ""
                        val result = ModelFetcher.fetch(config)
                        isFetching = false
                        if (result.ok) {
                            onFetch(result.models)
                            message = "已拉取 ${result.models.size} 个模型"
                        } else {
                            message = result.error ?: "拉取失败"
                        }
                    }
                }, enabled = !isFetching) {
                    if (isFetching) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("从远端拉取模型")
                }
                if (message.isNotBlank()) {
                    Text(message, fontSize = 11.sp, color = if (message.startsWith("已拉取")) EtaColors.Green else MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) {
                    Text("暂无候选模型。可点上方「从远端拉取模型」，或到编辑页手动填写（英文逗号分隔）。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("点击选择（当前：${config.model}）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        candidates.forEach { m ->
                            FilterChip(
                                selected = m == config.model,
                                onClick = { onPick(m) },
                                label = { Text(m, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ProviderRow(
    config: ProviderConfig,
    isPrimary: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetPrimary: () -> Unit,
    onPickModel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (config.isConfigured) EtaColors.Green else MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(config.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (isPrimary) {
                        Spacer(Modifier.width(6.dp))
                        Text("首选", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                val proto = if (config.isCustom) " [${config.protocol.name}]" else ""
                Row(
                    modifier = Modifier.clickable(onClick = onPickModel),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${config.model} · ${config.baseUrl}$proto",
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (config.candidates.size > 1) {
                        Icon(
                            Icons.Default.ExpandMore, contentDescription = "切换模型",
                            tint = EtaColors.Blue, modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            if (!isPrimary) {
                IconButton(onClick = onSetPrimary, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = "设为首选", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
            }
            if (config.isCustom) {
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig?,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    // 模型候选：远端拉取 + 手动逗号分隔导入，点击 chip 选择
    var manualModels by remember {
        mutableStateOf(initial?.modelCandidates?.joinToString(",") ?: "")
    }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var isFetching by remember { mutableStateOf(false) }
    var fetchMessage by remember { mutableStateOf("") }
    val manualCandidates = remember(manualModels) {
        manualModels.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }
    val candidates = remember(fetchedModels, manualCandidates) {
        (fetchedModels + manualCandidates).distinct()
    }

    // 用当前表单字段构造临时配置，用于拉取模型列表
    fun currentConfig(): com.ouac.app.ai.ProviderConfig {
        val headers = headersText.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx > 0) com.ouac.app.ai.CustomHeader(line.substring(0, idx).trim(), line.substring(idx + 1).trim()) else null
        }
        return com.ouac.app.ai.ProviderConfig(
            id = initial?.id ?: "temp",
            displayName = name,
            baseUrl = baseUrl.trim(),
            apiKey = if (keyless) "public" else apiKey.trim(),
            model = model.trim(),
            keyless = keyless,
            protocol = protocol,
            customHeaders = headers
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加自定义 API" else "编辑服务商") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("请求协议", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    com.ouac.app.ai.ApiProtocol.entries.forEach { p ->
                        FilterChip(selected = protocol == p, onClick = { protocol = p }, label = { Text(p.name.replace("_", " "), fontSize = 10.sp) })
                    }
                }
                OutlinedTextField(
                    value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") },
                    placeholder = {
                        Text(when (protocol) {
                            com.ouac.app.ai.ApiProtocol.ANTHROPIC_MESSAGES -> "https://api.anthropic.com/v1"
                            com.ouac.app.ai.ApiProtocol.GEMINI -> "https://generativelanguage.googleapis.com/v1beta"
                            else -> "https://api.example.com/v1"
                        })
                    },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keyless, onCheckedChange = { keyless = it })
                    Text("免密网关（使用 public 凭据，无需 Key）", fontSize = 13.sp)
                }
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it },
                    label = { Text(if (protocol == com.ouac.app.ai.ApiProtocol.GEMINI) "API Key（URL 查询参数）" else "API Key") },
                    singleLine = true, enabled = !keyless,
                    visualTransformation = if (keyless) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                // ===== 模型：远端自动拉取 / 手动逗号分隔 / 点击选择 =====
                Text("模型", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = model, onValueChange = { model = it },
                        label = { Text("当前使用的模型") }, placeholder = { Text("gpt-4o-mini") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                isFetching = true
                                fetchMessage = ""
                                val result = ModelFetcher.fetch(currentConfig())
                                isFetching = false
                                if (result.ok) {
                                    fetchedModels = result.models
                                    if (model.isBlank()) model = result.models.first()
                                    fetchMessage = "拉取到 ${result.models.size} 个模型，点击下方选择"
                                } else {
                                    fetchMessage = result.error ?: "拉取失败"
                                }
                            }
                        },
                        enabled = baseUrl.isNotBlank() && !isFetching,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(androidx.compose.material.icons.Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("拉取", fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = manualModels, onValueChange = { manualModels = it },
                    label = { Text("手动模型（英文逗号分隔）") },
                    placeholder = { Text("gpt-4o,gpt-4o-mini,deepseek-chat") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (fetchMessage.isNotBlank()) {
                    Text(fetchMessage, fontSize = 11.sp, color = if (fetchMessage.startsWith("拉取到")) EtaColors.Green else MaterialTheme.colorScheme.error)
                }
                if (candidates.isNotEmpty()) {
                    Text("选择模型（${candidates.size} 个）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        candidates.forEach { m ->
                            FilterChip(
                                selected = model == m,
                                onClick = { model = m },
                                label = { Text(m, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注（可选）") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "收起高级选项" else "高级选项（System Prompt / 自定义 Headers）")
                }
                if (showAdvanced) {
                    OutlinedTextField(value = systemPrompt, onValueChange = { systemPrompt = it }, label = { Text("系统提示词（可选）") }, placeholder = { Text("你是一个有帮助的助手…") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = headersText, onValueChange = { headersText = it }, label = { Text("自定义请求头（每行 Name: Value）") }, placeholder = { Text("X-Custom: value") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
                Text("支持 OpenAI Chat / Responses、Anthropic Messages、Gemini 四类协议，可接入官方 API、自建中转、Ollama 等本地服务。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val headers = headersText.lines().mapNotNull { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) com.ouac.app.ai.CustomHeader(line.substring(0, idx).trim(), line.substring(idx + 1).trim()) else null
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
                        systemPrompt = systemPrompt.trim(),
                        modelCandidates = candidates
                    )
                    onSave(config)
                },
                enabled = baseUrl.isNotBlank() && model.isNotBlank() && (keyless || apiKey.isNotBlank())
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
