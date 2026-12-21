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
import com.uncap.navigator.database.TaskRecordEntity
import com.uncap.navigator.database.TaskTemplateEntity
import com.uncap.navigator.database.UncapDatabase
import com.uncap.navigator.database.WorkflowEventEntity
import com.uncap.navigator.domain.AiAction
import com.uncap.navigator.domain.AiActionValidator
import com.uncap.navigator.domain.AiAnalysisResult
import com.uncap.navigator.domain.PageSnapshot
import com.uncap.navigator.domain.TaskConfig
import com.uncap.navigator.domain.UrlAllowlistValidator
import com.uncap.navigator.domain.WorkflowStatus
import com.uncap.navigator.network.AnalyzeRequest
import com.uncap.navigator.network.BackendClientFactory
import com.uncap.navigator.security.InputSanitizer
import com.uncap.navigator.security.KeystoreVault
import com.uncap.navigator.timer.CountdownParser
import com.uncap.navigator.timer.StuckTimerTracker
import com.uncap.navigator.timer.TimerHealth
import com.uncap.navigator.workflow.LocalTestSiteServer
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
    val backendUrl: String = BuildConfig.DEFAULT_BACKEND_URL,
    val geminiModel: String = BuildConfig.DEFAULT_GEMINI_MODEL,
    val backendTokenEnc: String = ""
)

data class LiveWorkflowState(
    val status: WorkflowStatus = WorkflowStatus.IDLE,
    val config: TaskConfig = TaskConfig(),
    val currentUrl: String = "",
    val currentDomain: String = "",
    val stepIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val initialTimerSeconds: Int = 10,
    val pageState: String = "IDLE",
    val lastAction: String = "—",
    val aiStatusText: String = "Idle",
    val aiSourceLabel: String = "Local Monitor",
    val aiCalls: Int = 0,
    val tokensUsed: Int = 0,
    val elapsedSeconds: Int = 0,
    val message: String = "",
    val clickActionNonce: Long = 0L,
    val clickButtonHint: String = ""
)

class UncapViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val db by lazy { UncapDatabase.getInstance(ctx) }
    private val safeHandler = CoroutineExceptionHandler { _, t ->
        _toast.value = "Error recovered: ${t.message?.take(70) ?: "unknown"}"
    }

    private val kDark = booleanPreferencesKey("dark_theme")
    private val kReduced = booleanPreferencesKey("reduced_motion")
    private val kHaptics = booleanPreferencesKey("haptics")
    private val kBackend = stringPreferencesKey("backend_url")
    private val kModel = stringPreferencesKey("gemini_model")
    private val kToken = stringPreferencesKey("backend_token_enc")

    val taskHistory: StateFlow<List<TaskRecordEntity>> =
        db.dao().observeTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val templates: StateFlow<List<TaskTemplateEntity>> =
        db.dao().observeTemplates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<WorkflowEventEntity>> =
        db.dao().observeEvents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _settings = MutableStateFlow(UncapSettings())
    val settings: StateFlow<UncapSettings> = _settings.asStateFlow()

    private val _geminiConnected = MutableStateFlow(false)
    val geminiConnected: StateFlow<Boolean> = _geminiConnected.asStateFlow()

    private val _backendStatusText = MutableStateFlow("Backend Offline (Local Mode Ready)")
    val backendStatusText: StateFlow<String> = _backendStatusText.asStateFlow()

    private val _availableModels = MutableStateFlow(listOf("gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-flash"))
    val availableModels: StateFlow<List<String>> = _availableModels.asStateFlow()

    private val _workflow = MutableStateFlow(LiveWorkflowState())
    val workflow: StateFlow<LiveWorkflowState> = _workflow.asStateFlow()

    private val _localServerUrl = MutableStateFlow<String?>(null)
    val localServerUrl: StateFlow<String?> = _localServerUrl.asStateFlow()

    private val _toast = MutableStateFlow("")
    val toast: StateFlow<String> = _toast.asStateFlow()

    private val stuckTracker = StuckTimerTracker(maxStuckTicks = 8)
    private var workflowStartTs: Long = 0L
    private var lastClickedKey: String = ""
    private var destinationWaitStartedTs: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runCatching {
                val p = ctx.uncapPrefs.data.first()
                _settings.value = UncapSettings(
                    darkTheme = p[kDark] ?: true,
                    reducedMotion = p[kReduced] ?: false,
                    hapticsEnabled = p[kHaptics] ?: true,
                    backendUrl = p[kBackend] ?: BuildConfig.DEFAULT_BACKEND_URL,
                    geminiModel = p[kModel] ?: BuildConfig.DEFAULT_GEMINI_MODEL,
                    backendTokenEnc = p[kToken] ?: ""
                )
            }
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
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runCatching {
                ctx.uncapPrefs.edit {
                    it[kDark] = next.darkTheme
                    it[kReduced] = next.reducedMotion
                    it[kHaptics] = next.hapticsEnabled
                    it[kBackend] = next.backendUrl
                    it[kModel] = next.geminiModel
                    it[kToken] = next.backendTokenEnc
                }
            }
        }
    }

    fun saveBackendToken(rawToken: String) {
        val enc = KeystoreVault.encrypt(rawToken.trim())
        updateSettings { copy(backendTokenEnc = enc) }
        showToast("Backend token encrypted in Keystore")
    }

    fun testBackendConnection() {
        viewModelScope.launch(safeHandler) {
            val s = _settings.value
            _backendStatusText.value = "Testing backend…"
            runCatching {
                val api = BackendClientFactory.create(s.backendUrl)
                val token = KeystoreVault.decrypt(s.backendTokenEnc)
                val res = api.testConnection(token)
                _geminiConnected.value = res.geminiConfigured
                _backendStatusText.value = if (res.geminiConfigured) {
                    "Gemini Connected (${res.mode})"
                } else {
                    "Backend Online — Demo Fixture Mode (no GEMINI_API_KEY)"
                }
                runCatching {
                    val m = api.models()
                    if (m.models.isNotEmpty()) _availableModels.value = m.models
                }
            }.onFailure {
                _geminiConnected.value = false
                _backendStatusText.value = "Offline / Unreachable (${it.message?.take(48)})"
            }
        }
    }

    fun startLocalTestSite(): String {
        val url = LocalTestSiteServer.start()
        if (url.startsWith("http")) {
            _localServerUrl.value = url
            showToast("Local test site running")
        } else {
            showToast(url)
        }
        return url
    }

    fun stopLocalTestSite() {
        LocalTestSiteServer.stop()
        _localServerUrl.value = null
        showToast("Local test site stopped")
    }

    fun startTask(config: TaskConfig) {
        stuckTracker.reset()
        lastClickedKey = ""
        destinationWaitStartedTs = 0L
        workflowStartTs = System.currentTimeMillis()
        _workflow.value = LiveWorkflowState(
            status = WorkflowStatus.RUNNING,
            config = config,
            currentUrl = config.targetUrl,
            stepIndex = 1,
            pageState = "LOADING",
            aiStatusText = "Opening page…",
            message = "Started '${config.taskName}'"
        )
        logEvent(config.taskName, "INFO", "Started workflow: ${config.targetUrl}")
    }

    fun pauseTask() {
        val cur = _workflow.value
        if (cur.status in listOf(WorkflowStatus.RUNNING, WorkflowStatus.WAITING_TIMER, WorkflowStatus.ANALYZING_AI)) {
            _workflow.value = cur.copy(status = WorkflowStatus.PAUSED, message = "Paused by user")
            logEvent(cur.config.taskName, "WARN", "Task paused")
        }
    }

    fun resumeTask() {
        val cur = _workflow.value
        if (cur.status == WorkflowStatus.PAUSED || cur.status == WorkflowStatus.MANUAL_REVIEW) {
            _workflow.value = cur.copy(status = WorkflowStatus.RUNNING, message = "Resumed")
            logEvent(cur.config.taskName, "INFO", "Task resumed")
        }
    }

    fun stopTask(reason: String = "Stopped by user") {
        val cur = _workflow.value
        if (cur.status == WorkflowStatus.IDLE) return
        val elapsed = if (workflowStartTs > 0) ((System.currentTimeMillis() - workflowStartTs) / 1000L).toInt() else 0
        _workflow.value = cur.copy(status = WorkflowStatus.STOPPED, elapsedSeconds = elapsed, message = reason)
        persistResult("STOPPED", reason, elapsed)
    }

    fun resetTask() {
        stuckTracker.reset()
        lastClickedKey = ""
        _workflow.value = LiveWorkflowState()
    }

    fun onPageSnapshot(snapshot: PageSnapshot) {
        val cur = _workflow.value
        if (cur.status in listOf(WorkflowStatus.IDLE, WorkflowStatus.PAUSED, WorkflowStatus.COMPLETED, WorkflowStatus.STOPPED, WorkflowStatus.FAILED, WorkflowStatus.MANUAL_REVIEW)) {
            return
        }
        val elapsed = ((System.currentTimeMillis() - workflowStartTs) / 1000L).toInt()
        if (elapsed >= cur.config.maxDurationSeconds) {
            failTask("Max task duration (${cur.config.maxDurationSeconds}s) exceeded")
            return
        }
        if (cur.stepIndex > cur.config.maxSteps) {
            failTask("Max workflow steps (${cur.config.maxSteps}) reached")
            return
        }

        // Strict allowlist check
        if (!UrlAllowlistValidator.isAllowedUrl(snapshot.url, cur.config.targetUrl, cur.config.destinationUrl)) {
            _workflow.value = cur.copy(
                status = WorkflowStatus.MANUAL_REVIEW,
                currentUrl = snapshot.url,
                pageState = "REDIRECT_BLOCKED",
                message = "Unexpected domain blocked. Manual review required."
            )
            logEvent(cur.config.taskName, "WARN", "Blocked unexpected redirect: ${snapshot.url}")
            return
        }

        if (snapshot.hasCaptchaMarker || snapshot.hasPasswordField) {
            _workflow.value = cur.copy(
                status = WorkflowStatus.MANUAL_REVIEW,
                currentUrl = snapshot.url,
                pageState = "RESTRICTED",
                message = "CAPTCHA or login detected — manual intervention required."
            )
            logEvent(cur.config.taskName, "WARN", "Paused for CAPTCHA/login")
            return
        }

        // Final destination detection + 3s or 5s wait
        if (UrlAllowlistValidator.isDestinationReached(snapshot.url, cur.config.destinationUrl)) {
            if (destinationWaitStartedTs == 0L) {
                destinationWaitStartedTs = System.currentTimeMillis()
                logEvent(cur.config.taskName, "OK", "Destination reached — holding ${cur.config.finalWaitSeconds}s")
            }
            val waited = ((System.currentTimeMillis() - destinationWaitStartedTs) / 1000L).toInt()
            val rem = (cur.config.finalWaitSeconds - waited).coerceAtLeast(0)
            if (rem == 0) {
                _workflow.value = cur.copy(
                    status = WorkflowStatus.COMPLETED,
                    currentUrl = snapshot.url,
                    pageState = "DESTINATION",
                    remainingSeconds = 0,
                    lastAction = "COMPLETE",
                    elapsedSeconds = elapsed,
                    aiStatusText = "Completed",
                    message = "Workflow completed cleanly."
                )
                persistResult("COMPLETED", "Destination reached & verified", elapsed)
            } else {
                _workflow.value = cur.copy(
                    status = WorkflowStatus.WAITING_TIMER,
                    currentUrl = snapshot.url,
                    pageState = "FINAL_WAIT",
                    remainingSeconds = rem,
                    initialTimerSeconds = cur.config.finalWaitSeconds,
                    elapsedSeconds = elapsed,
                    aiStatusText = "Final wait ${rem}s"
                )
            }
            return
        }

        // Local countdown monitoring (NEVER calls Gemini every second!)
        val detectedSecs = CountdownParser.extractSeconds(snapshot.timerText.ifBlank { snapshot.visibleText })
        val timerHealth = stuckTracker.observe(detectedSecs)
        if (timerHealth == TimerHealth.STUCK) {
            _workflow.value = cur.copy(
                status = WorkflowStatus.MANUAL_REVIEW,
                currentUrl = snapshot.url,
                pageState = "STUCK_TIMER",
                message = "Timer appears stuck at ${detectedSecs}s — manual review requested."
            )
            logEvent(cur.config.taskName, "WARN", "Stuck timer detected at ${detectedSecs}s")
            return
        }
        if (detectedSecs != null && detectedSecs > 0) {
            val initSec = maxOf(cur.initialTimerSeconds, detectedSecs)
            _workflow.value = cur.copy(
                status = WorkflowStatus.WAITING_TIMER,
                currentUrl = snapshot.url,
                pageState = "WAITING",
                remainingSeconds = detectedSecs,
                initialTimerSeconds = initSec,
                lastAction = "WAIT",
                elapsedSeconds = elapsed,
                aiStatusText = "Monitoring local countdown (${detectedSecs}s)"
            )
            return
        }

        // Timer finished (or none present) -> check enabled Continue/Next button with optional Gemini AI check
        val candidateBtn = snapshot.enabledButtons.firstOrNull {
            val l = it.lowercase()
            l.contains("continue") || l.contains("next") || l.contains("proceed")
        }
        if (candidateBtn == null) {
            _workflow.value = cur.copy(
                status = WorkflowStatus.MANUAL_REVIEW,
                currentUrl = snapshot.url,
                pageState = "MISSING_BUTTON",
                remainingSeconds = 0,
                elapsedSeconds = elapsed,
                message = "No enabled Continue/Next button found."
            )
            logEvent(cur.config.taskName, "WARN", "Missing enabled navigation button")
            return
        }

        val clickKey = "${snapshot.url}::$candidateBtn"
        if (clickKey == lastClickedKey) return // Prevent duplicate clicks!

        if (cur.config.useAiAnalysis && _geminiConnected.value) {
            analyzeWithBackendThenAct(snapshot, candidateBtn, clickKey, elapsed)
        } else {
            val localAnalysis = AiAnalysisResult(
                pageState = "READY",
                timerDetected = false,
                remainingSeconds = 0,
                continueAvailable = true,
                destinationReached = false,
                confidence = 0.92,
                recommendedAction = if (candidateBtn.contains("next", true)) AiAction.NEXT else AiAction.CONTINUE,
                source = "local-validator"
            )
            executeValidatedAction(localAnalysis, snapshot, candidateBtn, clickKey, elapsed)
        }
    }

    private fun analyzeWithBackendThenAct(snapshot: PageSnapshot, candidateBtn: String, clickKey: String, elapsed: Int) {
        val cur = _workflow.value
        _workflow.value = cur.copy(status = WorkflowStatus.ANALYZING_AI, aiStatusText = "Analyzing page with Gemini…")
        viewModelScope.launch(safeHandler) {
            val s = _settings.value
            val sanitized = InputSanitizer.sanitizeText(snapshot.visibleText)
            val result = runCatching {
                val api = BackendClientFactory.create(s.backendUrl)
                val token = KeystoreVault.decrypt(s.backendTokenEnc)
                val resp = api.analyze(
                    AnalyzeRequest(
                        url = snapshot.url,
                        title = snapshot.title,
                        visibleText = sanitized,
                        buttonLabels = snapshot.buttonLabels,
                        enabledButtons = snapshot.enabledButtons,
                        timerText = snapshot.timerText,
                        destinationHint = cur.config.destinationUrl,
                        model = s.geminiModel
                    ),
                    token
                )
                AiAnalysisResult(
                    pageState = resp.pageState,
                    timerDetected = resp.timerDetected,
                    remainingSeconds = resp.remainingSeconds,
                    continueAvailable = resp.continueAvailable,
                    destinationReached = resp.destinationReached,
                    confidence = resp.confidence,
                    recommendedAction = AiAction.fromWire(resp.recommendedAction),
                    source = resp.source,
                    tokensUsed = resp.tokensUsed
                )
            }.getOrElse {
                AiAnalysisResult(
                    pageState = "READY",
                    timerDetected = false,
                    remainingSeconds = 0,
                    continueAvailable = true,
                    destinationReached = false,
                    confidence = 0.85,
                    recommendedAction = if (candidateBtn.contains("next", true)) AiAction.NEXT else AiAction.CONTINUE,
                    source = "offline-fallback",
                    note = it.message.orEmpty()
                )
            }
            _workflow.value = _workflow.value.copy(
                aiCalls = _workflow.value.aiCalls + 1,
                tokensUsed = _workflow.value.tokensUsed + result.tokensUsed,
                aiSourceLabel = result.source
            )
            logEvent(cur.config.taskName, "AI", "${result.source}: ${result.pageState} -> ${result.recommendedAction.wire} (${(result.confidence * 100).toInt()}%)")
            executeValidatedAction(result, snapshot, candidateBtn, clickKey, elapsed)
        }
    }

    private fun executeValidatedAction(
        analysis: AiAnalysisResult,
        snapshot: PageSnapshot,
        candidateBtn: String,
        clickKey: String,
        elapsed: Int
    ) {
        val approved = AiActionValidator.validate(analysis, snapshot)
        val cur = _workflow.value
        when (approved) {
            AiAction.CONTINUE, AiAction.NEXT -> {
                if (cur.config.manualConfirm) {
                    _workflow.value = cur.copy(
                        status = WorkflowStatus.MANUAL_REVIEW,
                        lastAction = approved.wire,
                        message = "Tap Resume to confirm '$candidateBtn'"
                    )
                    return
                }
                lastClickedKey = clickKey
                stuckTracker.reset()
                _workflow.value = cur.copy(
                    status = WorkflowStatus.RUNNING,
                    stepIndex = cur.stepIndex + 1,
                    remainingSeconds = 0,
                    pageState = "NAVIGATING",
                    lastAction = approved.wire,
                    elapsedSeconds = elapsed,
                    aiStatusText = "Executing approved '$candidateBtn'",
                    clickActionNonce = System.currentTimeMillis(),
                    clickButtonHint = candidateBtn
                )
                logEvent(cur.config.taskName, "OK", "Approved ${approved.wire} on '$candidateBtn'")
            }
            AiAction.WAIT -> _workflow.value = cur.copy(status = WorkflowStatus.WAITING_TIMER, remainingSeconds = analysis.remainingSeconds)
            else -> {
                _workflow.value = cur.copy(status = WorkflowStatus.MANUAL_REVIEW, lastAction = approved.wire, message = "Action requires manual review ($approved)")
                logEvent(cur.config.taskName, "WARN", "Validator requested $approved")
            }
        }
    }

    private fun failTask(reason: String) {
        val cur = _workflow.value
        val elapsed = ((System.currentTimeMillis() - workflowStartTs) / 1000L).toInt()
        _workflow.value = cur.copy(status = WorkflowStatus.FAILED, elapsedSeconds = elapsed, message = reason)
        persistResult("FAILED", reason, elapsed)
    }

    private fun persistResult(status: String, summary: String, elapsed: Int) {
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
                    aiCalls = cur.aiCalls,
                    tokensUsed = cur.tokensUsed,
                    summary = summary
                )
            )
            logEvent(cur.config.taskName, if (status == "COMPLETED") "OK" else "WARN", "$status: $summary")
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
            db.dao().clearTasks()
            db.dao().clearEvents()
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
            appendLine("Backend: ${_settings.value.backendUrl} | Gemini Connected: ${_geminiConnected.value}")
            appendLine("Model: ${_settings.value.geminiModel}")
            appendLine("Completed Tasks: ${taskHistory.value.count { it.status == "COMPLETED" }}")
            appendLine("Failed Tasks: ${taskHistory.value.count { it.status == "FAILED" }}")
            appendLine("\nRecent Events:")
            events.value.take(25).forEach { appendLine("  [${it.level}] ${it.taskName}: ${it.message}") }
        }
        val f = File(File(ctx.filesDir, "reports").apply { mkdirs() }, "uncap_report.txt")
        f.writeText(text)
        return f.absolutePath
    }

    private fun logEvent(taskName: String, level: String, message: String) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            db.dao().insertEvent(WorkflowEventEntity(taskName = taskName, level = level, message = message))
        }
    }
}
