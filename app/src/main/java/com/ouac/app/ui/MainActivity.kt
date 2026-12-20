package com.ouac.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.OuAApplication
import com.ouac.app.device.RiskLevel
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.StatusColors
import com.ouac.app.ui.theme.Teal40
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
    val grouped = remember(messages) { groupMessages(messages) }

    LaunchedEffect(grouped.size) {
        if (grouped.isNotEmpty()) listState.animateScrollToItem(grouped.size - 1)
    }
    LaunchedEffect(Unit) {
        vm.toast.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.SmartToy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "OuA.c",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "本机智能助手",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { context.startActivity(Intent(context, SandboxActivity::class.java)) }) {
                        Icon(Icons.Default.Terminal, contentDescription = "AI 沙盒")
                    }
                    IconButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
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
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                        placeholder = { Text("说点什么，例如：打开设置…") },
                        shape = RoundedCornerShape(20.dp),
                        maxLines = 4,
                        enabled = !running
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val text = input.trim()
                            if (text.isNotEmpty()) {
                                vm.send(text)
                                input = ""
                            }
                        },
                        modifier = Modifier.size(56.dp),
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
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 状态胶囊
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
                    horizontal = 12.dp, vertical = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
private fun StatusCapsule(
    shizuku: Boolean,
    a11y: Boolean,
    onShizukuClick: () -> Unit,
    onA11yClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
    val color = if (active) Teal40 else MaterialTheme.colorScheme.onSurfaceVariant
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                label,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        },
        modifier = modifier.height(34.dp),
        colors = AssistChipDefaults.assistChipColors(
            labelColor = color,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    )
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
    val surface = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = surface),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // 摘要行
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("工作过程", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
            // 展开的时间线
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
        UiMessage.Phase.ROUND -> Icons.Default.Bolt to MaterialTheme.colorScheme.primary
        UiMessage.Phase.THINKING, UiMessage.Phase.NONE -> Icons.Default.Psychology to StatusColors.Idle
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        // 左：图标 + 竖线
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.16f)),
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
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            Text(text, modifier = Modifier.padding(12.dp), fontSize = 15.sp)
        }
    }
}

@Composable
private fun AssistantBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Card(
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(0.9f).animateContentSize()
        ) {
            Text(text, modifier = Modifier.padding(14.dp), fontSize = 15.sp)
        }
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
            .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Bolt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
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
        RiskLevel.MODERATE -> Color(0xFFFFA726)
        else -> Teal40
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
                    Box(
                        Modifier.size(10.dp).clip(CircleShape).background(riskColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("风险等级：$riskLabel", color = riskColor, fontWeight = FontWeight.SemiBold)
                }
                if (danger) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "⚠️ 该操作可能影响你的设备或产生费用，请确认无误后再允许。",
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
