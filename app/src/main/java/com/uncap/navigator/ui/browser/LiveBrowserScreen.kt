package com.uncap.navigator.ui.browser

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.http.SslError
import android.os.Build
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.gson.JsonParser
import com.uncap.navigator.browser.BrowserProfileManager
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveBrowserScreen(vm: UncapViewModel) {
    val uc = UncapTheme.colors
    val tabs by vm.tabs.collectAsState()
    val activeId by vm.activeTabId.collectAsState()
    val closedBackup by vm.closedTabsBackup.collectAsState()
    val wf by vm.workflow.collectAsState()
    val ipInfo by vm.publicIp.collectAsState()
    val engine by vm.engineInfo.collectAsState()
    val settings by vm.settings.collectAsState()

    var fullScreen by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }

    val activeTab = tabs.firstOrNull { it.id == activeId } ?: tabs.firstOrNull()

    Column(modifier = Modifier.fillMaxSize().background(uc.bg)) {
        // 1. Chrome-Style Horizontally Scrollable Top Tab Bar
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
                // Total tab count badge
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
                        val dotCol = when (tab.status) {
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
                    Text("Chrome-Style Multi-Tab Workspace", color = uc.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Only one full-size webpage renders at a time. Tabs sit in the scrollable top bar with independent profile keys and live public IP diagnostics.", color = uc.textSecondary, fontSize = 12.sp)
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

        // 2. Live IP & Device Information Bar directly below the tab strip
        if (!fullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(uc.glass)
                    .border(0.5.dp, uc.glassBorder)
                    .clickable { showDiag = !showDiag }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tab #${activeTab.tabNumber} • ${ipInfo.flagEmoji()} ${ipInfo.ip} (${ipInfo.countryCode.ifBlank { "Local" }}) • ${preset.label} • ${if (ipInfo.latencyMs > 0) "${ipInfo.latencyMs}ms" else "—"}",
                    color = uc.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Move left", tint = uc.textSecondary, modifier = Modifier.size(16.dp).clickable { vm.moveTabLeft(activeTab.id) })
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Move right", tint = uc.textSecondary, modifier = Modifier.size(16.dp).clickable { vm.moveTabRight(activeTab.id) })
                Icon(if (showDiag) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = "Diagnostics", tint = uc.secondary, modifier = Modifier.size(16.dp))
            }

            AnimatedVisibility(visible = showDiag) {
                Column(
                    modifier = Modifier.fillMaxWidth().background(uc.bgSecondary).padding(horizontal = 12.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Profile Key: ${activeTab.profileKey} • Isolation: ${if (engine.multiProfileSupported) "ProfileStore Isolated" else "Shared Fallback (WebView limitation)"}", color = uc.secondary, fontSize = 10.sp)
                    Text("Actual Engine: ${engine.pkg} (${engine.version}) • OS: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", color = uc.textSecondary, fontSize = 10.sp)
                    Text("IP Note: ${if (tabs.size > 1) "All tabs share device public IP (${ipInfo.ip}) unless routed separately" else ipInfo.ip}", color = uc.warning, fontSize = 10.sp)
                    Text("Selected Preset: ${preset.label} (${preset.widthDp}×${preset.heightDp}, DPR ${preset.dpr}x) • Locale: ${Locale.getDefault().toLanguageTag()} • TZ: ${TimeZone.getDefault().id}", color = uc.textSecondary, fontSize = 10.sp)
                    Text("State Reason: ${wf.reason}", color = uc.textPrimary, fontSize = 10.sp)
                }
            }
        }

        // 3. Full-Size Single Active Webpage (switches cleanly with animation)
        val animMs = if (settings.reducedMotion) 0 else 160
        AnimatedContent(
            targetState = activeTab.id,
            transitionSpec = { fadeIn(tween(animMs)) togetherWith fadeOut(tween(animMs)) },
            label = "tabSwitch",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { tabId ->
            val currentTab = tabs.firstOrNull { it.id == tabId } ?: activeTab
            SingleTabBrowserPane(
                tab = currentTab,
                fullScreen = fullScreen,
                onToggleFullScreen = { fullScreen = !fullScreen },
                vm = vm
            )
        }

        // 4. Bottom Liquid Glass Status & Controls Bar
        if (!fullScreen && wf.state != UncapWorkflowState.INITIALIZING) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                cornerRadius = 20.dp,
                accentBorder = true,
                padding = 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CountdownRing(remainingSeconds = wf.remainingSeconds, totalSeconds = wf.initialTimerSeconds, size = 48.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        StatusBadge(
                            text = wf.state.label,
                            color = when (wf.state) {
                                UncapWorkflowState.COMPLETED -> uc.success
                                UncapWorkflowState.WAITING, UncapWorkflowState.DESTINATION_REACHED -> uc.secondary
                                UncapWorkflowState.MANUAL_REVIEW -> uc.warning
                                UncapWorkflowState.FAILED, UncapWorkflowState.STOPPED -> uc.error
                                else -> uc.primary
                            }
                        )
                        Text(wf.reason, color = uc.textPrimary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { if (wf.state == UncapWorkflowState.STOPPED || wf.state == UncapWorkflowState.MANUAL_REVIEW) vm.resumeAll() else vm.pauseAll() }, modifier = Modifier.size(32.dp)) {
                        Icon(if (wf.state == UncapWorkflowState.STOPPED || wf.state == UncapWorkflowState.MANUAL_REVIEW) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = "Pause/Resume", tint = uc.secondary)
                    }
                    IconButton(onClick = { vm.stopTask() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = uc.error)
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SingleTabBrowserPane(
    tab: com.uncap.navigator.browser.BrowserTabSession,
    fullScreen: Boolean,
    onToggleFullScreen: () -> Unit,
    vm: UncapViewModel
) {
    val uc = UncapTheme.colors
    val wf by vm.workflow.collectAsState()
    var webViewRef by remember(tab.id) { mutableStateOf<WebView?>(null) }
    var progress by remember(tab.id) { mutableStateOf(0) }
    val preset = DevicePresets.byId(tab.presetId)
    val domain = remember(tab.url) { runCatching { URI(tab.url).host ?: tab.url }.getOrDefault(tab.url) }

    LaunchedEffect(wf.state, tab.id) {
        while (wf.state in listOf(UncapWorkflowState.LOADING, UncapWorkflowState.WAITING, UncapWorkflowState.NAVIGATING, UncapWorkflowState.DESTINATION_REACHED)) {
            delay(1000L)
            webViewRef?.evaluateJavascript(EXTRACT_DOM_JS) { raw ->
                runCatching {
                    val unquoted = JsonParser.parseString(raw).asString
                    val o = JsonParser.parseString(unquoted).asJsonObject
                    val txt = o.get("text")?.asString.orEmpty()
                    if (txt.isBlank()) return@runCatching
                    val labels = o.getAsJsonArray("labels")?.map { it.asString } ?: emptyList()
                    val enabled = o.getAsJsonArray("enabled")?.map { it.asString } ?: emptyList()
                    vm.onPageSnapshot(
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

    LaunchedEffect(wf.clickActionNonce) {
        if (wf.clickActionNonce > 0L && wf.clickButtonHint.isNotBlank()) {
            val safe = wf.clickButtonHint.replace("'", "").replace("\"", "").take(40)
            webViewRef?.evaluateJavascript(
                "(function(){var h='$safe'.toLowerCase();var bs=Array.prototype.slice.call(document.querySelectorAll('button,a.btn,input[type=submit]'));var t=bs.find(function(b){return !b.disabled&&b.offsetParent!==null&&(b.innerText||b.value||'').toLowerCase().indexOf(h)>=0;});if(t){t.click();return 'OK';}return 'MISS';})();",
                null
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().background(uc.glassElevated).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = uc.textPrimary, modifier = Modifier.size(16.dp))
            }
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(uc.bg).padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = if (tab.url.startsWith("https")) uc.success else uc.warning, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(domain, color = uc.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = uc.secondary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onToggleFullScreen, modifier = Modifier.size(28.dp)) {
                Icon(if (fullScreen) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull, contentDescription = "Fullscreen", tint = uc.primary, modifier = Modifier.size(16.dp))
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, color = uc.secondary, trackColor = uc.bg, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.parseColor("#030712"))
                    BrowserProfileManager.applyProfile(this, tab.profileKey)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = preset.isDesktop
                    settings.loadWithOverviewMode = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.allowFileAccess = false
                    if (preset.testUa != null) settings.userAgentString = preset.testUa
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (!title.isNullOrBlank()) vm.updateTabMeta(tab.id, title = title)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) vm.updateTabMeta(tab.id, url = url)
                        }
                        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                            handler?.cancel()
                            vm.stopTask("SSL certificate rejected")
                        }
                    }
                    loadUrl(tab.url)
                    webViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }

    DisposableEffect(tab.id) {
        onDispose { webViewRef?.apply { stopLoading(); destroy() }; webViewRef = null }
    }
}
