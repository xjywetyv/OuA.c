package com.ouac.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.device.RiskLevel
import com.ouac.app.ui.theme.AppFonts
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vm: MainViewModel

    private val requestPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 首次启动先走引导页，完成授权后才进入主界面
        if (!(application as com.ouac.app.OuAApplication).store.onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        vm = ViewModelProvider(this)[MainViewModel::class.java]

        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.CALL_PHONE)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.SEND_SMS)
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
                ChatScreen(vm = vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::vm.isInitialized) vm.refreshStatus()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: MainViewModel) {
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

    LaunchedEffect(grouped.size) {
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
                                input = "请深度思考：" + input
                            }
                            SuggestChip("全部技能", EtaColors.Green) {
                                context.startActivity(Intent(context, SkillsActivity::class.java))
                            }
                            SuggestChip("联网搜索", EtaColors.Amber) {
                                input = "请联网搜索：" + input
                            }
                            SuggestChip("沙盒终端", EtaColors.Purple) {
                                context.startActivity(Intent(context, SandboxActivity::class.java))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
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

                if (messages.size == 1) {
                    // 空状态：欢迎语 + 快捷提问（Eta 首页那种清爽留白）
                    WelcomeHint(
                        suggestions = listOf(
                            "检查一下我的设备状态",
                            "列出所有可用技能",
                            "联网搜索今天的科技新闻",
                            "打开设置并调低亮度"
                        ),
                        onPick = sendMessage
                    )
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp, vertical = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
        UiMessage.Role.ASSISTANT -> AssistantBubble(msg.text)
        UiMessage.Role.LOG -> LogLine(msg.text)
        UiMessage.Role.ERROR -> ErrorBubble(msg.text)
    }
}

/** Eta 风格工作过程时间线：折叠时一行摘要，展开后带连线的时间线 */
@Composable
private fun WorkProcessTimeline(steps: List<UiMessage>) {
    var expanded by remember { mutableStateOf(false) }
    val doneCount = steps.count { it.phase == UiMessage.Phase.TOOL || it.phase == UiMessage.Phase.RESULT }
    val hasRisk = steps.any { it.phase == UiMessage.Phase.RISK }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().animateContentSize()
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
                    Text("深度思考", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${steps.size} 个步骤 · 执行 $doneCount" + if (hasRisk) " · 含风险确认" else "",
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
        Text(
            step.text,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp, top = 2.dp).weight(1f)
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Card(
            shape = RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            Text(text, modifier = Modifier.padding(12.dp), fontSize = 15.sp)
        }
    }
}

/** Eta 风格：助手回复不带气泡；文本直接排版，代码块用科技风卡片渲染 */
@Composable
private fun AssistantBubble(text: String) {
    val blocks = remember(text) { CodeHighlighter.parseMessage(text) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is CodeHighlighter.Block.Text -> {
                    if (block.content.isNotBlank()) {
                        Text(
                            block.content,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 23.sp,
                            fontFamily = AppFonts.Default,
                            modifier = Modifier.fillMaxWidth().animateContentSize()
                        )
                    }
                }
                is CodeHighlighter.Block.Code -> CodeBlockCard(block.lang, block.code)
            }
        }
    }
}

/** 科技风代码块卡片：斜线纹理头 + 语法高亮 + 复制/预览/运行 */
@Composable
private fun CodeBlockCard(lang: String, code: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as com.ouac.app.OuAApplication
    val hScroll = rememberScrollState()

    var copied by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var runResult by remember { mutableStateOf<CodeRunner.RunResult?>(null) }
    var showPreview by remember { mutableStateOf(false) }
    var expandedOutput by remember { mutableStateOf(true) }

    val canRun = CodeRunner.canRun(lang)
    val canPreview = CodeRunner.canPreview(lang)
    val diagColor = Color(0xFF1F6FEB)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1117)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // 科技风斜线纹理头部
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .drawBehind {
                        drawRect(Color(0xFF161B22))
                        val step = 14f
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(
                                color = diagColor.copy(alpha = 0.22f),
                                start = Offset(x, size.height),
                                end = Offset(x + size.height, 0f),
                                strokeWidth = 1.5f
                            )
                            x += step
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (lang.isBlank()) "CODE" else lang.uppercase(),
                        fontFamily = AppFonts.Mono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF79C0FF)
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("code", code))
                        copied = true
                        scope.launch {
                            kotlinx.coroutines.delay(1200)
                            copied = false
                        }
                    }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Default.ContentCopy, contentDescription = "复制代码",
                            tint = if (copied) Color(0xFF7EE787) else Color(0xFF8B949E),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (canPreview) {
                        IconButton(onClick = { showPreview = true }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Default.Visibility, contentDescription = "预览 HTML",
                                tint = Color(0xFFD2A8FF), modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (canRun) {
                        IconButton(
                            onClick = {
                                if (!running) {
                                    running = true
                                    runResult = null
                                    scope.launch {
                                        runResult = CodeRunner.run(app.deviceController.distro(), lang, code)
                                        expandedOutput = true
                                        running = false
                                    }
                                }
                            },
                            modifier = Modifier.size(30.dp),
                            enabled = !running
                        ) {
                            if (running) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp), strokeWidth = 2.dp,
                                    color = Color(0xFF7EE787)
                                )
                            } else {
                                Icon(
                                    Icons.Default.PlayArrow, contentDescription = "运行代码",
                                    tint = Color(0xFF7EE787), modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 高亮代码（等宽内置字体，可横向滚动）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = CodeHighlighter.highlight(code, lang),
                    fontFamily = AppFonts.Mono,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    style = TextStyle(color = CodeHighlighter.Colors.Plain)
                )
            }

            // 运行结果折叠区
            runResult?.let { result ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF010409))
                        .clickable { expandedOutput = !expandedOutput }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (result.success) "● 运行完成" else "● 运行失败",
                            fontFamily = AppFonts.Mono, fontSize = 11.sp,
                            color = if (result.success) Color(0xFF7EE787) else Color(0xFFFF7B72)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${result.elapsedMs} ms", fontFamily = AppFonts.Mono,
                            fontSize = 10.sp, color = Color(0xFF6E7681)
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (expandedOutput) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null, tint = Color(0xFF6E7681), modifier = Modifier.size(16.dp)
                        )
                    }
                    if (expandedOutput) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            result.output,
                            fontFamily = AppFonts.Mono, fontSize = 11.sp,
                            lineHeight = 16.sp, color = Color(0xFFC9D1D9)
                        )
                    }
                }
            }
        }
    }

    if (showPreview) {
        HtmlPreviewDialog(html = CodeRunner.wrapHtmlForPreview(code), onDismiss = { showPreview = false })
    }
}

/** 内置 WebView 的 HTML 预览弹窗 */
@Composable
private fun HtmlPreviewDialog(html: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("HTML 预览", fontFamily = AppFonts.Mono, fontWeight = FontWeight.Bold) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = WebViewClient()
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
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
            fontFamily = FontFamily.Monospace,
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
                        fontFamily = FontFamily.Monospace,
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
