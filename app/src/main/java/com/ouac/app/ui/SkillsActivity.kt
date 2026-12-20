package com.ouac.app.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ouac.app.OuAApplication
import com.ouac.app.agent.skill.SkillStore
import com.ouac.app.agent.skill.SkillsCatalog
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

class SkillsActivity : ComponentActivity() {

    private val pickZip = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) pendingZipUri = uri
    }

    private var pendingZipUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OuAApplication
        val vm = ViewModelProvider(this)[MainViewModel::class.java]

        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val accentSeed by vm.accentSeed.collectAsStateWithLifecycle()
            val paletteStyle by vm.paletteStyle.collectAsStateWithLifecycle()
            val pureBlack by vm.pureBlack.collectAsStateWithLifecycle()
            OuACTheme(themeMode, accentSeed, paletteStyle, pureBlack) {
                SkillsScreen(
                    store = app.skillStore,
                    onBack = { finish() },
                    onPickZip = { pickZip.launch("application/zip") },
                    consumeZipUri = { pendingZipUri.also { pendingZipUri = null } },
                    toast = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsScreen(
    store: SkillStore,
    onBack: () -> Unit,
    onPickZip: () -> Unit,
    consumeZipUri: () -> Uri?,
    toast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    val skills = remember(refresh) { SkillsCatalog.skills }
    val installedIds = remember(refresh) { store.installedSkills.map { it.id }.toSet() }

    var showInstall by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<SkillsCatalog.Skill?>(null) }

    // 处理从文件选择器返回的 ZIP
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val uri = consumeZipUri()
        if (uri != null) {
            val md = readSkillFromZip(context, uri)
            if (md != null) {
                val skill = SkillStore.parseSkillMarkdown(md, "zip")
                if (skill != null) {
                    store.add(skill)
                    refresh++
                    toast("已安装技能：${skill.name}")
                } else toast("ZIP 中未找到有效的 SKILL.md")
            } else toast("无法从 ZIP 读取 SKILL.md")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("技能中心", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("内置 ${skills.count { !it.isInstalled }} · 已安装 ${installedIds.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { showInstall = true }) {
                        Icon(Icons.Default.Add, contentDescription = "安装技能")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            Button(
                onClick = { showInstall = true },
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("安装技能")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                EtaSectionLabel("已安装技能")
                EtaCard {
                    val installed = skills.filter { it.isInstalled }
                    if (installed.isEmpty()) {
                        Text(
                            "还没有安装技能。点击右下角「安装技能」，从 GitHub 链接、ZIP 包或粘贴 SKILL.md 导入。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        installed.forEachIndexed { idx, skill ->
                            SkillRow(
                                skill = skill,
                                enabled = skill.enabled,
                                onToggle = { store.setEnabled(skill.id, !skill.enabled); refresh++ },
                                onClick = { detail = skill },
                                onDelete = { store.remove(skill.id); refresh++; toast("已卸载：${skill.name}") }
                            )
                            if (idx < installed.lastIndex) EtaDivider()
                        }
                    }
                }
            }
            item {
                EtaSectionLabel("内置技能")
                EtaCard {
                    val builtin = skills.filter { !it.isInstalled }
                    builtin.forEachIndexed { idx, skill ->
                        SkillRow(
                            skill = skill,
                            enabled = skill.enabled,
                            onToggle = null,
                            onClick = { detail = skill },
                            onDelete = null
                        )
                        if (idx < builtin.lastIndex) EtaDivider()
                    }
                }
            }
            item {
                Text(
                    "技能以 SKILL.md 描述（YAML 头部 name/description + 正文指令）。安装后可让 AI 通过 list_skills / use_skill 调用。技能机制的设计灵感源自开源项目 Eta（GPL-3.0）。",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (showInstall) {
        InstallDialog(
            onDismiss = { showInstall = false },
            onPasted = { md ->
                val skill = SkillStore.parseSkillMarkdown(md, "manual")
                if (skill != null) {
                    store.add(skill)
                    refresh++
                    toast("已安装技能：${skill.name}")
                    true
                } else {
                    toast("无法解析：请包含 name 与正文")
                    false
                }
            },
            onUrl = { url ->
                scope.launch {
                    toast("正在下载技能…")
                    val md = fetchSkillFromUrl(url)
                    if (md != null) {
                        val skill = SkillStore.parseSkillMarkdown(md, "url")
                        if (skill != null) {
                            store.add(skill)
                            refresh++
                            toast("已安装技能：${skill.name}")
                        } else toast("链接内容不是有效的 SKILL.md")
                    } else toast("下载失败，请检查链接")
                }
            },
            onZip = {
                showInstall = false
                onPickZip()
            }
        )
    }

    detail?.let { skill ->
        SkillDetailDialog(skill = skill, onDismiss = { detail = null })
    }
}

@Composable
private fun SkillRow(
    skill: SkillsCatalog.Skill,
    enabled: Boolean,
    onToggle: (() -> Unit)?,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EtaIconBox(
            icon = Icons.Default.Extension,
            color = if (skill.isInstalled) EtaColors.Green else EtaColors.Blue
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(skill.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                skill.description,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        if (onToggle != null) {
            Switch(checked = enabled, onCheckedChange = { onToggle() })
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "卸载", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstallDialog(
    onDismiss: () -> Unit,
    onPasted: (String) -> Boolean,
    onUrl: (String) -> Unit,
    onZip: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    var pasteText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("安装技能") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TabChip("粘贴", tab == 0, EtaColors.Blue) { tab = 0 }
                    TabChip("链接", tab == 1, EtaColors.Purple) { tab = 1 }
                    TabChip("ZIP", tab == 2, EtaColors.Amber) { tab = 2 }
                }
                Spacer(Modifier.height(14.dp))
                when (tab) {
                    0 -> {
                        Text("粘贴 SKILL.md 内容：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pasteText,
                            onValueChange = { pasteText = it },
                            placeholder = {
                                Text("---\nname: 我的技能\ndescription: 技能说明\n---\n在这里写技能指令正文…")
                            },
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            maxLines = 12
                        )
                    }
                    1 -> {
                        Text("GitHub raw / 任意 SKILL.md 直链：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = urlText,
                            onValueChange = { urlText = it },
                            placeholder = { Text("https://raw.githubusercontent.com/.../SKILL.md") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    2 -> {
                        Text(
                            "从本地 ZIP 包安装。ZIP 内需包含 SKILL.md（可位于根目录或任意子目录）。",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (tab) {
                        0 -> if (onPasted(pasteText)) onDismiss()
                        1 -> if (urlText.isNotBlank()) { onUrl(urlText.trim()); onDismiss() }
                        2 -> onZip()
                    }
                },
                enabled = when (tab) {
                    0 -> pasteText.isNotBlank()
                    1 -> urlText.isNotBlank()
                    else -> true
                }
            ) {
                Text(when (tab) { 2 -> "选择文件" else -> "安装" })
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun TabChip(label: String, selected: Boolean, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant))
        Text(label, fontSize = 13.sp, color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SkillDetailDialog(skill: SkillsCatalog.Skill, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Description, contentDescription = null, tint = EtaColors.Blue) },
        title = { Text(skill.name) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).animateContentSize()) {
                Text(skill.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text("指令正文：", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(skill.instruction, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Text("来源：${skill.source}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

private suspend fun fetchSkillFromUrl(url: String): String? = withContext(Dispatchers.IO) {
    try {
        val client = OkHttpClient()
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            resp.body?.string()
        }
    } catch (_: Exception) {
        null
    }
}

private fun readSkillFromZip(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith("SKILL.md", ignoreCase = true)) {
                        val reader = BufferedReader(InputStreamReader(zis, Charsets.UTF_8))
                        return reader.readText()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}
