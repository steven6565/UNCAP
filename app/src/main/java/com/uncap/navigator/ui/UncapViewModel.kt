package com.uncap.navigator.ui

import android.app.Application
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uncap.navigator.BuildConfig
import com.uncap.navigator.browser.BrowserEngineInfo
import com.uncap.navigator.browser.BrowserProfileManager
import com.uncap.navigator.browser.BrowserTabSession
import com.uncap.navigator.browser.PersistentTabManager
import com.uncap.navigator.database.TaskRecordEntity
import com.uncap.navigator.database.TaskTemplateEntity
import com.uncap.navigator.database.UncapDatabase
import com.uncap.navigator.database.WorkflowEventEntity
import com.uncap.navigator.domain.PageSnapshot
import com.uncap.navigator.domain.TaskConfig
import com.uncap.navigator.domain.UrlAllowlistValidator
import com.uncap.navigator.firebase.FirebaseConnectionInfo
import com.uncap.navigator.firebase.FirebaseInitializer
import com.uncap.navigator.firebase.GeminiConnectionVerifier
import com.uncap.navigator.firebase.GeminiDiagnosticsState
import com.uncap.navigator.network.PublicIpInfo
import com.uncap.navigator.network.PublicIpMonitor
import com.uncap.navigator.timer.CountdownParser
import com.uncap.navigator.timer.StuckTimerTracker
import com.uncap.navigator.timer.TimerHealth
import com.uncap.navigator.workflow.LocalTestSiteServer
import com.uncap.navigator.workflow.UncapWorkflowState
import com.uncap.navigator.workflow.WorkflowStateResolver
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Context.uncapPrefs by preferencesDataStore(name = "uncap_settings")

data class UncapSettings(
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val geminiModel: String = BuildConfig.DEFAULT_GEMINI_MODEL,
    val defaultPresetId: String = "android_mobile"
)

/** Strictly independent per-tab task state so one tab never interferes with another. */
data class TabTaskState(
    val taskId: String = UUID.randomUUID().toString().take(8),
    val tabId: String,
    val active: Boolean = false,
    val state: UncapWorkflowState = UncapWorkflowState.INITIALIZING,
    val config: TaskConfig = TaskConfig(),
    val stepIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val initialTimerSeconds: Int = 10,
    val reason: String = "Browsing mode (no active QA task)",
    val lastAction: String = "—",
    val elapsedSeconds: Int = 0,
    val startWallMs: Long = 0L,
    val destWaitStartMs: Long = 0L,
    val lastClickedKey: String = "",
    val clickActionNonce: Long = 0L,
    val clickButtonHint: String = ""
)

class UncapViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val db by lazy { UncapDatabase.getInstance(ctx) }
    val tabManager = PersistentTabManager()

    private val safeHandler = CoroutineExceptionHandler { _, t ->
        _toast.value = "Recovered: ${t.message?.take(60) ?: "error"}"
    }

    private val kDark = booleanPreferencesKey("dark_theme")
    private val kReduced = booleanPreferencesKey("reduced_motion")
    private val kHaptics = booleanPreferencesKey("haptics")
    private val kModel = stringPreferencesKey("gemini_model")
    private val kPreset = stringPreferencesKey("default_preset")

    val taskHistory: StateFlow<List<TaskRecordEntity>> =
        db.dao().observeTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val templates: StateFlow<List<TaskTemplateEntity>> =
        db.dao().observeTemplates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val events: StateFlow<List<WorkflowEventEntity>> =
        db.dao().observeEvents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _settings = MutableStateFlow(UncapSettings())
    val settings: StateFlow<UncapSettings> = _settings.asStateFlow()

    private val _firebaseInfo = MutableStateFlow(FirebaseInitializer.initialInfo())
    val firebaseInfo: StateFlow<FirebaseConnectionInfo> = _firebaseInfo.asStateFlow()

    private val _geminiDiag = MutableStateFlow(
        GeminiDiagnosticsState(firebaseInitialized = FirebaseInitializer.isConfigured())
    )
    val geminiDiag: StateFlow<GeminiDiagnosticsState> = _geminiDiag.asStateFlow()

    private val _tabs = MutableStateFlow<List<BrowserTabSession>>(emptyList())
    val tabs: StateFlow<List<BrowserTabSession>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _closedTabsBackup = MutableStateFlow<List<BrowserTabSession>>(emptyList())
    val closedTabsBackup: StateFlow<List<BrowserTabSession>> = _closedTabsBackup.asStateFlow()

    private val _tabTasks = MutableStateFlow<Map<String, TabTaskState>>(emptyMap())
    val tabTasks: StateFlow<Map<String, TabTaskState>> = _tabTasks.asStateFlow()

    private val _publicIp = MutableStateFlow(PublicIpInfo())
    val publicIp: StateFlow<PublicIpInfo> = _publicIp.asStateFlow()

    private val _engineInfo = MutableStateFlow(BrowserEngineInfo())
    val engineInfo: StateFlow<BrowserEngineInfo> = _engineInfo.asStateFlow()

    private val _localServerUrl = MutableStateFlow<String?>(null)
    val localServerUrl: StateFlow<String?> = _localServerUrl.asStateFlow()

    private val _toast = MutableStateFlow("")
    val toast: StateFlow<String> = _toast.asStateFlow()

    private val stuckTrackers = mutableMapOf<String, StuckTimerTracker>()
    private var lastLoggedEventKey: String = ""
    private var nextTabNumber = 1

    init {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runCatching {
                val p = ctx.uncapPrefs.data.first()
                val model = p[kModel] ?: BuildConfig.DEFAULT_GEMINI_MODEL
                _settings.value = UncapSettings(
                    darkTheme = p[kDark] ?: true,
                    reducedMotion = p[kReduced] ?: false,
                    hapticsEnabled = p[kHaptics] ?: true,
                    geminiModel = model,
                    defaultPresetId = p[kPreset] ?: "android_mobile"
                )
                _firebaseInfo.value = FirebaseInitializer.initialInfo(model)
                _geminiDiag.value = _geminiDiag.value.copy(activeModel = model)
            }
            _engineInfo.value = runCatching { BrowserProfileManager.inspectEngine(ctx) }.getOrDefault(BrowserEngineInfo())
            refreshPublicIp()
        }
    }

    override fun onCleared() {
        tabManager.destroyAll()
        LocalTestSiteServer.stop()
        super.onCleared()
    }

    fun clearToast() { _toast.value = "" }
    fun showToast(msg: String) { _toast.value = msg }

    fun updateSettings(transform: UncapSettings.() -> UncapSettings) {
        val next = _settings.value.transform()
        _settings.value = next
        _firebaseInfo.value = _firebaseInfo.value.copy(selectedModel = next.geminiModel)
        _geminiDiag.value = _geminiDiag.value.copy(activeModel = next.geminiModel)
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runCatching {
                ctx.uncapPrefs.edit {
                    it[kDark] = next.darkTheme
                    it[kReduced] = next.reducedMotion
                    it[kHaptics] = next.hapticsEnabled
                    it[kModel] = next.geminiModel
                    it[kPreset] = next.defaultPresetId
                }
            }
        }
    }

    fun testFirebaseAI() {
        val updated = GeminiConnectionVerifier.runHonestCheck(_geminiDiag.value, _settings.value.geminiModel)
        _geminiDiag.value = updated
        _firebaseInfo.value = _firebaseInfo.value.copy(
            firebaseConfigured = updated.firebaseInitialized,
            geminiReady = updated.geminiConnected,
            selectedModel = updated.activeModel,
            statusLabel = if (updated.geminiConnected) "Gemini Connected" else "Offline / Not Verified",
            lastError = updated.authError
        )
        showToast(if (updated.geminiConnected) "Gemini connected" else "Gemini check: ${updated.authError.take(55)}")
    }

    fun refreshPublicIp() {
        viewModelScope.launch(safeHandler) { _publicIp.value = PublicIpMonitor.fetch() }
    }

    // ---- Persistent Tab Management (ZERO reloads on switch!) ----
    fun addTab(
        url: String = "https://example.com",
        presetId: String = _settings.value.defaultPresetId,
        title: String = "Tab #$nextTabNumber"
    ): BrowserTabSession {
        val session = BrowserTabSession(
            tabNumber = nextTabNumber++,
            title = title,
            url = url,
            presetId = presetId,
            status = "LOADING"
        )
        _tabs.value = _tabs.value + session
        _activeTabId.value = session.id
        return session
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            tabManager.showOnly(tabId)
        }
    }

    fun closeTab(tabId: String) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _closedTabsBackup.value = (listOf(target) + _closedTabsBackup.value).take(10)
        tabManager.destroyTab(tabId)
        stuckTrackers.remove(tabId)
        _tabTasks.value = _tabTasks.value - tabId
        val remaining = _tabs.value.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            val next = remaining.lastOrNull()?.id
            _activeTabId.value = next
            tabManager.showOnly(next)
        }
    }

    fun closeAllTabs() {
        if (_tabs.value.isNotEmpty()) _closedTabsBackup.value = _tabs.value
        tabManager.destroyAll()
        stuckTrackers.clear()
        _tabTasks.value = emptyMap()
        _tabs.value = emptyList()
        _activeTabId.value = null
    }

    fun restorePreviousSession() {
        val backup = _closedTabsBackup.value
        if (backup.isEmpty()) { showToast("No previous session"); return }
        _tabs.value = backup
        val firstId = backup.firstOrNull()?.id
        _activeTabId.value = firstId
        _closedTabsBackup.value = emptyList()
        showToast("Restored ${backup.size} tab(s)")
    }

    fun moveTabLeft(tabId: String) {
        val list = _tabs.value.toMutableList()
        val idx = list.indexOfFirst { it.id == tabId }
        if (idx > 0) {
            val item = list.removeAt(idx)
            list.add(idx - 1, item)
            _tabs.value = list
        }
    }

    fun moveTabRight(tabId: String) {
        val list = _tabs.value.toMutableList()
        val idx = list.indexOfFirst { it.id == tabId }
        if (idx in 0 until list.lastIndex) {
            val item = list.removeAt(idx)
            list.add(idx + 1, item)
            _tabs.value = list
        }
    }

    fun updateTabMeta(tabId: String, url: String? = null, title: String? = null, status: String? = null, progress: Int? = null, reason: String? = null) {
        _tabs.value = _tabs.value.map { t ->
            if (t.id == tabId) t.copy(
                url = url ?: t.url,
                title = title?.ifBlank { t.title }?.take(24) ?: t.title,
                status = status ?: t.status,
                progress = progress ?: t.progress,
                statusReason = reason ?: t.statusReason
            ) else t
        }
    }

    fun startLocalTestSite(): String {
        val url = LocalTestSiteServer.start()
        if (url.startsWith("http")) {
            _localServerUrl.value = url
            showToast("Built-in test site ready")
        }
        return url
    }

    // ---- Independent Per-Tab Task Controls ----
    fun startTask(config: TaskConfig, tabCount: Int = 1, presetId: String = _settings.value.defaultPresetId) {
        val count = tabCount.coerceIn(1, 10)
        val now = System.currentTimeMillis()
        val nextTasks = _tabTasks.value.toMutableMap()
        repeat(count) { idx ->
            val tab = addTab(
                url = config.targetUrl,
                presetId = presetId,
                title = "${config.taskName.take(12)} #${idx + 1}"
            )
            stuckTrackers[tab.id] = StuckTimerTracker(maxStuckTicks = 8)
            nextTasks[tab.id] = TabTaskState(
                tabId = tab.id,
                active = true,
                state = UncapWorkflowState.LOADING,
                config = config,
                stepIndex = 1,
                startWallMs = now,
                reason = "Opening target URL"
            )
        }
        _tabTasks.value = nextTasks
        logUnique(config.taskName, "INFO", "Started ${count} independent tab task(s)")
    }

    fun pauseTab(tabId: String) {
        val t = _tabTasks.value[tabId] ?: return
        _tabTasks.value = _tabTasks.value + (tabId to t.copy(active = false, state = UncapWorkflowState.STOPPED, reason = "Paused"))
        updateTabMeta(tabId, status = "PAUSED", reason = "Paused")
    }

    fun resumeTab(tabId: String) {
        val t = _tabTasks.value[tabId] ?: return
        _tabTasks.value = _tabTasks.value + (tabId to t.copy(active = true, state = UncapWorkflowState.LOADING, reason = "Resumed"))
        updateTabMeta(tabId, status = "LOADING", reason = "Resumed")
    }

    fun stopTabTask(tabId: String, reason: String = "Stopped by user") {
        val t = _tabTasks.value[tabId] ?: return
        val elapsed = if (t.startWallMs > 0) ((System.currentTimeMillis() - t.startWallMs) / 1000L).toInt() else 0
        _tabTasks.value = _tabTasks.value + (tabId to t.copy(active = false, state = UncapWorkflowState.STOPPED, elapsedSeconds = elapsed, reason = reason))
        updateTabMeta(tabId, status = "STOPPED", reason = reason)
        persistTask(t.config, "STOPPED", t.stepIndex, elapsed, reason)
    }

    fun pauseAll() { _tabTasks.value.keys.forEach { pauseTab(it) } }
    fun resumeAll() { _tabTasks.value.keys.forEach { resumeTab(it) } }

    fun onTabSnapshot(tabId: String, snapshot: PageSnapshot) {
        val t = _tabTasks.value[tabId] ?: return
        if (!t.active) return // Ordinary browsing tabs stay quiet — NO intrusive MANUAL_REVIEW!

        val elapsed = if (t.startWallMs > 0) ((System.currentTimeMillis() - t.startWallMs) / 1000L).toInt() else 0
        if (elapsed >= t.config.maxDurationSeconds) {
            _tabTasks.value = _tabTasks.value + (tabId to t.copy(active = false, state = UncapWorkflowState.FAILED, elapsedSeconds = elapsed, reason = "Max duration exceeded"))
            persistTask(t.config, "FAILED", t.stepIndex, elapsed, "Max duration exceeded")
            return
        }
        if (t.stepIndex > t.config.maxSteps) {
            _tabTasks.value = _tabTasks.value + (tabId to t.copy(active = false, state = UncapWorkflowState.FAILED, elapsedSeconds = elapsed, reason = "Max steps reached"))
            persistTask(t.config, "FAILED", t.stepIndex, elapsed, "Max steps reached")
            return
        }

        val tracker = stuckTrackers.getOrPut(tabId) { StuckTimerTracker(maxStuckTicks = 8) }
        val allowed = UrlAllowlistValidator.isAllowedUrl(snapshot.url, t.config.targetUrl, t.config.destinationUrl)
        val secs = CountdownParser.extractSeconds(snapshot.timerText.ifBlank { snapshot.visibleText })
        val health = tracker.observe(secs)

        val decision = WorkflowStateResolver.resolve(
            url = snapshot.url,
            destinationHint = t.config.destinationUrl,
            hasCaptcha = snapshot.hasCaptchaMarker,
            hasPasswordField = snapshot.hasPasswordField,
            timerSeconds = secs,
            timerStuck = health == TimerHealth.STUCK,
            enabledButtons = snapshot.enabledButtons,
            allowedDomain = allowed
        )

        updateTabMeta(tabId, url = snapshot.url, title = snapshot.title, status = decision.nextState.label, reason = decision.reason)

        when (decision.nextState) {
            UncapWorkflowState.DESTINATION_REACHED -> {
                val destStart = if (t.destWaitStartMs == 0L) System.currentTimeMillis() else t.destWaitStartMs
                val waited = ((System.currentTimeMillis() - destStart) / 1000L).toInt()
                val rem = (t.config.finalWaitSeconds - waited).coerceAtLeast(0)
                if (rem == 0) {
                    _tabTasks.value = _tabTasks.value + (tabId to t.copy(
                        active = false, state = UncapWorkflowState.COMPLETED, remainingSeconds = 0,
                        elapsedSeconds = elapsed, destWaitStartMs = destStart, lastAction = "COMPLETED",
                        reason = "Destination reached & held ${t.config.finalWaitSeconds}s"
                    ))
                    persistTask(t.config, "COMPLETED", t.stepIndex, elapsed, "Destination reached & verified")
                } else {
                    _tabTasks.value = _tabTasks.value + (tabId to t.copy(
                        state = UncapWorkflowState.DESTINATION_REACHED, remainingSeconds = rem,
                        initialTimerSeconds = t.config.finalWaitSeconds, elapsedSeconds = elapsed,
                        destWaitStartMs = destStart, reason = "Final wait ${rem}s remaining"
                    ))
                }
            }
            UncapWorkflowState.WAITING -> {
                _tabTasks.value = _tabTasks.value + (tabId to t.copy(
                    state = UncapWorkflowState.WAITING, remainingSeconds = decision.remainingSeconds,
                    initialTimerSeconds = maxOf(t.initialTimerSeconds, decision.remainingSeconds),
                    elapsedSeconds = elapsed, lastAction = "WAIT", reason = decision.reason
                ))
            }
            UncapWorkflowState.READY -> {
                val btn = decision.buttonToClick ?: return
                val clickKey = "${snapshot.url}::$btn"
                if (clickKey == t.lastClickedKey) return
                tracker.reset()
                _tabTasks.value = _tabTasks.value + (tabId to t.copy(
                    state = UncapWorkflowState.NAVIGATING, stepIndex = t.stepIndex + 1,
                    remainingSeconds = 0, elapsedSeconds = elapsed, lastAction = btn,
                    lastClickedKey = clickKey, reason = decision.reason,
                    clickActionNonce = System.currentTimeMillis(), clickButtonHint = btn
                ))
                logUnique(t.config.taskName, "OK", "Tab #${tabId.take(4)} navigating via '$btn'")
            }
            UncapWorkflowState.MANUAL_REVIEW -> {
                _tabTasks.value = _tabTasks.value + (tabId to t.copy(
                    active = false, state = UncapWorkflowState.MANUAL_REVIEW,
                    elapsedSeconds = elapsed, lastAction = "MANUAL_REVIEW", reason = decision.reason
                ))
                logUnique(t.config.taskName, "WARN", "Tab #${tabId.take(4)}: ${decision.reason}")
            }
            else -> Unit
        }
    }

    private fun logUnique(taskName: String, level: String, message: String) {
        val key = "$taskName|$level|$message"
        if (key == lastLoggedEventKey) return
        lastLoggedEventKey = key
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertEvent(WorkflowEventEntity(taskName = taskName, level = level, message = message))
        }
    }

    private fun persistTask(cfg: TaskConfig, status: String, steps: Int, elapsed: Int, summary: String) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertTask(
                TaskRecordEntity(
                    taskName = cfg.taskName, targetUrl = cfg.targetUrl, destinationUrl = cfg.destinationUrl,
                    status = status, stepsCompleted = steps, durationSeconds = elapsed, summary = summary
                )
            )
            logUnique(cfg.taskName, if (status == "COMPLETED") "OK" else "WARN", "$status: $summary")
        }
    }

    fun saveTemplate(config: TaskConfig) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertTemplate(
                TaskTemplateEntity(
                    name = config.taskName, targetUrl = config.targetUrl, destinationUrl = config.destinationUrl,
                    finalWaitSeconds = config.finalWaitSeconds, maxSteps = config.maxSteps,
                    pageTimeoutSeconds = config.pageTimeoutSeconds, maxRetries = config.maxRetries
                )
            )
            showToast("Template saved")
        }
    }

    fun deleteTemplate(t: TaskTemplateEntity) { viewModelScope.launch(Dispatchers.IO + safeHandler) { db.dao().deleteTemplate(t) } }
    fun clearHistory() { viewModelScope.launch(Dispatchers.IO + safeHandler) { db.dao().clearTasks(); db.dao().clearEvents(); showToast("History cleared") } }
    fun clearBrowsingData() {
        runCatching {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
            showToast("Browsing data cleared")
        }
    }

    fun exportDiagnosticReport(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val d = _geminiDiag.value
        val text = buildString {
            appendLine("UNCAP v${BuildConfig.VERSION_NAME} Diagnostic Report ($stamp)")
            appendLine("Open Persistent WebViews: ${tabManager.count()}")
            appendLine("Firebase Init: ${d.firebaseInitialized} | Gemini Connected: ${d.geminiConnected}")
            appendLine("Model: ${d.activeModel} | Requests: ${d.totalRequests} | Failed: ${d.failedRequests}")
            appendLine("Public IP: ${_publicIp.value.ip} (${_publicIp.value.countryCode})")
            appendLine("Engine: ${_engineInfo.value.pkg} ${_engineInfo.value.version} | MultiProfile: ${_engineInfo.value.multiProfileSupported}")
        }
        val f = File(File(ctx.filesDir, "reports").apply { mkdirs() }, "uncap_report_v120.txt")
        f.writeText(text)
        return f.absolutePath
    }
}
