package com.ouac.app.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.ouac.app.ui.theme.AppFonts
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.device.RiskLevel
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vm: MainViewModel

    private val requestPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    /** v3.0 语音输入：识别结果直接作为一条指令发送 */
    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = com.ouac.app.voice.VoiceInput(this).extractText(result.data)
            if (!spoken.isNullOrBlank() && ::vm.isInitialized) {
                vm.send(spoken)
            } else {
                Toast.makeText(this, "没有识别到语音，请重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** 接收首页快捷磁贴发出的指令（深度思考 / 联网搜索），直接执行而非塞文本 */
    private val shortcutReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!::vm.isInitialized) return
            val command = when (intent.action) {
                "com.ouac.app.ACTION_WEB_SEARCH_SHORTCUT" -> "请联网搜索：帮我就用户接下来指定的主题联网搜索并总结要点"
                "com.ouac.app.ACTION_DEEP_THINK_SHORTCUT" -> "请深度思考：对我接下来的问题进行深入、分步的分析"
                "com.ouac.app.ACTION_QUERY_BATTERY" -> "请读取我手机的电池状态和网络状态"
                else -> null
            } ?: return
            vm.send(command)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 首次启动先走引导页，完成授权后才进入主界面
        if (!(application as com.ouac.app.OuAApplication).store.onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        vm = ViewModelProvider(this)[MainViewModel::class.java]

        // 注册首页快捷磁贴指令接收器
        val filter = IntentFilter().apply {
            addAction("com.ouac.app.ACTION_WEB_SEARCH_SHORTCUT")
            addAction("com.ouac.app.ACTION_DEEP_THINK_SHORTCUT")
            addAction("com.ouac.app.ACTION_QUERY_BATTERY")
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this, shortcutReceiver, filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.CALL_PHONE)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.SEND_SMS)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.RECORD_AUDIO)
        if (needed.isNotEmpty()) requestPerms.launch(needed.toTypedArray())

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
                ChatScreen(
                    vm = vm,
                    onVoice = {
                        val vi = com.ouac.app.voice.VoiceInput(this@MainActivity)
                        if (vi.isAvailable()) voiceLauncher.launch(vi.intent())
                        else Toast.makeText(this@MainActivity, "设备不支持语音识别", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::vm.isInitialized) vm.refreshStatus()
    }

    override fun onDestroy() {
        try { unregisterReceiver(shortcutReceiver) } catch (_: Throwable) { }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: MainViewModel, onVoice: () -> Unit = {}) {
    val context = LocalContext.current
    val messages by vm.messages.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val approval by vm.approval.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuReady.collectAsStateWithLifecycle()
    val a11y by vm.a11yReady.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val grouped = remember(messages) { groupMessages(messages) }

    // 监听条目数与最后一条文本长度：逐字流式时文本不断变长，保持自动滚到底
    val lastTextLen = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(grouped.size, lastTextLen) {
        if (grouped.isNotEmpty()) listState.animateScrollToItem(grouped.size - 1)
    }
    LaunchedEffect(Unit) {
        vm.toast.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    val sendMessage: (String) -> Unit = { text ->
        val t = text.trim()
        if (t.isNotEmpty() && !running) {
            vm.send(t)
            input = ""
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                shizuku = shizuku,
                a11y = a11y,
                close = { scope.launch { drawerState.close() } },
                onNewChat = { vm.clearChat(); scope.launch { drawerState.close() } },
                onSkills = {
                    context.startActivity(Intent(context, SkillsActivity::class.java))
                    scope.launch { drawerState.close() }
                },
                onSandbox = {
                    context.startActivity(Intent(context, SandboxActivity::class.java))
                    scope.launch { drawerState.close() }
                },
                onTools = {
                    context.startActivity(Intent(context, ToolsActivity::class.java))
                    scope.launch { drawerState.close() }
                },
                onAutomations = {
                    context.startActivity(Intent(context, AutomationsActivity::class.java))
                    scope.launch { drawerState.close() }
                },
                onSettings = {
                    context.startActivity(Intent(context, SettingsActivity::class.java))
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "OuA.c",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "本机智能助手",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "菜单")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            context.startActivity(Intent(context, SandboxActivity::class.java))
                        }) {
                            Icon(Icons.Default.Terminal, contentDescription = "AI 沙盒")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        // 建议芯片行（Eta 底部「深度思考 / AI 生图 / 全部技能 / 拍照答疑」）
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SuggestChip("深度思考", EtaColors.Blue) {
                                if (!running) vm.send("请深度思考：对我接下来的问题进行深入、分步的分析")
                            }
                            SuggestChip("工具箱", EtaColors.Green) {
                                context.startActivity(Intent(context, ToolsActivity::class.java))
                            }
                            SuggestChip("联网搜索", EtaColors.Amber) {
                                if (!running) vm.send("请联网搜索：帮我就用户接下来指定的主题联网搜索并总结要点")
                            }
                            SuggestChip("沙盒", EtaColors.Purple) {
                                context.startActivity(Intent(context, SandboxActivity::class.java))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // v3.0 语音：按住说话直接发指令
                            androidx.compose.material3.FloatingActionButton(
                                onClick = { if (!running) onVoice() },
                                modifier = Modifier.size(52.dp),
                                containerColor = EtaColors.Purple.copy(alpha = 0.14f),
                                contentColor = EtaColors.Purple
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "语音输入")
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                placeholder = { Text("发消息或按住说话…", fontSize = 14.sp) },
                                shape = RoundedCornerShape(26.dp),
                                maxLines = 4,
                                enabled = !running
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { sendMessage(input) },
                                modifier = Modifier.size(52.dp),
                                shape = CircleShape,
                                enabled = !running && input.isNotBlank(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                            ) {
                                if (running) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                // 状态胶囊（Eta 顶部胶囊的轻量版）
                StatusCapsule(
                    shizuku = shizuku,
                    a11y = a11y,
                    onShizukuClick = { openShizukuGuide(context) },
                    onA11yClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp, vertical = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 首页小组件（仅空会话显示）：问候时间卡 + 快捷磁贴 + 设备状态卡 + 欢迎语
                    if (messages.size == 1) {
                        item(key = "home_widgets") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                GreetingWidget()
                                QuickTilesWidget(
                                    onNewChat = { vm.clearChat() },
                                    onSkills = { context.startActivity(Intent(context, SkillsActivity::class.java)) },
                                    onSandbox = { context.startActivity(Intent(context, SandboxActivity::class.java)) },
                                    onTools = { context.startActivity(Intent(context, ToolsActivity::class.java)) },
                                    onAutomations = { context.startActivity(Intent(context, AutomationsActivity::class.java)) },
                                    onSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                                )
                                DeviceStatusWidget(
                                    shizuku = shizuku,
                                    a11y = a11y,
                                    onSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                                )
                                WelcomeHint(
                                    suggestions = listOf(
                                        "读取我的电池和网络状态",
                                        "查看设备信息并告诉我型号",
                                        "把这段文本写入剪贴板：你好",
                                        "语音播报：任务已完成"
                                    ),
                                    onPick = sendMessage
                                )
                            }
                        }
                    }
                    items(
                        grouped,
                        key = {
                            when (it) {
                                is ChatItem.Single -> it.msg.id
                                is ChatItem.Process -> it.id
                            }
                        }
                    ) { item ->
                        when (item) {
                            is ChatItem.Single -> MessageBubble(item.msg)
                            is ChatItem.Process -> WorkProcessTimeline(item.steps)
                        }
                    }
                }
            }
        }
    }

    // 授权弹窗
    approval?.let { req ->
        ApprovalDialog(
            request = req,
            onDecide = { approved, remember ->
                vm.resolveApproval(approved, remember)
            }
        )
    }
}

