package com.uncap.navigator.ui.browser

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.gson.JsonParser
import com.uncap.navigator.domain.PageSnapshot
import com.uncap.navigator.domain.WorkflowStatus
import com.uncap.navigator.security.InputSanitizer
import com.uncap.navigator.ui.UncapViewModel
import com.uncap.navigator.ui.components.AiAnalysisOrb
import com.uncap.navigator.ui.components.CountdownRing
import com.uncap.navigator.ui.components.GlassCard
import com.uncap.navigator.ui.components.StatusBadge
import com.uncap.navigator.ui.theme.UncapTheme
import kotlinx.coroutines.delay
import java.net.URI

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
    val wf by vm.workflow.collectAsState()
    val events by vm.events.collectAsState()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var fullScreen by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(wf.currentUrl.ifBlank { wf.config.targetUrl }) }

    val domain = remember(currentUrl) {
        runCatching { URI(currentUrl).host ?: currentUrl }.getOrDefault(currentUrl)
    }

    // Periodically inspect rendered DOM locally while workflow is active (never calls Gemini every second!)
    LaunchedEffect(wf.status, webViewRef) {
        while (wf.status in listOf(WorkflowStatus.RUNNING, WorkflowStatus.WAITING_TIMER)) {
            delay(1000L)
            webViewRef?.evaluateJavascript(EXTRACT_DOM_JS) { raw ->
                runCatching {
                    val unquoted = JsonParser.parseString(raw).asString
                    val o = JsonParser.parseString(unquoted).asJsonObject
                    val txt = o.get("text")?.asString.orEmpty()
                    if (txt.isBlank()) return@runCatching
                    val labels = o.getAsJsonArray("labels")?.map { it.asString } ?: emptyList()
                    val enabled = o.getAsJsonArray("enabled")?.map { it.asString } ?: emptyList()
                    val snap = PageSnapshot(
                        url = o.get("url")?.asString.orEmpty(),
                        title = o.get("title")?.asString.orEmpty(),
                        visibleText = txt,
                        buttonLabels = labels,
                        enabledButtons = enabled,
                        timerText = o.get("timerText")?.asString.orEmpty(),
                        hasCaptchaMarker = InputSanitizer.detectCaptcha(txt),
                        hasPasswordField = o.get("hasPwd")?.asBoolean ?: false
                    )
                    vm.onPageSnapshot(snap)
                }
            }
        }
    }

    // Execute ONLY the app-validated single button click when nonce changes
    LaunchedEffect(wf.clickActionNonce) {
        if (wf.clickActionNonce > 0L && wf.clickButtonHint.isNotBlank()) {
            val safeHint = wf.clickButtonHint.replace("'", "").replace("\"", "").take(40)
            val js = """
                (function() {
                  var hint = '$safeHint'.toLowerCase();
                  var btns = Array.prototype.slice.call(document.querySelectorAll('button, a.btn, input[type=submit]'));
                  var target = btns.find(function(b) {
                    return !b.disabled && b.offsetParent !== null && (b.innerText || b.value || '').toLowerCase().indexOf(hint) >= 0;
                  });
                  if (target) { target.click(); return 'CLICKED'; }
                  return 'NOT_FOUND';
                })();
            """.trimIndent()
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    // Load new target URL when workflow restarts
    LaunchedEffect(wf.config.targetUrl, wf.status) {
        if (wf.status == WorkflowStatus.RUNNING && wf.stepIndex == 1 && wf.config.targetUrl.isNotBlank()) {
            if (currentUrl != wf.config.targetUrl) {
                currentUrl = wf.config.targetUrl
                webViewRef?.loadUrl(wf.config.targetUrl)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(uc.bg)) {
        // Top Liquid Glass Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(uc.glass)
                .border(0.6.dp, uc.glassBorder)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = uc.textPrimary, modifier = Modifier.size(18.dp))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(uc.bg)
                    .border(0.8.dp, uc.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = if (currentUrl.startsWith("https")) uc.success else uc.warning,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(domain, color = uc.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = uc.secondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { fullScreen = !fullScreen }, modifier = Modifier.size(32.dp)) {
                Icon(if (fullScreen) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull, contentDescription = "Fullscreen", tint = uc.primary, modifier = Modifier.size(18.dp))
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, color = uc.secondary, trackColor = uc.bg, modifier = Modifier.fillMaxWidth().height(2.5.dp))
        }

        // Center Real WebView Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.parseColor("#050810"))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.allowFileAccess = false
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                            }
                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                handler?.cancel()
                                vm.stopTask("SSL certificate rejected (fail-closed)")
                            }
                        }
                        if (currentUrl.isNotBlank()) loadUrl(currentUrl)
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle AI Scanning Orb Overlay while analyzing
            if (wf.status == WorkflowStatus.ANALYZING_AI) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    GlassCard(cornerRadius = 18.dp, accentBorder = true, padding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiAnalysisOrb(active = true, size = 30.dp)
                            Text("AI Analyzing…", color = uc.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Bottom Collapsible Liquid Glass Control Panel
        if (!fullScreen) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                cornerRadius = 22.dp,
                accentBorder = true,
                padding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CountdownRing(remainingSeconds = wf.remainingSeconds, totalSeconds = wf.initialTimerSeconds, size = 56.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge(
                                text = wf.status.name,
                                color = when (wf.status) {
                                    WorkflowStatus.COMPLETED -> uc.success
                                    WorkflowStatus.FAILED, WorkflowStatus.MANUAL_REVIEW -> uc.warning
                                    WorkflowStatus.STOPPED -> uc.error
                                    else -> uc.secondary
                                }
                            )
                            Text("Step ${wf.stepIndex}", color = uc.textSecondary, fontSize = 10.sp)
                        }
                        Text(wf.aiStatusText, color = uc.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Action: ${wf.lastAction} • ${wf.aiSourceLabel} • ${wf.elapsedSeconds}s", color = uc.textSecondary, fontSize = 10.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = { if (wf.status == WorkflowStatus.PAUSED || wf.status == WorkflowStatus.MANUAL_REVIEW) vm.resumeTask() else vm.pauseTask() },
                            colors = ButtonDefaults.buttonColors(containerColor = uc.primary),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(if (wf.status == WorkflowStatus.PAUSED || wf.status == WorkflowStatus.MANUAL_REVIEW) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Button(
                            onClick = { vm.stopTask() },
                            colors = ButtonDefaults.buttonColors(containerColor = uc.error),
                            modifier = Modifier.height(30.dp)
                        ) { Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showLogs = !showLogs },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(wf.message.ifBlank { "Event Logs (${events.size})" }, color = uc.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(if (showLogs) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = uc.secondary, modifier = Modifier.size(16.dp))
                }
                AnimatedVisibility(visible = showLogs) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        events.take(8).forEach { e ->
                            Text("[${e.level}] ${e.message}", color = uc.textSecondary, fontSize = 9.sp, maxLines = 2)
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { webViewRef?.apply { stopLoading(); destroy() }; webViewRef = null }
    }
}
