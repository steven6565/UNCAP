package com.uncap.navigator.ui.browser

import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.gson.JsonParser
import com.uncap.navigator.browser.DevicePresets
import com.uncap.navigator.domain.PageSnapshot
import com.uncap.navigator.security.InputSanitizer
import com.uncap.navigator.ui.UncapViewModel
import com.uncap.navigator.ui.components.CountdownRing
import com.uncap.navigator.ui.components.GlassCard
import com.uncap.navigator.ui.components.StatusBadge
import com.uncap.navigator.ui.theme.UncapTheme
import com.uncap.navigator.workflow.UncapWorkflowState
import kotlinx.coroutines.delay
import java.net.URI
import java.util.Locale
import java.util.TimeZone

private const val EXTRACT_DOM_JS = """
(function() {
  var btns = Array.prototype.slice.call(document.querySelectorAll('button, a.btn, input[type=submit]'));
  var labels = btns.map(function(b){ return (b.innerText || b.value || '').trim(); }).filter(Boolean).slice(0, 12);
  var enabled = btns.filter(function(b){ return !b.disabled && b.offsetParent !== null; })
                    .map(function(b){ return (b.innerText || b.value || '').trim(); }).filter(Boolean).slice(0, 12);
  var timerEl = document.getElementById('timer') || document.querySelector('[id*=timer],[class*=timer],[id*=countdown],[class*=countdown]');
  var hasPwd = !!document.querySelector('input[type=password]');
  return JSON.stringify({
    url: location.href,
    title: document.title || '',
    text: (document.body ? document.body.innerText : '').slice(0, 1400),
    labels: labels,
    enabled: enabled,
    timerText: timerEl ? (timerEl.innerText || '').trim() : '',
    hasPwd: hasPwd
  });
})();
"""

/**
 * UNCAP v1.2.0 — Truly Persistent Multi-Tab Browser Workspace.
 * Hosts a SINGLE FrameLayout where each tab's WebView lives inside ViewModel.tabManager.
 * Switching tabs or opening Home/Settings NEVER destroys WebViews or triggers reloads!
 */