@Composable
private fun SuggestChip(label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WelcomeHint(suggestions: List<String>, onPick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(EtaColors.Blue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Psychology,
                contentDescription = null,
                tint = EtaColors.Blue,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("有什么可以帮你？", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "本机助手 · 可操控设备 · 危险操作先确认",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        suggestions.forEach { text ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onPick(text) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDrawer(
    shizuku: Boolean,
    a11y: Boolean,
    close: () -> Unit,
    onNewChat: () -> Unit,
    onSkills: () -> Unit,
    onSandbox: () -> Unit,
    onTools: () -> Unit,
    onAutomations: () -> Unit,
    onSettings: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(0.82f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EtaColors.Blue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Psychology, null, tint = EtaColors.Blue, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("OuA.c", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("本机智能助手", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(22.dp))

            DrawerItem(Icons.Default.Bolt, "新对话", EtaColors.Blue, onNewChat)
            DrawerItem(Icons.Default.Extension, "技能中心", EtaColors.Green, onSkills)
            DrawerItem(Icons.Default.Build, "工具箱", EtaColors.Teal, onTools)
            DrawerItem(Icons.Default.AutoAwesome, "自动化", EtaColors.Indigo, onAutomations)
            DrawerItem(Icons.Default.Terminal, "AI 沙盒", EtaColors.Purple, onSandbox)
            DrawerItem(Icons.Default.Settings, "设置", EtaColors.Slate, onSettings)

            Spacer(Modifier.height(20.dp))
            EtaSectionLabel("连接状态")
            EtaCard {
                EtaRow(
                    icon = Icons.Default.Bolt,
                    iconColor = if (shizuku) EtaColors.Green else EtaColors.Slate,
                    title = "Shizuku",
                    subtitle = if (shizuku) "已连接 · ADB 级能力可用" else "未连接 · 点击状态栏配置"
                )
                EtaDivider()
                EtaRow(
                    icon = Icons.Default.CheckCircle,
                    iconColor = if (a11y) EtaColors.Green else EtaColors.Slate,
                    title = "无障碍服务",
                    subtitle = if (a11y) "已开启 · 可操控界面" else "未开启 · 点击状态栏配置"
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "设计灵感源自开源项目 Eta（GPL-3.0）",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun DrawerItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EtaIconBox(icon, color)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatusCapsule(
    shizuku: Boolean,
    a11y: Boolean,
    onShizukuClick: () -> Unit,
    onA11yClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusChip(
            label = if (shizuku) "Shizuku 已连接" else "Shizuku 未连接",
            active = shizuku,
            onClick = onShizukuClick,
            modifier = Modifier.weight(1f)
        )
        StatusChip(
            label = if (a11y) "无障碍已开启" else "无障碍未开启",
            active = a11y,
            onClick = onA11yClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatusChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (active) EtaColors.Green else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 渲染项：单条消息，或聚合的「工作过程时间线」 */
private sealed class ChatItem {
    data class Single(val msg: UiMessage) : ChatItem()
    data class Process(val steps: List<UiMessage>, val id: Long) : ChatItem()
}

/** 把连续的 LOG 消息聚合为一条可展开的工作过程，其余消息保持单条 */
private fun groupMessages(messages: List<UiMessage>): List<ChatItem> {
    val result = mutableListOf<ChatItem>()
    var buffer = mutableListOf<UiMessage>()
    fun flush() {
        if (buffer.isNotEmpty()) {
            result.add(ChatItem.Process(buffer.toList(), buffer.first().id))
            buffer = mutableListOf()
        }
    }
    for (msg in messages) {
        if (msg.role == UiMessage.Role.LOG) {
            buffer.add(msg)
        } else {
            flush()
            result.add(ChatItem.Single(msg))
        }
    }
    flush()
    return result
}

@Composable
private fun MessageBubble(msg: UiMessage) {
    when (msg.role) {
        UiMessage.Role.USER -> UserBubble(msg.text)
        UiMessage.Role.ASSISTANT -> AssistantBubble(msg.text, msg.streaming)
        UiMessage.Role.LOG -> LogLine(msg.text)
        UiMessage.Role.ERROR -> ErrorBubble(msg.text)
    }
}

/** Eta 风格工作过程时间线：折叠时一行摘要，展开后带连线的时间线 */
@Composable
private fun WorkProcessTimeline(steps: List<UiMessage>) {
    // 默认展开，让用户能直接看到 AI 的完整思考/执行流程
    var expanded by remember { mutableStateOf(true) }
    val doneCount = steps.count { it.phase == UiMessage.Phase.TOOL || it.phase == UiMessage.Phase.RESULT }
    val hasRisk = steps.any { it.phase == UiMessage.Phase.RISK }
    val riskCount = steps.count { it.phase == UiMessage.Phase.RISK }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Psychology,
                    contentDescription = null,
                    tint = EtaColors.Blue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("思考过程", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${steps.size} 个步骤 · 执行 $doneCount" +
                            if (hasRisk) " · $riskCount 次风险确认" else " · 无风险操作",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp, start = 4.dp)) {
                    steps.forEachIndexed { index, step ->
                        TimelineRow(step, isLast = index == steps.lastIndex)
                    }
                }
            }
        }
    }
}

/** 时间线单个节点：左侧圆点 + 连线，右侧阶段文本 */
@Composable
private fun TimelineRow(step: UiMessage, isLast: Boolean) {
    val (icon, color) = when (step.phase) {
        UiMessage.Phase.RISK -> Icons.Default.Shield to StatusColors.Warning
        UiMessage.Phase.TOOL -> Icons.Default.Build to StatusColors.Success
        UiMessage.Phase.RESULT -> Icons.Default.CheckCircle to StatusColors.Success
        UiMessage.Phase.DONE -> Icons.Default.CheckCircle to StatusColors.Success
        UiMessage.Phase.RETRY -> Icons.Default.Warning to StatusColors.Error
        UiMessage.Phase.ROUND -> Icons.Default.Bolt to EtaColors.Blue
        UiMessage.Phase.THINKING, UiMessage.Phase.NONE -> Icons.Default.Psychology to StatusColors.Idle
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f).padding(bottom = 8.dp, top = 2.dp)) {
            Text(
                phaseLabel(step.phase),
                fontSize = 10.sp,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                step.text,
                fontSize = 12.sp,
                fontFamily = AppFonts.Mono,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** 阶段中文标签，让思考流程一眼可读 */
private fun phaseLabel(phase: UiMessage.Phase): String = when (phase) {
    UiMessage.Phase.ROUND -> "轮次"
    UiMessage.Phase.THINKING -> "思考"
    UiMessage.Phase.TOOL -> "执行工具"
    UiMessage.Phase.RESULT -> "结果"
    UiMessage.Phase.RISK -> "风险确认"
    UiMessage.Phase.DONE -> "完成"
    UiMessage.Phase.RETRY -> "重试"
    UiMessage.Phase.NONE -> "信息"
}

@Composable
private fun UserBubble(text: String) {
    val hasCodeBlock = remember(text) { CodeHighlighter.parseMessage(text).any { it is CodeHighlighter.Block.Code } }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Card(
            shape = RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            if (hasCodeBlock) {
                // 用户消息里若含代码块，同样复用聊天富文本组件（高亮 + 运行）
                RichMessageText(
                    text = text,
                    modifier = Modifier.padding(10.dp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(text, modifier = Modifier.padding(12.dp), fontSize = 15.sp)
            }
        }
    }
}

/** Eta 风格：助手回复不带气泡。流式期间用普通文本+光标避免高亮解析闪烁，完成后切富文本组件 */
@Composable
private fun AssistantBubble(text: String, streaming: Boolean = false) {
    if (streaming) {
        val cursor by rememberInfiniteTransition(label = "cursor").animateFloat(
            initialValue = 1f, targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cursorAlpha"
        )
        Row(modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)) {
            Text(
                text,
                fontSize = 15.sp,
                fontFamily = AppFonts.Default,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text("▍", fontSize = 15.sp, color = EtaColors.Blue.copy(alpha = cursor))
        }
    } else {
        RichMessageText(
            text = text,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ErrorBubble(text: String) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text, modifier = Modifier.padding(12.dp), fontSize = 14.sp)
    }
}

@Composable
private fun LogLine(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Bolt,
            contentDescription = null,
            tint = EtaColors.Blue,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            fontSize = 12.sp,
            fontFamily = AppFonts.Mono,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApprovalDialog(request: UiApproval, onDecide: (Boolean, Boolean) -> Unit) {
    var remember by remember { mutableStateOf(false) }
    val danger = request.risk == RiskLevel.DANGEROUS
    val riskColor = when (request.risk) {
        RiskLevel.DANGEROUS -> MaterialTheme.colorScheme.error
        RiskLevel.MODERATE -> EtaColors.Amber
        else -> EtaColors.Green
    }
    val riskLabel = when (request.risk) {
        RiskLevel.DANGEROUS -> "高危操作"
        RiskLevel.MODERATE -> "需要确认"
        else -> "普通操作"
    }

    AlertDialog(
        onDismissRequest = { onDecide(false, false) },
        icon = {
            Icon(
                Icons.Default.Bolt,
                contentDescription = null,
                tint = riskColor,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text(if (danger) "危险操作确认" else "操作确认") },
        text = {
            Column {
                Text("AI 请求执行以下操作：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        request.describe,
                        modifier = Modifier.padding(12.dp),
                        fontFamily = AppFonts.Mono,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(riskColor))
                    Spacer(Modifier.width(8.dp))
                    Text("风险等级：$riskLabel", color = riskColor, fontWeight = FontWeight.SemiBold)
                }
                if (danger) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "该操作可能影响你的设备或产生费用，请确认无误后再允许。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.clickable { remember = !remember },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = remember,
                        onCheckedChange = { remember = it }
                    )
                    Text("本次会话内不再询问", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDecide(true, remember) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) { Text("允许") }
        },
        dismissButton = {
            TextButton(onClick = { onDecide(false, false) }) { Text("拒绝") }
        }
    )
}

private fun openShizukuGuide(context: Context) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (intent != null) context.startActivity(intent)
        else Toast.makeText(context, "请先安装 Shizuku 并通过 ADB/Root 激活", Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
    }
}
