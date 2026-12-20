package com.ouac.app.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.InstallDesktop
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.ouac.app.OuAApplication
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.util.PermissionHelper
import rikka.shizuku.Shizuku

class OnboardingActivity : ComponentActivity() {

    private val helper by lazy { PermissionHelper.get(this) }
    private var refreshTick by mutableIntStateOf(0)
    private var shizukuRegistered = false

    private val requestRuntime = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        runOnUiThread { refreshTick++ }
    }

    private val REQ_SHIZUKU = 1024

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val store = (application as OuAApplication).store
        if (store.onboardingDone) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        try {
            Shizuku.addRequestPermissionResultListener(shizukuListener)
            shizukuRegistered = true
        } catch (_: Throwable) { }

        val vm = ViewModelProvider(this)[MainViewModel::class.java]

        setContent {
            val tm by vm.themeMode.collectAsState()
            val asd by vm.accentSeed.collectAsState()
            val ps by vm.paletteStyle.collectAsState()
            val pb by vm.pureBlack.collectAsState()
            OuACTheme(tm, asd, ps, pb) {
                OnboardingRoot(
                    helper = helper,
                    refreshTick = refreshTick,
                    onRequestRuntime = { requestRuntime.launch(helper.runtimePermissions()) },
                    onRequestShizuku = {
                        try {
                            Shizuku.requestPermission(REQ_SHIZUKU)
                        } catch (_: Throwable) {
                            Toast.makeText(this, "请求 Shizuku 授权失败", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenShizuku = {
                        helper.shizukuLaunchIntent()?.let { startActivity(it) }
                            ?: startActivity(helper.shizukuDownloadIntent())
                    },
                    onOpenSettings = { intent ->
                        try { startActivity(intent) } catch (_: Throwable) {
                            Toast.makeText(this, "无法打开该系统设置", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRefresh = { refreshTick++ },
                    onFinish = {
                        store.onboardingDone = true
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
    }

    override fun onDestroy() {
        if (shizukuRegistered) {
            try { Shizuku.removeRequestPermissionResultListener(shizukuListener) } catch (_: Throwable) { }
        }
        super.onDestroy()
    }
}

@Composable
private fun OnboardingRoot(
    helper: PermissionHelper,
    refreshTick: Int,
    onRequestRuntime: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenSettings: (Intent) -> Unit,
    onRefresh: () -> Unit,
    onFinish: () -> Unit
) {
    var page by remember { mutableIntStateOf(0) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (page == 0) {
            WelcomePage(onNext = { page = 1 })
        } else {
            PermissionPage(
                helper = helper,
                refreshTick = refreshTick,
                onRequestRuntime = onRequestRuntime,
                onRequestShizuku = onRequestShizuku,
                onOpenShizuku = onOpenShizuku,
                onOpenSettings = onOpenSettings,
                onRefresh = onRefresh,
                onBack = { page = 0 },
                onFinish = onFinish
            )
        }
    }
}

@Composable
private fun WelcomePage(onNext: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // 柔和多彩渐变头图（Eta 欢迎页风格）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .background(etaWelcomeBrush())
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Text(
                    "OuA.c",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A2340)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "你的 AI，专属懂你，高效贴心",
                    fontSize = 15.sp,
                    color = Color(0xFF4A5570)
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text("为你准备", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))

            // 2 列彩色功能卡片
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    icon = Icons.Default.SmartToy,
                    color = EtaColors.Blue,
                    title = "自然语言操控",
                    desc = "说一句话，自动规划并调用工具完成任务",
                    modifier = Modifier.weight(1f)
                )
                FeatureCard(
                    icon = Icons.Default.Bolt,
                    color = EtaColors.Purple,
                    title = "免 Root 高权限",
                    desc = "通过 Shizuku 获得 ADB 级能力，无需 Root",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    icon = Icons.Default.Terminal,
                    color = EtaColors.Amber,
                    title = "隔离沙盒",
                    desc = "AI 的 shell 操作在受限沙盒内执行，可审计",
                    modifier = Modifier.weight(1f)
                )
                FeatureCard(
                    icon = Icons.Default.Extension,
                    color = EtaColors.Green,
                    title = "技能扩展",
                    desc = "安装 Skills，让 AI 掌握更多专业能力",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(18.dp))
            Text("更多能力", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            EtaCard {
                EtaRow(Icons.Default.Lock, EtaColors.Red, "危险操作确认", "涉及安全的操作一律先征得你的同意")
                EtaDivider()
                EtaRow(Icons.Default.Download, EtaColors.Cyan, "多模型与免费额度", "自带 Key，也可使用公开免密网关")
                EtaDivider()
                EtaRow(Icons.Default.Science, EtaColors.Indigo, "记忆 · 定时 · 联网", "长期记忆、定时任务与联网搜索")
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "设计灵感源自开源项目 Eta（Mangi-11/Eta，GPL-3.0）",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("开始配置", fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FeatureCard(
    icon: ImageVector,
    color: Color,
    title: String,
    desc: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.height(150.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            EtaIconBox(icon, color, size = 40.dp)
            Spacer(Modifier.height(14.dp))
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun PermissionPage(
    helper: PermissionHelper,
    refreshTick: Int,
    onRequestRuntime: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenSettings: (Intent) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val states = remember(refreshTick) { helper.all() }
    val granted = states.count { it.granted }
    val requiredReady = states.filter { it.required }.all { it.granted }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("权限配置", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "需要 Root 的能力已由 Shizuku 替代 · 无需 Root",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("已授权 $granted / ${states.size}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(12.dp))
            LinearProgressIndicator(
                progress = { granted / states.size.toFloat() },
                modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
            )
        }
        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            states.forEach { state ->
                PermissionCard(
                    state = state,
                    icon = iconFor(state.key),
                    onAction = {
                        when (state.key) {
                            "phone" -> onRequestRuntime()
                            "notification" -> {
                                if (state.runtimePermission != null) onRequestRuntime()
                                else state.settingsIntent?.let { onOpenSettings(it) }
                            }
                            "shizuku" -> {
                                if (!helper.shizukuInstalled()) onOpenShizuku()
                                else if (!helper.shizukuBinderAlive()) onOpenShizuku()
                                else onRequestShizuku()
                            }
                            else -> state.settingsIntent?.let { onOpenSettings(it) }
                        }
                    }
                )
            }
            Text(
                "说明：带「必需」标记的权限用于核心功能；其余为可选增强，可稍后在设置中开启。",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        Button(
            onClick = onFinish,
            enabled = requiredReady,
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 8.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.CheckCircle, null)
            Spacer(Modifier.width(8.dp))
            Text(if (requiredReady) "进入 OuA.c" else "请先开启必需权限（无障碍）")
        }
    }
}

@Composable
private fun PermissionCard(
    state: PermissionHelper.PermState,
    icon: ImageVector,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EtaIconBox(
                icon = icon,
                color = if (state.granted) EtaColors.Green else EtaColors.Blue,
                size = 40.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (state.required) {
                        Text("必需", fontSize = 10.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                    if (state.viaShizuku) {
                        Text("免 Root", fontSize = 10.sp, color = EtaColors.Blue)
                    }
                }
                Text(state.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            if (state.granted) {
                Icon(Icons.Default.CheckCircle, "已授权", tint = EtaColors.Green, modifier = Modifier.size(28.dp))
            } else {
                OutlinedButton(onClick = onAction, shape = RoundedCornerShape(10.dp)) {
                    Text("去授权", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun iconFor(key: String): ImageVector = when (key) {
    "a11y" -> Icons.Default.Accessibility
    "shizuku" -> Icons.Default.Bolt
    "phone" -> Icons.Default.PhoneAndroid
    "notification" -> Icons.Default.Notifications
    "overlay" -> Icons.Default.Layers
    "battery" -> Icons.Default.BatteryChargingFull
    "install" -> Icons.Default.InstallDesktop
    else -> Icons.Default.Science
}
