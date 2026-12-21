package com.uncap.navigator.ui.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uncap.navigator.BuildConfig
import com.uncap.navigator.domain.TaskConfig
import com.uncap.navigator.ui.UncapViewModel
import com.uncap.navigator.ui.components.AiAnalysisOrb
import com.uncap.navigator.ui.components.GlassCard
import com.uncap.navigator.ui.components.StatusBadge
import com.uncap.navigator.ui.components.UncapLogoMark
import com.uncap.navigator.ui.theme.UncapTheme

@Composable
fun HomeDashboardScreen(
    vm: UncapViewModel,
    onNavigate: (String) -> Unit
) {
    val uc = UncapTheme.colors
    val tasks by vm.taskHistory.collectAsState()
    val geminiOk by vm.geminiConnected.collectAsState()
    val statusText by vm.backendStatusText.collectAsState()
    val wf by vm.workflow.collectAsState()
    val localUrl by vm.localServerUrl.collectAsState()

    val completed = tasks.count { it.status == "COMPLETED" }
    val failed = tasks.count { it.status == "FAILED" }
    val avgSec = if (completed > 0) tasks.filter { it.status == "COMPLETED" }.map { it.durationSeconds }.average().toInt() else 0
    val totalTokens = tasks.sumOf { it.tokensUsed }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UncapLogoMark(size = 42.dp)
                    Column {
                        Text("UNCAP", color = uc.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                        Text("Intelligent Web Navigation", color = uc.secondary, fontSize = 11.sp)
                    }
                }
                StatusBadge(text = if (geminiOk) "GEMINI LIVE" else "LOCAL MODE", color = if (geminiOk) uc.success else uc.secondary)
            }
        }

        // Hero Liquid Glass AI Status Card
        item {
            GlassCard(accentBorder = true) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AiAnalysisOrb(active = geminiOk, size = 48.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(statusText, color = uc.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Active Task: ${wf.status.name} • Step ${wf.stepIndex}", color = uc.textSecondary, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onNavigate("tasks") },
                        colors = ButtonDefaults.buttonColors(containerColor = uc.primary, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Task", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val url = localUrl ?: vm.startLocalTestSite()
                            if (url.startsWith("http")) {
                                vm.startTask(TaskConfig(taskName = "Local 3-Step QA", targetUrl = url, destinationUrl = "destination.html", finalWaitSeconds = 5))
                                onNavigate("browser")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run Test Site", fontSize = 12.sp)
                    }
                }
            }
        }

        // Real Recorded KPI Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text("Completed", color = uc.textSecondary, fontSize = 11.sp)
                    Text("$completed", color = uc.success, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text("Failed", color = uc.textSecondary, fontSize = 11.sp)
                    Text("$failed", color = uc.error, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text("Avg Time", color = uc.textSecondary, fontSize = 11.sp)
                    Text(if (avgSec > 0) "${avgSec}s" else "—", color = uc.secondary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text("AI Tokens Used", color = uc.textSecondary, fontSize = 11.sp)
                    Text("$totalTokens", color = uc.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        item { Text("Recent Workflows", color = uc.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        if (tasks.isEmpty()) {
            item {
                GlassCard {
                    Text("No completed workflows yet. Tap 'Run Test Site' to test the built-in 10s → 5s → destination QA workflow live.", color = uc.textSecondary, fontSize = 12.sp)
                }
            }
        } else {
            items(tasks.take(5), key = { it.id }) { t ->
                GlassCard(padding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.taskName, color = uc.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${t.stepsCompleted} steps • ${t.durationSeconds}s • ${t.targetUrl}", color = uc.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        StatusBadge(t.status, if (t.status == "COMPLETED") uc.success else uc.warning)
                    }
                }
            }
        }
    }
}

@Composable
fun NewTaskScreen(vm: UncapViewModel, onStartBrowser: () -> Unit) {
    val uc = UncapTheme.colors
    val templates by vm.templates.collectAsState()
    val localUrl by vm.localServerUrl.collectAsState()

    var name by remember { mutableStateOf("Authorized QA Workflow") }
    var target by remember(localUrl) { mutableStateOf(localUrl ?: "http://127.0.0.1:8080/step-one.html") }
    var dest by remember { mutableStateOf("destination.html") }
    var finalWait by remember { mutableStateOf(5) }
    var maxSteps by remember { mutableStateOf("10") }
    var timeout by remember { mutableStateOf("30") }
    var retries by remember { mutableStateOf("2") }
    var manualConfirm by remember { mutableStateOf(false) }
    var useAi by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("New Task", color = uc.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Configure owned or authorized multi-step workflows.", color = uc.textSecondary, fontSize = 12.sp)
        }

        item {
            GlassCard(accentBorder = true) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Task Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Authorized Target URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Expected Destination Hint") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Final Destination Wait", color = uc.textSecondary, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = finalWait == 3, onClick = { finalWait = 3 }, label = { Text("3 seconds") })
                    FilterChip(selected = finalWait == 5, onClick = { finalWait = 5 }, label = { Text("5 seconds") })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = maxSteps, onValueChange = { maxSteps = it.filter(Char::isDigit) }, label = { Text("Max Steps") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = timeout, onValueChange = { timeout = it.filter(Char::isDigit) }, label = { Text("Timeout (s)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = retries, onValueChange = { retries = it.filter(Char::isDigit) }, label = { Text("Retries") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Use Gemini AI Analysis", color = uc.textPrimary, fontSize = 13.sp)
                    Switch(checked = useAi, onCheckedChange = { useAi = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Manual Confirmation Before Click", color = uc.textPrimary, fontSize = 13.sp)
                    Switch(checked = manualConfirm, onCheckedChange = { manualConfirm = it })
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cfg = TaskConfig(
                                taskName = name.ifBlank { "QA Workflow" },
                                targetUrl = target,
                                destinationUrl = dest,
                                finalWaitSeconds = finalWait,
                                maxSteps = (maxSteps.toIntOrNull() ?: 10).coerceIn(1, 30),
                                pageTimeoutSeconds = (timeout.toIntOrNull() ?: 30).coerceIn(10, 120),
                                maxRetries = (retries.toIntOrNull() ?: 2).coerceIn(0, 5),
                                manualConfirm = manualConfirm,
                                useAiAnalysis = useAi
                            )
                            vm.startTask(cfg)
                            onStartBrowser()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = uc.primary, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start Task", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = {
                        vm.saveTemplate(TaskConfig(name, target, dest, finalWait, maxSteps.toIntOrNull() ?: 10, timeout.toIntOrNull() ?: 30, retries.toIntOrNull() ?: 2))
                    }) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (templates.isNotEmpty()) {
            item { Text("Saved Templates", color = uc.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            items(templates, key = { it.id }) { tpl ->
                GlassCard(padding = 12.dp, onClick = {
                    name = tpl.name; target = tpl.targetUrl; dest = tpl.destinationUrl; finalWait = tpl.finalWaitSeconds
                }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.name, color = uc.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(tpl.targetUrl, color = uc.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.deleteTemplate(tpl) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = uc.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(vm: UncapViewModel) {
    val uc = UncapTheme.colors
    val tasks by vm.taskHistory.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Execution History", color = uc.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { vm.clearHistory() }) { Text("Clear", color = uc.error, fontSize = 11.sp) }
            }
        }
        if (tasks.isEmpty()) {
            item { GlassCard { Text("No task runs recorded yet.", color = uc.textSecondary, fontSize = 12.sp) } }
        } else {
            items(tasks, key = { it.id }) { t ->
                GlassCard(padding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t.taskName, color = uc.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        StatusBadge(t.status, if (t.status == "COMPLETED") uc.success else uc.warning)
                    }
                    Text("${t.stepsCompleted} steps • ${t.durationSeconds}s • AI calls: ${t.aiCalls} • Tokens: ${t.tokensUsed}", color = uc.secondary, fontSize = 10.sp)
                    Text(t.summary, color = uc.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: UncapViewModel) {
    val uc = UncapTheme.colors
    val ctx = LocalContext.current
    val s by vm.settings.collectAsState()
    val statusText by vm.backendStatusText.collectAsState()
    val models by vm.availableModels.collectAsState()

    var backendUrl by remember(s.backendUrl) { mutableStateOf(s.backendUrl) }
    var tokenInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Settings & AI Control", color = uc.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("UNCAP v${BuildConfig.VERSION_NAME} • ${BuildConfig.APPLICATION_ID}", color = uc.textSecondary, fontSize = 11.sp)
        }

        item {
            GlassCard(accentBorder = true) {
                Text("Gemini Backend Service", color = uc.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(statusText, color = uc.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = backendUrl, onValueChange = { backendUrl = it }, label = { Text("Backend URL (never embed API key in APK)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = tokenInput, onValueChange = { tokenInput = it }, label = { Text("Backend Auth Token (optional)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        vm.updateSettings { copy(backendUrl = backendUrl.trim()) }
                        if (tokenInput.isNotBlank()) vm.saveBackendToken(tokenInput)
                        vm.testBackendConnection()
                    }, colors = ButtonDefaults.buttonColors(containerColor = uc.primary, contentColor = Color.White)) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Test AI", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Model Selection", color = uc.textSecondary, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.take(3).forEach { m ->
                        FilterChip(selected = s.geminiModel == m, onClick = { vm.updateSettings { copy(geminiModel = m) } }, label = { Text(m.removePrefix("gemini-"), fontSize = 10.sp) })
                    }
                }
            }
        }

        item {
            GlassCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Midnight Dark Mode", color = uc.textPrimary, fontSize = 13.sp)
                    Switch(checked = s.darkTheme, onCheckedChange = { vm.updateSettings { copy(darkTheme = it) } })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduced Motion", color = uc.textPrimary, fontSize = 13.sp)
                    Switch(checked = s.reducedMotion, onCheckedChange = { vm.updateSettings { copy(reducedMotion = it) } })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Haptic Feedback", color = uc.textPrimary, fontSize = 13.sp)
                    Switch(checked = s.hapticsEnabled, onCheckedChange = { vm.updateSettings { copy(hapticsEnabled = it) } })
                }
            }
        }

        item {
            GlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.clearBrowsingData() }, modifier = Modifier.weight(1f)) { Text("Clear Data", fontSize = 11.sp) }
                    OutlinedButton(onClick = {
                        val path = vm.exportDiagnosticReport()
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("UNCAP Report", path))
                        vm.showToast("Report saved: $path")
                    }, modifier = Modifier.weight(1f)) { Text("Export Report", fontSize = 11.sp) }
                }
            }
        }
    }
}