@Composable
fun LiveBrowserScreen(vm: UncapViewModel) {
    val uc = UncapTheme.colors
    val tabs by vm.tabs.collectAsState()
    val activeId by vm.activeTabId.collectAsState()
    val closedBackup by vm.closedTabsBackup.collectAsState()
    val tabTasks by vm.tabTasks.collectAsState()
    val ipInfo by vm.publicIp.collectAsState()
    val engine by vm.engineInfo.collectAsState()
    val gem by vm.geminiDiag.collectAsState()

    var fullScreen by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }

    val activeTab = tabs.firstOrNull { it.id == activeId } ?: tabs.firstOrNull()
    val activeTask = activeTab?.let { tabTasks[it.id] }

    // Poll ONLY tabs with active tasks (never calls loadUrl/reload!)
    LaunchedEffect(tabTasks) {
        while (tabTasks.values.any { it.active }) {
            delay(1000L)
            tabTasks.values.filter { it.active }.forEach { task ->
                val wv = vm.tabManager.get(task.tabId) ?: return@forEach
                wv.evaluateJavascript(EXTRACT_DOM_JS) { raw ->
                    runCatching {
                        val unquoted = JsonParser.parseString(raw).asString
                        val o = JsonParser.parseString(unquoted).asJsonObject
                        val txt = o.get("text")?.asString.orEmpty()
                        if (txt.isBlank()) return@runCatching
                        val labels = o.getAsJsonArray("labels")?.map { it.asString } ?: emptyList()
                        val enabled = o.getAsJsonArray("enabled")?.map { it.asString } ?: emptyList()
                        vm.onTabSnapshot(
                            task.tabId,
                            PageSnapshot(
                                url = o.get("url")?.asString.orEmpty(),
                                title = o.get("title")?.asString.orEmpty(),
                                visibleText = txt,
                                buttonLabels = labels,
                                enabledButtons = enabled,
                                timerText = o.get("timerText")?.asString.orEmpty(),
                                hasCaptchaMarker = InputSanitizer.detectCaptcha(txt),
                                hasPasswordField = o.get("hasPwd")?.asBoolean ?: false
                            )
                        )
                    }
                }
            }
        }
    }

    // Execute approved button click strictly on the specific tab whose nonce updated
    val clickSummary = activeTask?.clickActionNonce ?: 0L
    LaunchedEffect(clickSummary) {
        if (activeTask != null && activeTask.clickActionNonce > 0L && activeTask.clickButtonHint.isNotBlank()) {
            val safe = activeTask.clickButtonHint.replace("'", "").replace("\"", "").take(40)
            vm.tabManager.get(activeTask.tabId)?.evaluateJavascript(
                "(function(){var h='$safe'.toLowerCase();var bs=Array.prototype.slice.call(document.querySelectorAll('button,a.btn,input[type=submit]'));var t=bs.find(function(b){return !b.disabled&&b.offsetParent!==null&&(b.innerText||b.value||'').toLowerCase().indexOf(h)>=0;});if(t){t.click();return 'OK';}return 'MISS';})();",
                null
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(uc.bg)) {
        // 1. Scrollable Top Tab Bar
        if (!fullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(uc.bgSecondary)
                    .border(0.6.dp, uc.glassBorder)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(uc.primary.copy(alpha = 0.22f))
                        .border(1.dp, uc.glassBorderAccent, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${tabs.size}", color = uc.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isActive = tab.id == activeTab?.id
                        val tState = tabTasks[tab.id]?.state?.label ?: tab.status
                        val dotCol = when (tState) {
                            "COMPLETED" -> uc.success
                            "WAITING", "DESTINATION_REACHED" -> uc.secondary
                            "MANUAL_REVIEW" -> uc.warning
                            "FAILED", "STOPPED" -> uc.error
                            else -> uc.primary
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) uc.glassElevated else uc.glass)
                                .border(if (isActive) 1.1.dp else 0.7.dp, if (isActive) uc.glassBorderAccent else uc.glassBorder, RoundedCornerShape(10.dp))
                                .clickable { vm.selectTab(tab.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotCol))
                            Text("#${tab.tabNumber}", color = uc.secondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text(tab.title, color = if (isActive) uc.textPrimary else uc.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = uc.textSecondary, modifier = Modifier.size(13.dp).clickable { vm.closeTab(tab.id) })
                        }
                    }
                }

                IconButton(onClick = { vm.addTab() }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "New tab", tint = uc.secondary, modifier = Modifier.size(19.dp))
                }
                if (tabs.isNotEmpty()) {
                    IconButton(onClick = { vm.closeAllTabs() }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Close all", tint = uc.error, modifier = Modifier.size(16.dp))
                    }
                } else if (closedBackup.isNotEmpty()) {
                    IconButton(onClick = { vm.restorePreviousSession() }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Outlined.Restore, contentDescription = "Restore", tint = uc.success, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        if (activeTab == null) {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                GlassCard(accentBorder = true) {
                    Text("Persistent Browser Workspace (v1.2)", color = uc.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Tabs stay alive across tab switches and screen changes — zero unintended reloads, preserved scroll position, history, and running timers.", color = uc.textSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.addTab() }, colors = ButtonDefaults.buttonColors(containerColor = uc.primary)) {
                            Text("Open Tab", fontWeight = FontWeight.Bold)
                        }
                        if (closedBackup.isNotEmpty()) {
                            OutlinedButton(onClick = { vm.restorePreviousSession() }) { Text("Restore") }
                        }
                    }
                }
            }
            return
        }

        val preset = DevicePresets.byId(activeTab.presetId)
        val domain = remember(activeTab.url) { runCatching { URI(activeTab.url).host ?: activeTab.url }.getOrDefault(activeTab.url) }

        // 2. Session Information Bar
        if (!fullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(uc.glass)
                    .border(0.5.dp, uc.glassBorder)
                    .clickable { showDiag = !showDiag }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Tab #${activeTab.tabNumber} • ${ipInfo.flagEmoji()} ${ipInfo.ip} • ${preset.label} • ${if (ipInfo.latencyMs > 0) "${ipInfo.latencyMs}ms" else "—"} • Persistent",
                    color = uc.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = uc.textSecondary, modifier = Modifier.size(16.dp).clickable { vm.moveTabLeft(activeTab.id) })
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = uc.textSecondary, modifier = Modifier.size(16.dp).clickable { vm.moveTabRight(activeTab.id) })
                Icon(if (showDiag) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = uc.secondary, modifier = Modifier.size(16.dp))
            }
            AnimatedVisibility(visible = showDiag) {
                Column(
                    modifier = Modifier.fillMaxWidth().background(uc.bgSecondary).padding(horizontal = 12.dp, vertical = 6.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Live Pool Size: ${vm.tabManager.count()} persistent WebView(s) | Profile: ${activeTab.profileKey}", color = uc.secondary, fontSize = 10.sp)
                    Text("Engine: ${engine.pkg} (${engine.version}) | OS: Android ${Build.VERSION.RELEASE}", color = uc.textSecondary, fontSize = 10.sp)
                    Text("Isolation: ${if (engine.multiProfileSupported) "ProfileStore Isolated" else "Shared Fallback"} | TZ: ${TimeZone.getDefault().id} | Lang: ${Locale.getDefault().toLanguageTag()}", color = uc.textSecondary, fontSize = 10.sp)
                }
            }
        }

        // 3. Compact Address Bar controlling ONLY the active persistent WebView
        Row(
            modifier = Modifier.fillMaxWidth().background(uc.glassElevated).padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.tabManager.get(activeTab.id)?.goBack() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = uc.textPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { vm.tabManager.get(activeTab.id)?.goForward() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Forward", tint = uc.textPrimary, modifier = Modifier.size(16.dp))
            }
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(uc.bg).padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = if (activeTab.url.startsWith("https")) uc.success else uc.warning, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(domain, color = uc.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { vm.tabManager.get(activeTab.id)?.reload() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = uc.secondary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { fullScreen = !fullScreen }, modifier = Modifier.size(28.dp)) {
                Icon(if (fullScreen) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull, contentDescription = "Fullscreen", tint = uc.primary, modifier = Modifier.size(16.dp))
            }
        }

        if (activeTab.progress in 1..99) {
            LinearProgressIndicator(progress = { activeTab.progress / 100f }, color = uc.secondary, trackColor = uc.bg, modifier = Modifier.fillMaxWidth().height(2.dp))
        }

        // 4. Persistent FrameLayout Hosting Pool — ZERO WebView destruction on switch!
        AndroidView(
            factory = { ctx -> FrameLayout(ctx) },
            update = { container ->
                tabs.forEach { tab ->
                    val wv = vm.tabManager.getOrCreate(
                        context = container.context,
                        tab = tab,
                        onProgress = { id, p -> vm.updateTabMeta(id, progress = p) },
                        onTitle = { id, t -> vm.updateTabMeta(id, title = t) },
                        onUrl = { id, u -> vm.updateTabMeta(id, url = u) },
                        onSslError = { id, err -> vm.stopTabTask(id, err) }
                    )
                    if (wv.parent !== container) {
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        container.addView(
                            wv,
                            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        )
                    }
                }
                vm.tabManager.showOnly(activeTab.id)
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // 5. Collapsible Bottom Task Panel (shown ONLY when active tab has a task)
        if (!fullScreen && activeTask != null) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                cornerRadius = 18.dp,
                accentBorder = true,
                padding = 9.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CountdownRing(remainingSeconds = activeTask.remainingSeconds, totalSeconds = activeTask.initialTimerSeconds, size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(
                                text = activeTask.state.label,
                                color = when (activeTask.state) {
                                    UncapWorkflowState.COMPLETED -> uc.success
                                    UncapWorkflowState.WAITING, UncapWorkflowState.DESTINATION_REACHED -> uc.secondary
                                    UncapWorkflowState.MANUAL_REVIEW -> uc.warning
                                    else -> uc.primary
                                }
                            )
                            Text(if (gem.geminiConnected) "AI ON" else "LOCAL", color = uc.textSecondary, fontSize = 9.sp)
                        }
                        Text(activeTask.reason, color = uc.textPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { if (activeTask.active) vm.pauseTab(activeTab.id) else vm.resumeTab(activeTab.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(if (activeTask.active) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = "Pause/Resume", tint = uc.secondary)
                    }
                    IconButton(onClick = { vm.stopTabTask(activeTab.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = uc.error)
                    }
                }
            }
        }
    }
}
