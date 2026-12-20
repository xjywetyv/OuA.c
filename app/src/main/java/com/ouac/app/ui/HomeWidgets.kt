package com.ouac.app.ui

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ouac.app.ui.theme.AppFonts
import com.ouac.app.ui.theme.EtaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 首页小组件集（ETA 风格）：既实用又装饰。
 * 全部为无状态/自取依赖的公开组件，可直接插进任意界面。
 */

/** 顶部问候 + 实时时间日期卡（装饰 + 信息） */
@Composable
fun GreetingWidget(modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(Date()) }
    DisposableEffect(Unit) {
        val tick = object : Runnable {
            override fun run() {
                now = Date()
                handler.postDelayed(this, 30_000)
            }
        }
        handler.post(tick)
        onDispose { handler.removeCallbacks(tick) }
    }
    val hour = SimpleDateFormat("HH", Locale.getDefault()).format(now).toIntOrNull() ?: 12
    val greeting = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }
    val dateText = SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(now)
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "$greeting，我是 OuA.c",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = AppFonts.Default
            )
            Spacer(Modifier.height(2.dp))
            Text(dateText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            timeText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = AppFonts.Mono,
            color = EtaColors.Blue
        )
    }
}

private val handler = android.os.Handler(android.os.Looper.getMainLooper())

/** 快捷磁贴：6 个可点击入口（功能 + 装饰） */
@Composable
fun QuickTilesWidget(
    onNewChat: () -> Unit,
    onSkills: () -> Unit,
    onSandbox: () -> Unit,
    onTools: () -> Unit,
    onAutomations: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tiles = listOf(
        TileData("新对话", Icons.AutoMirrored.Filled.Chat, EtaColors.Blue, onNewChat),
        TileData("技能中心", Icons.Default.Extension, EtaColors.Green, onSkills),
        TileData("工具箱", Icons.Default.Build, EtaColors.Teal, onTools),
        TileData("自动化", Icons.Default.AutoAwesome, EtaColors.Indigo, onAutomations),
        TileData("AI 沙盒", Icons.Default.Terminal, EtaColors.Purple, onSandbox),
        TileData("联网搜索", Icons.Default.Search, EtaColors.Amber, {
            context.sendBroadcast(Intent("com.ouac.app.ACTION_WEB_SEARCH_SHORTCUT"))
        }),
        TileData("深度思考", Icons.Default.Psychology, EtaColors.Pink, {
            context.sendBroadcast(Intent("com.ouac.app.ACTION_DEEP_THINK_SHORTCUT"))
        }),
        TileData("电池状态", Icons.Default.BatteryChargingFull, EtaColors.Green, {
            context.sendBroadcast(Intent("com.ouac.app.ACTION_QUERY_BATTERY"))
        }),
        TileData("设置", Icons.Default.Settings, EtaColors.Slate, onSettings)
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "快捷操作",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            // 3 列 2 行网格
            for (row in tiles.chunked(3)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { tile ->
                        QuickTile(tile, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private data class TileData(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit
)

@Composable
private fun QuickTile(tile: TileData, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = tile.onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tile.color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(tile.icon, contentDescription = null, tint = tile.color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(tile.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** 设备状态小卡：电量 + 连接状态（信息 + 装饰，点击可跳转设置） */
@Composable
fun DeviceStatusWidget(
    shizuku: Boolean,
    a11y: Boolean,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val battery by remember {
        mutableStateOf(readBattery(context))
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth().clickable(onClick = onSettings)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = if (battery > 20) EtaColors.Green else EtaColors.Amber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("设备状态", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    if (battery >= 0) "$battery%" else "电量未知",
                    fontSize = 12.sp,
                    fontFamily = AppFonts.Mono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (battery >= 0) {
                Spacer(Modifier.height(8.dp))
                val progress by animateFloatAsState(targetValue = battery / 100f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (battery > 20) EtaColors.Green else EtaColors.Amber,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusTag("Shizuku", shizuku, Modifier.weight(1f))
                StatusTag("无障碍", a11y, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatusTag(label: String, ok: Boolean, modifier: Modifier = Modifier) {
    val color = if (ok) EtaColors.Green else EtaColors.Slate
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(label, fontSize = 11.sp, color = color)
        Spacer(Modifier.weight(1f))
        Text(if (ok) "正常" else "未启", fontSize = 10.sp, fontFamily = AppFonts.Mono, color = color)
    }
}

private fun readBattery(context: Context): Int = try {
    val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    if (level >= 0 && scale > 0) level * 100 / scale else -1
} catch (_: Exception) {
    -1
}
