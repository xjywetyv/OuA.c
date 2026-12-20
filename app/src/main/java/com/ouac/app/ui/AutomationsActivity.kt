package com.ouac.app.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.ouac.app.OuAApplication
import com.ouac.app.agent.automation.AutomationStore
import com.ouac.app.ui.theme.AppFonts
import com.ouac.app.ui.theme.EtaColors
import com.ouac.app.ui.theme.OuACTheme
import kotlinx.coroutines.launch

/**
 * v3.0 自动化页面：把多个工具步骤串成一条流程，可在对话里用触发词运行，也可在此手动运行。
 */
class AutomationsActivity : ComponentActivity() {

    private lateinit var vm: MainViewModel
    private val app get() = application as OuAApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        setContent {
            val tm by vm.themeMode.collectAsState()
            val asd by vm.accentSeed.collectAsState()
            val ps by vm.paletteStyle.collectAsState()
            val pb by vm.pureBlack.collectAsState()
            OuACTheme(tm, asd, ps, pb) {
                AutomationsScreen(app, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun AutomationsScreen(app: OuAApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = app.automationStore
    var version by remember { mutableIntStateOf(0) }
    val items = remember(version) { store.list() }
    var editing by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<AutomationStore.Automation?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Text("自动化", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { editingItem = null; editing = true }) {
                Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary)
            }
        }

        Text(
            "把多个工具串成一条流程，执行时每步仍按风险确认。可在对话里说「运行 XX」触发。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有自动化", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { editingItem = null; editing = true }) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp)); Text("新建流程")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items) { a ->
                    AutomationCard(
                        automation = a,
                        onToggle = { store.setEnabled(a.id, !a.enabled); version++ },
                        onDelete = { store.remove(a.id); version++ },
                        onEdit = { editingItem = a; editing = true },
                        onRun = {
                            scope.launch {
                                val results = app.automationEngine.run(a)
                                Toast.makeText(context, app.automationEngine.report(results), Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }
        }
    }

    if (editing) {
        AutomationEditor(
            existing = editingItem,
            onDismiss = { editing = false },
            onSave = { name, triggers, desc, steps ->
                if (name.isBlank() || steps.isEmpty()) {
                    Toast.makeText(context, "请填写名称并至少添加一个步骤", Toast.LENGTH_SHORT).show()
                } else {
                    val a = AutomationStore.Automation(
                        id = editingItem?.id ?: "", name = name.trim(),
                        triggers = triggers.trim(), description = desc.trim(), steps = steps
                    )
                    if (editingItem == null) store.add(a) else store.update(a)
                    editing = false
                    version++
                    Toast.makeText(context, "已保存自动化：$name", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun AutomationCard(
    automation: AutomationStore.Automation,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onRun: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(EtaColors.Teal.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.PlayArrow, null, tint = EtaColors.Teal, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(automation.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${automation.steps.size} 步" + if (automation.triggers.isNotBlank()) " · 触发词：${automation.triggers}" else "",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = automation.enabled, onCheckedChange = { onToggle() })
            }
            if (automation.description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(automation.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            // 步骤摘要
            automation.steps.forEachIndexed { i, step ->
                Text(
                    "${i + 1}. ${step.tool} ${step.args}",
                    fontSize = 10.sp, fontFamily = AppFonts.Mono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRun, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp)); Text("运行")
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("编辑") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun AutomationEditor(
    existing: AutomationStore.Automation?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, List<AutomationStore.Step>) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var triggers by remember { mutableStateOf(existing?.triggers ?: "") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    val steps = remember {
        mutableStateListOf<AutomationStore.Step>().apply {
            if (existing != null) addAll(existing.steps) else add(AutomationStore.Step("", "{}"))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新建自动化" else "编辑自动化") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称 *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = triggers, onValueChange = { triggers = it }, label = { Text("触发词（英文逗号分隔）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("说明") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("步骤（工具名 + 参数 JSON）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("例：toast  {\"text\":\"开始\"}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                steps.forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = step.tool, onValueChange = { steps[i] = step.copy(tool = it) },
                            label = { Text("工具") }, singleLine = true, modifier = Modifier.weight(0.9f)
                        )
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            value = step.args, onValueChange = { steps[i] = step.copy(args = it) },
                            label = { Text("参数 JSON") }, singleLine = true, modifier = Modifier.weight(1.1f)
                        )
                        IconButton(onClick = { if (steps.size > 1) steps.removeAt(i) }) {
                            Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                TextButton(onClick = { steps.add(AutomationStore.Step("", "{}")) }) { Text("+ 添加步骤") }
            }
        },
        confirmButton = { Button(onClick = { onSave(name, triggers, desc, steps.toList()) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
