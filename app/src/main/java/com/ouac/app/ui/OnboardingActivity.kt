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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.ouac.app.OuAApplication
import com.ouac.app.ui.theme.AccentSeed
import com.ouac.app.ui.theme.OuACTheme
import com.ouac.app.ui.theme.PaletteStyle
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

        // 已完成引导则直接进入主界面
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
            OuACTheme(
                themeMode = tm,
                accentSeed = asd,
                paletteStyle = ps,
                pureBlack = pb
            ) {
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
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(accent.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.SmartToy, contentDescription = null,
                tint = accent, modifier = Modifier.size(52.dp)
            )
        }
        Text(
            "OuA.c", fontSize = 40.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "本机智能助手 · On-device AI Agent",
            fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        FeatureRow(Icons.Default.SmartToy, "自然语言操控", "说一句话，自动规划并调用工具完成任务")
        FeatureRow(Icons.Default.Bolt, "免 Root 高权限", "通过 Shizuku 获得 ADB 级能力，无需 Root")
        FeatureRow(Icons.Default.Terminal, "隔离沙盒", "AI 的 shell 操作在受限沙盒内执行，可审计")
        FeatureRow(Icons.Default.Lock, "危险操作确认", "涉及安全的操作一律先征得你的同意")

        Spacer(Modifier.height(8.dp))
        Text(
            "设计灵感源自开源项目 Eta（Mangi-11/Eta，GPL-3.0）",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("开始配置", fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(42.dp).background(
                MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, null,
                modifier = Modifier.clickable { onBack() }.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("权限配置", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "需要 Root 的能力已由 Shizuku 替代 · 无需 Root",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("已授权 $granted / ${states.size}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(12.dp))
            LinearProgressIndicator(
                progress = granted / states.size.toFloat(),
                modifier = Modifier.weight(1f).height(6.dp)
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
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(40.dp).background(
                    MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (state.required) {
                        Text(
                            "必需", fontSize = 10.sp, color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (state.viaShizuku) {
                        Text("免 Root", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    state.desc, fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2
                )
            }
            if (state.granted) {
                Icon(
                    Icons.Default.CheckCircle, "已授权",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)
                )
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
