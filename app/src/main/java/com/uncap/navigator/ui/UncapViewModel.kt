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
import com.uncap.navigator.database.TaskRecordEntity
import com.uncap.navigator.database.TaskTemplateEntity
import com.uncap.navigator.database.UncapDatabase
import com.uncap.navigator.database.WorkflowEventEntity
import com.uncap.navigator.domain.PageSnapshot
import com.uncap.navigator.domain.TaskConfig
import com.uncap.navigator.domain.UrlAllowlistValidator
import com.uncap.navigator.firebase.FirebaseAIService
import com.uncap.navigator.firebase.FirebaseConnectionInfo
import com.uncap.navigator.firebase.FirebaseInitializer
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

private val Context.uncapPrefs by preferencesDataStore(name = "uncap_settings")

data class UncapSettings(
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val geminiModel: String = BuildConfig.DEFAULT_GEMINI_MODEL,
    val defaultPresetId: String = "android_mobile"
)

data class LiveWorkflowState(
    val state: UncapWorkflowState = UncapWorkflowState.INITIALIZING,
    val config: TaskConfig = TaskConfig(),
    val currentUrl: String = "",
    val stepIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val initialTimerSeconds: Int = 10,
    val reason: String = "Ready",
    val lastAction: String = "—",
    val elapsedSeconds: Int = 0,
    val clickActionNonce: Long = 0L,
    val clickButtonHint: String = ""
)

class UncapViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val db by lazy { UncapDatabase.getInstance(ctx) }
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

    // Firebase AI Logic / Spark Free-Tier connection info (NO FastAPI 10.0.2.2 dependency!)
    private val _firebaseInfo = MutableStateFlow(FirebaseInitializer.initialInfo())
    val firebaseInfo: StateFlow<FirebaseConnectionInfo> = _firebaseInfo.asStateFlow()

    // Chrome-style Multi-Tab Manager (independent sessions, ONE full-size webpage visible)
    private val _tabs = MutableStateFlow<List<BrowserTabSession>>(emptyList())
    val tabs: StateFlow<List<BrowserTabSession>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _closedTabsBackup = MutableStateFlow<List<BrowserTabSession>>(emptyList())
    val closedTabsBackup: StateFlow<List<BrowserTabSession>> = _closedTabsBackup.asStateFlow()

    // Real Verified Public IP & Browser Engine info
    private val _publicIp = MutableStateFlow(PublicIpInfo())
    val publicIp: StateFlow<PublicIpInfo> = _publicIp.asStateFlow()

    private val _engineInfo = MutableStateFlow(BrowserEngineInfo())
    val engineInfo: StateFlow<BrowserEngineInfo> = _engineInfo.asStateFlow()

    // Single consistent 11-state workflow state
    private val _workflow = MutableStateFlow(LiveWorkflowState())
    val workflow: StateFlow<LiveWorkflowState> = _workflow.asStateFlow()

    private val _localServerUrl = MutableStateFlow<String?>(null)
    val localServerUrl: StateFlow<String?> = _localServerUrl.asStateFlow()

    private val _toast = MutableStateFlow("")
    val toast: StateFlow<String> = _toast.asStateFlow()

    private val stuckTracker = StuckTimerTracker(maxStuckTicks = 8)
    private var workflowStartTs: Long = 0L
    private var lastClickedKey: String = ""
    private var lastLoggedEventKey: String = ""
    private var destinationWaitStartedTs: Long = 0L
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
            }
            _engineInfo.value = runCatching { BrowserProfileManager.inspectEngine(ctx) }.getOrDefault(BrowserEngineInfo())
            refreshPublicIp()
        }
    }

    override fun onCleared() {
        LocalTestSiteServer.stop()
        super.onCleared()
    }

    fun clearToast() { _toast.value = "" }
    fun showToast(msg: String) { _toast.value = msg }

    fun updateSettings(transform: UncapSettings.() -> UncapSettings) {
        val next = _settings.value.transform()
        _settings.value = next
        _firebaseInfo.value = _firebaseInfo.value.copy(selectedModel = next.geminiModel)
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
        _firebaseInfo.value = FirebaseAIService.testConnection(_settings.value.geminiModel)
        showToast(_firebaseInfo.value.statusLabel)
    }

    fun refreshPublicIp() {
        viewModelScope.launch(safeHandler) {
            _publicIp.value = PublicIpMonitor.fetch()
        }
    }

    // ---- Chrome-Style Multi-Tab Controls ----
    fun addTab(url: String = "https://example.com", presetId: String = _settings.value.defaultPresetId, title: String = "Tab #$nextTabNumber"): BrowserTabSession {
        val session = BrowserTabSession(
            tabNumber = nextTabNumber++,
            title = title,
            url = url,
            presetId = presetId,
            status = UncapWorkflowState.LOADING.label
        )
        _tabs.value = _tabs.value + session
        _activeTabId.value = session.id
        return session
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _closedTabsBackup.value = (listOf(target) + _closedTabsBackup.value).take(10)
        val remaining = _tabs.value.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            _activeTabId.value = remaining.lastOrNull()?.id
        }
    }

    fun closeAllTabs() {
        if (_tabs.value.isNotEmpty()) _closedTabsBackup.value = _tabs.value
        _tabs.value = emptyList()
        _activeTabId.value = null
        stopTask("All tabs closed")
    }

    fun restorePreviousSession() {
        val backup = _closedTabsBackup.value
        if (backup.isEmpty()) {
            showToast("No previous session to restore")
            return
        }
        _tabs.value = backup
        _activeTabId.value = backup.firstOrNull()?.id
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

    // ---- Single Consistent 11-State Workflow Orchestration ----
    fun startTask(config: TaskConfig, tabCount: Int = 1, presetId: String = _settings.value.defaultPresetId) {
        stuckTracker.reset()
        lastClickedKey = ""
        lastLoggedEventKey = ""
        destinationWaitStartedTs = 0L
        workflowStartTs = System.currentTimeMillis()

        val count = tabCount.coerceIn(1, 10)
        repeat(count) { idx ->
            addTab(url = config.targetUrl, presetId = presetId, title = "${config.taskName.take(12)} #${idx + 1}")
        }

        _workflow.value = LiveWorkflowState(
            state = UncapWorkflowState.LOADING,
            config = config,
            currentUrl = config.targetUrl,
            stepIndex = 1,
            reason = "Opening target URL in ${count} tab(s)"
        )
        logUnique(config.taskName, "INFO", "Started ${config.taskName} (${count} tab(s))")
    }

    fun pauseAll() {
        val cur = _workflow.value
        if (cur.state !in listOf(UncapWorkflowState.COMPLETED, UncapWorkflowState.STOPPED, UncapWorkflowState.FAILED)) {
            _workflow.value = cur.copy(state = UncapWorkflowState.STOPPED, reason = "Paused by user")
            _tabs.value = _tabs.value.map { it.copy(paused = true, status = "STOPPED") }
        }
    }

    fun resumeAll() {
        val cur = _workflow.value
        _tabs.value = _tabs.value.map { it.copy(paused = false, status = "LOADING") }
        _workflow.value = cur.copy(state = UncapWorkflowState.LOADING, reason = "Resumed workflow")
    }

    fun stopTask(reason: String = "Stopped by user") {
        val cur = _workflow.value
        if (cur.state == UncapWorkflowState.INITIALIZING || cur.state == UncapWorkflowState.STOPPED) return
        val elapsed = if (workflowStartTs > 0) ((System.currentTimeMillis() - workflowStartTs) / 1000L).toInt() else 0
        _workflow.value = cur.copy(state = UncapWorkflowState.STOPPED, elapsedSeconds = elapsed, reason = reason)
        persistTask("STOPPED", reason, elapsed)
    }

    fun onPageSnapshot(snapshot: PageSnapshot) {
        val cur = _workflow.value
        if (cur.state in listOf(UncapWorkflowState.INITIALIZING, UncapWorkflowState.COMPLETED, UncapWorkflowState.STOPPED, UncapWorkflowState.FAILED)) {
            return
        }
        val elapsed = ((System.currentTimeMillis() - workflowStartTs) / 1000L).toInt()
        if (elapsed >= cur.config.maxDurationSeconds) {
            _workflow.value = cur.copy(state = UncapWorkflowState.FAILED, elapsedSeconds = elapsed, reason = "Max duration exceeded")
            persistTask("FAILED", "Max duration exceeded", elapsed)
            return
        }
        if (cur.stepIndex > cur.config.maxSteps) {
            _workflow.value = cur.copy(state = UncapWorkflowState.FAILED, elapsedSeconds = elapsed, reason = "Max steps reached")
            persistTask("FAILED", "Max steps reached", elapsed)
            return
        }

        val allowed = UrlAllowlistValidator.isAllowedUrl(snapshot.url, cur.config.targetUrl, cur.config.destinationUrl)
        val secs = CountdownParser.extractSeconds(snapshot.timerText.ifBlank { snapshot.visibleText })
        val health = stuckTracker.observe(secs)

        val decision = WorkflowStateResolver.resolve(
            url = snapshot.url,
            destinationHint = cur.config.destinationUrl,
            hasCaptcha = snapshot.hasCaptchaMarker,
            hasPasswordField = snapshot.hasPasswordField,
            timerSeconds = secs,
            timerStuck = health == TimerHealth.STUCK,
            enabledButtons = snapshot.enabledButtons,
            allowedDomain = allowed
        )

        val activeId = _activeTabId.value
        if (activeId != null) {
            updateTabMeta(activeId, url = snapshot.url, title = snapshot.title, status = decision.nextState.label, reason = decision.reason)
        }

        when (decision.nextState) {
            UncapWorkflowState.DESTINATION_REACHED -> {
                if (destinationWaitStartedTs == 0L) {
                    destinationWaitStartedTs = System.currentTimeMillis()
                    logUnique(cur.config.taskName, "OK", "Destination reached — waiting ${cur.config.finalWaitSeconds}s")
                }
                val waited = ((System.currentTimeMillis() - destinationWaitStartedTs) / 1000L).toInt()
                val rem = (cur.config.finalWaitSeconds - waited).coerceAtLeast(0)
                if (rem == 0) {
                    _workflow.value = cur.copy(
                        state = UncapWorkflowState.COMPLETED,
                        currentUrl = snapshot.url,
                        remainingSeconds = 0,
                        lastAction = "COMPLETED",
                        elapsedSeconds = elapsed,
                        reason = "Workflow completed & destination verified"
                    )
                    persistTask("COMPLETED", "Destination reached & held ${cur.config.finalWaitSeconds}s", elapsed)
                } else {
                    _workflow.value = cur.copy(
                        state = UncapWorkflowState.DESTINATION_REACHED,
                        currentUrl = snapshot.url,
                        remainingSeconds = rem,
                        initialTimerSeconds = cur.config.finalWaitSeconds,
                        elapsedSeconds = elapsed,
                        reason = "Final wait ${rem}s remaining"
                    )
                }
            }
            UncapWorkflowState.WAITING -> {
                _workflow.value = cur.copy(
                    state = UncapWorkflowState.WAITING,
                    currentUrl = snapshot.url,
                    remainingSeconds = decision.remainingSeconds,
                    initialTimerSeconds = maxOf(cur.initialTimerSeconds, decision.remainingSeconds),
                    elapsedSeconds = elapsed,
                    reason = decision.reason,
                    lastAction = "WAIT"
                )
            }
            UncapWorkflowState.READY -> {
                val btn = decision.buttonToClick ?: return
                val clickKey = "${snapshot.url}::$btn"
                if (clickKey == lastClickedKey) return
                lastClickedKey = clickKey
                stuckTracker.reset()
                _workflow.value = cur.copy(
                    state = UncapWorkflowState.NAVIGATING,
                    stepIndex = cur.stepIndex + 1,
                    remainingSeconds = 0,
                    elapsedSeconds = elapsed,
                    lastAction = btn,
                    reason = decision.reason,
                    clickActionNonce = System.currentTimeMillis(),
                    clickButtonHint = btn
                )
                logUnique(cur.config.taskName, "OK", "Navigating via '$btn'")
            }
            UncapWorkflowState.MANUAL_REVIEW -> {
                _workflow.value = cur.copy(
                    state = UncapWorkflowState.MANUAL_REVIEW,
                    currentUrl = snapshot.url,
                    elapsedSeconds = elapsed,
                    reason = decision.reason,
                    lastAction = "MANUAL_REVIEW"
                )
                logUnique(cur.config.taskName, "WARN", decision.reason)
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

    private fun persistTask(status: String, summary: String, elapsed: Int) {
        val cur = _workflow.value
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertTask(
                TaskRecordEntity(
                    taskName = cur.config.taskName,
                    targetUrl = cur.config.targetUrl,
                    destinationUrl = cur.config.destinationUrl,
                    status = status,
                    stepsCompleted = cur.stepIndex,
                    durationSeconds = elapsed,
                    summary = summary
                )
            )
            logUnique(cur.config.taskName, if (status == "COMPLETED") "OK" else "WARN", "$status: $summary")
        }
    }

    fun saveTemplate(config: TaskConfig) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertTemplate(
                TaskTemplateEntity(
                    name = config.taskName,
                    targetUrl = config.targetUrl,
                    destinationUrl = config.destinationUrl,
                    finalWaitSeconds = config.finalWaitSeconds,
                    maxSteps = config.maxSteps,
                    pageTimeoutSeconds = config.pageTimeoutSeconds,
                    maxRetries = config.maxRetries
                )
            )
            showToast("Template saved")
        }
    }

    fun deleteTemplate(t: TaskTemplateEntity) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) { db.dao().deleteTemplate(t) }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().clearTasks(); db.dao().clearEvents()
            showToast("History cleared")
        }
    }

    fun clearBrowsingData() {
        runCatching {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
            showToast("Browsing data cleared")
        }
    }

    fun exportDiagnosticReport(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = buildString {
            appendLine("UNCAP v${BuildConfig.VERSION_NAME} Diagnostic Report ($stamp)")
            appendLine("Firebase Configured: ${_firebaseInfo.value.firebaseConfigured}")
            appendLine("Model: ${_firebaseInfo.value.selectedModel}")
            appendLine("Public IP: ${_publicIp.value.ip} (${_publicIp.value.countryCode})")
            appendLine("Engine: ${_engineInfo.value.pkg} ${_engineInfo.value.version} | MultiProfile: ${_engineInfo.value.multiProfileSupported}")
            appendLine("Completed: ${taskHistory.value.count { it.status == "COMPLETED" }} | Failed: ${taskHistory.value.count { it.status == "FAILED" }}")
        }
        val f = File(File(ctx.filesDir, "reports").apply { mkdirs() }, "uncap_report_v110.txt")
        f.writeText(text)
        return f.absolutePath
    }
}
