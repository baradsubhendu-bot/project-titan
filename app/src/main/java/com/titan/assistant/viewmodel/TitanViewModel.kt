package com.titan.assistant.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.titan.core.ai.AiProviderSpec
import com.titan.core.ai.ChatMessage
import com.titan.core.ai.ProviderRegistry
import com.titan.core.ai.TitanAiClient
import com.titan.core.commands.InstantCommandExecutor
import com.titan.core.commands.InstantCommandParser
import com.titan.assistant.device.DeviceProfile
import com.titan.core.common.EndpointCodec
import com.titan.core.common.OperatingMode
import com.titan.core.common.Origin
import com.titan.core.common.TitanCrypto
import com.titan.core.common.TitanResult
import com.titan.core.database.AuditLedgerEntity
import com.titan.core.database.ConversationEntity
import com.titan.core.database.MessageEntity
import com.titan.core.database.PreferencesRepository
import com.titan.core.database.ProviderUsageEntity
import com.titan.core.database.ResearchEntity
import com.titan.core.database.RoutineEntity
import com.titan.core.database.TaskEntity
import com.titan.core.database.TaskHistoryEntity
import com.titan.core.database.TitanDatabase
import com.titan.core.database.TitanPreferences
import com.titan.core.memory.TitanMemoryRepository
import com.titan.core.pilot.AppNotesStore
import com.titan.core.pilot.LocalDecider
import com.titan.core.pilot.PilotAccessibilityService
import com.titan.core.pilot.PilotMode
import com.titan.core.pilot.PilotRunState
import com.titan.core.pilot.PilotRunStatus
import com.titan.core.pilot.QueueTaskStatus
import com.titan.core.pilot.TaskQueueItem
import com.titan.core.pilot.TaughtAct
import com.titan.core.pilot.TaughtRoutineCodec
import com.titan.core.pilot.UiNodeSummary
import com.titan.core.planner.DeterministicPlanner
import com.titan.core.planner.PlanTask
import com.titan.core.planner.ReminderScheduler
import com.titan.core.planner.SchedulePlan
import com.titan.core.planner.WhenParser
import com.titan.core.research.ResearchEngine
import com.titan.core.research.ResearchReport
import com.titan.core.research.WeatherReport
import com.titan.core.security.GuardEngine
import com.titan.core.security.KeystoreVault
import com.titan.core.security.PendingApproval
import com.titan.core.vision.ScreenCaptureService
import com.titan.core.vision.ScreenCaptureState
import com.titan.core.vision.VisionTask
import com.titan.core.voice.GeminiLiveEngine
import com.titan.core.voice.TitanVoiceEngine
import com.titan.core.voice.VoiceState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

@HiltViewModel
class TitanViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val guard: GuardEngine,
    private val vault: KeystoreVault,
    private val db: TitanDatabase,
    private val prefsRepo: PreferencesRepository,
    private val aiClient: TitanAiClient,
    val voiceEngine: TitanVoiceEngine,
    val geminiLive: GeminiLiveEngine,
    val memoryRepo: TitanMemoryRepository,
    private val commandExecutor: InstantCommandExecutor,
    private val reminderScheduler: ReminderScheduler,
    private val researchEngine: ResearchEngine,
) : ViewModel() {

    val preferences: StateFlow<TitanPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TitanPreferences())

    val tasks = db.taskDao().observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories = memoryRepo.activeFacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val routines = db.routineDao().observeRoutines()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pairedDevices = db.companionDao().observeDevices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedResearch = db.researchDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val persistentAudit = db.auditDao().observeRecent(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val taskHistory = db.taskHistoryDao().observeRecent(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providerUsage = db.providerUsageDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceState: StateFlow<VoiceState> = voiceEngine.state
    val voiceRms: StateFlow<Float> = voiceEngine.rmsLevel
    val liveState: StateFlow<VoiceState> = geminiLive.state
    val liveRms: StateFlow<Float> = geminiLive.rms
    val liveTranscript: StateFlow<String> = geminiLive.liveTranscript
    val pilotConnected: StateFlow<Boolean> = PilotAccessibilityService.connected
    val pilotRunState: StateFlow<PilotRunState> = PilotAccessibilityService.runState
    val screenCaptureState: StateFlow<ScreenCaptureState> = ScreenCaptureService.state

    private val _detectedApp = MutableStateFlow("")
    val detectedApp: StateFlow<String> = _detectedApp.asStateFlow()

    private val _detectedElements = MutableStateFlow<List<UiNodeSummary>>(emptyList())
    val detectedElements: StateFlow<List<UiNodeSummary>> = _detectedElements.asStateFlow()

    private val _detectedScreenText = MutableStateFlow("")
    val detectedScreenText: StateFlow<String> = _detectedScreenText.asStateFlow()

    private val _screenAnalysis = MutableStateFlow("")
    val screenAnalysis: StateFlow<String> = _screenAnalysis.asStateFlow()

    private val _screenAnalysisBusy = MutableStateFlow(false)
    val screenAnalysisBusy: StateFlow<Boolean> = _screenAnalysisBusy.asStateFlow()

    private val _lastPilotGoal = MutableStateFlow("")

    val deviceProfile: DeviceProfile = DeviceProfile.detect(appContext)
    private val appNotesStore = AppNotesStore(appContext)

    val conversations: StateFlow<List<ConversationEntity>> = db.conversationDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeConversationId = MutableStateFlow("default")
    val activeConversationId: StateFlow<String> = _activeConversationId.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _appNotes = MutableStateFlow(appNotesStore.getAll())
    val appNotes: StateFlow<Map<String, List<String>>> = _appNotes.asStateFlow()

    private val _taskQueue = MutableStateFlow<List<TaskQueueItem>>(emptyList())
    val taskQueue: StateFlow<List<TaskQueueItem>> = _taskQueue.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<MessageEntity>>(
        listOf(
            MessageEntity(
                id = "welcome",
                conversationId = "default",
                role = "assistant",
                content = "Ready. Tap the orb to talk, type below, or try Demo dry-run, Pilot Guide, Vision AI, or 'kal 5 baje remind me'.",
                createdAtMs = System.currentTimeMillis(),
            ),
        ),
    )
    val chatMessages: StateFlow<List<MessageEntity>> = _chatMessages.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _latestResearch = MutableStateFlow<ResearchReport?>(null)
    val latestResearch: StateFlow<ResearchReport?> = _latestResearch.asStateFlow()

    private val _morningWeather = MutableStateFlow<WeatherReport?>(null)
    val morningWeather: StateFlow<WeatherReport?> = _morningWeather.asStateFlow()

    private val _morningHeadlines = MutableStateFlow<List<String>>(emptyList())
    val morningHeadlines: StateFlow<List<String>> = _morningHeadlines.asStateFlow()

    private val _pilotLogs = MutableStateFlow<List<String>>(emptyList())
    val pilotLogs: StateFlow<List<String>> = _pilotLogs.asStateFlow()

    private val _pilotBusy = MutableStateFlow(false)
    val pilotBusy: StateFlow<Boolean> = _pilotBusy.asStateFlow()

    private val _visionReply = MutableStateFlow("")
    val visionReply: StateFlow<String> = _visionReply.asStateFlow()

    private val _visionBusy = MutableStateFlow(false)
    val visionBusy: StateFlow<Boolean> = _visionBusy.asStateFlow()

    private val _discoveredModels = MutableStateFlow<List<String>>(emptyList())
    val discoveredModels: StateFlow<List<String>> = _discoveredModels.asStateFlow()

    private val _keyTestStatus = MutableStateFlow("")
    val keyTestStatus: StateFlow<String> = _keyTestStatus.asStateFlow()

    private val _savedKeyPreviews = MutableStateFlow<Map<String, String>>(emptyMap())
    val savedKeyPreviews: StateFlow<Map<String, String>> = _savedKeyPreviews.asStateFlow()

    private val _pendingApprovals = MutableStateFlow<List<PendingApproval>>(emptyList())
    val pendingApprovals: StateFlow<List<PendingApproval>> = _pendingApprovals.asStateFlow()

    private val _emergencyStopped = MutableStateFlow(false)
    val emergencyStopped: StateFlow<Boolean> = _emergencyStopped.asStateFlow()

    init {
        voiceEngine.initTts()
        refreshSecurityState()
        refreshSavedKeys()
        refreshMorningBrief("Delhi")
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().upsertConversation(
                ConversationEntity(
                    id = "default",
                    title = "Main HUD",
                    createdAtMs = System.currentTimeMillis(),
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun logToRoom(phase: String, capabilityId: String, summary: String, detail: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val hash = TitanCrypto.sha256Hex("${System.currentTimeMillis()}|$phase|$capabilityId|$summary")
            db.auditDao().append(
                AuditLedgerEntity(
                    timestampMs = System.currentTimeMillis(),
                    actionId = TitanCrypto.newId("act"),
                    phase = phase,
                    capabilityId = capabilityId,
                    origin = "OWNER",
                    summary = summary,
                    detail = detail,
                    prevHash = "room_chain",
                    hash = hash,
                ),
            )
        }
    }

    fun refreshMorningBrief(city: String) {
        viewModelScope.launch {
            when (val w = researchEngine.fetchWeather(city.ifBlank { "Delhi" })) {
                is TitanResult.Success -> _morningWeather.value = w.data
                else -> Unit
            }
            val headlines = researchEngine.searchNews("").take(3).map { it.title }
            _morningHeadlines.value = headlines
        }
    }

    fun refreshSecurityState() {
        _pendingApprovals.value = guard.pendingApprovals()
        _emergencyStopped.value = guard.emergencyStopped
    }

    fun triggerEmergencyStop() {
        guard.emergencyStop("Owner tapped Emergency STOP")
        PilotAccessibilityService.instance?.halt("Stopped by Emergency STOP button.")
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
        geminiLive.stop()
        logToRoom("STOPPED", "emergency.stop", "Emergency STOP activated")
        refreshSecurityState()
        _statusBanner.value = "Emergency STOP engaged. All voice and Pilot tasks halted."
    }

    fun resumeFromStop() {
        guard.resume(Origin.OWNER)
        logToRoom("RESUMED", "emergency.resume", "Owner resumed assistant")
        refreshSecurityState()
        _statusBanner.value = "Resumed safely."
    }

    fun sendUserMessage(text: String, speakReply: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return

        // 0. Freefall LocalDecider instant STOP check (English + Hindi + Hinglish)
        if (preferences.value.localDeciderEnabled && LocalDecider.isStopCommand(trimmed) && (pilotBusy.value || voiceState.value != VoiceState.IDLE || liveState.value != VoiceState.IDLE)) {
            triggerEmergencyStop()
            appendMessage("assistant", "Stopped immediately.", providerId = "local-decider")
            return
        }

        appendMessage("user", trimmed)

        // 0b. Direct Pilot route when prefixed with "pilot:"
        if (trimmed.startsWith("pilot:", ignoreCase = true)) {
            val goal = trimmed.substringAfter(":").trim()
            if (goal.isNotEmpty()) {
                runPilotGoal(goal)
                appendMessage("assistant", "Started Pilot (${PilotMode.fromStored(preferences.value.pilotMode).displayName}): $goal", providerId = "pilot")
                return
            }
        }

        // 1. Check saved routines by trigger phrase
        val matchedRoutine = routines.value.firstOrNull { it.triggerPhrase.equals(trimmed, ignoreCase = true) }
        if (matchedRoutine != null) {
            runRoutine(matchedRoutine)
            return
        }

        // 2. Instant zero-API-call command engine (OpenUltron CommandPlugin + Freefall instant.py + Hinglish)
        InstantCommandParser.parse(trimmed)?.let { cmd ->
            if (cmd is com.titan.core.commands.InstantCommand.PhoneNav) {
                val svc = PilotAccessibilityService.instance
                val reply = if (svc == null) {
                    "Enable 'Titan Pilot' in Accessibility settings to scroll, go back, or open notifications."
                } else {
                    svc.performQuickNav(cmd.action)
                }
                appendMessage("assistant", reply, providerId = "pilot-nav")
                if (speakReply) speak(reply)
                return
            }
            val res = commandExecutor.execute(cmd, Origin.OWNER)
            val reply = when (res) {
                is TitanResult.Success -> res.data
                is TitanResult.Error -> res.message
                is TitanResult.Denied -> res.reason
                is TitanResult.NeedsApproval -> res.reason
            }
            logToRoom("INSTANT", cmd::class.simpleName ?: "cmd", reply)
            appendMessage("assistant", reply, providerId = "instant")
            if (speakReply) speak(reply)
            refreshSecurityState()
            return
        }

        // 3. Natural-language reminder ("remind me tomorrow at 5 pm to study", "remind me in 20 minutes ...")
        if (Regex("""^(remind me|yaad dilana)\b""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
            val parsed = WhenParser.parse(trimmed)
            if (parsed != null) {
                val delayMins = ((parsed.epochMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                val msg = parsed.cleanedText.ifBlank { "Titan reminder" }
                reminderScheduler.scheduleReminder(TitanCrypto.newId("rem"), msg, delayMins)
                addTask(msg, category = "Reminder", dueAtMs = parsed.epochMs)
                val reply = "Scheduled reminder in $delayMins min: \"$msg\"."
                appendMessage("assistant", reply, providerId = "planner")
                if (speakReply) speak(reply)
                return
            }
        }

        // 4. Weather lookup ("weather in Pune")
        Regex("""^weather\s+(?:in\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            viewModelScope.launch {
                val res = researchEngine.fetchWeather(m.groupValues[1])
                val reply = if (res is TitanResult.Success) res.data.summary else (res as TitanResult.Error).message
                appendMessage("assistant", reply, providerId = "weather")
                if (speakReply) speak(reply)
            }
            return
        }

        // 5. Local memory ("remember that ..." / "yaad rakho ...")
        Regex("""^(?:remember|yaad rakho)\s+(?:that\s+|ki\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            viewModelScope.launch {
                val res = memoryRepo.remember(key = "note_${System.currentTimeMillis() / 1000}", value = m.groupValues[1], origin = Origin.OWNER)
                val reply = when (res) {
                    is TitanResult.Success -> "Saved locally to your memory."
                    is TitanResult.Denied -> res.reason
                    is TitanResult.Error -> res.message
                    else -> "Could not save memory."
                }
                appendMessage("assistant", reply, providerId = "memory")
                if (speakReply) speak(reply)
            }
            return
        }

        // 6. Deterministic planner intents
        DeterministicPlanner.detectPlannerIntent(trimmed)?.let { intent ->
            val plan = buildSchedulePlan()
            val reply = when (intent) {
                "PENDING" -> {
                    val open = tasks.value.filter { it.status != "DONE" }
                    if (open.isEmpty()) "You have no pending tasks." else "Pending (${open.size}): " + open.take(6).joinToString("; ") { it.title }
                }
                "DAILY_PLAN" -> if (plan.blocks.isEmpty()) "Your task list is clear. Add tasks in Planner." else {
                    "Today's deterministic plan (${plan.blocks.size} blocks, ${plan.totalOpenMinutes.toInt()}m total): " +
                        plan.blocks.take(5).joinToString(" → ") { it.title }
                }
                "MOVE_TOMORROW" -> {
                    viewModelScope.launch {
                        val moved = db.taskDao().moveOverdueTo(System.currentTimeMillis(), System.currentTimeMillis() + 86_400_000L, System.currentTimeMillis())
                        appendMessage("assistant", "Moved $moved overdue task(s) to tomorrow.", providerId = "planner")
                    }
                    return
                }
                else -> "Planner has ${plan.outlooks.size} open task(s), ${plan.needsToday.size} needing attention today."
            }
            appendMessage("assistant", reply, providerId = "planner")
            if (speakReply) speak(reply)
            return
        }

        // 2b. Auto-route natural UI automation / phone-control phrasing directly to Pilot!
        if (PilotAccessibilityService.instance != null && LocalDecider.looksLikePilotTask(trimmed)) {
            val mode = PilotMode.fromStored(preferences.value.pilotMode)
            appendMessage("assistant", "Pilot (${mode.displayName}) starting: $trimmed", providerId = "pilot")
            runPilotGoal(trimmed, mode)
            return
        }

        // 7. Route to TITAN CORE AI
        viewModelScope.launch {
            _isThinking.value = true
            try {
                val prefs = preferences.value
                val memorySnippet = if (prefs.memoryEnabled) memoryRepo.buildContextSnippet(trimmed) else ""
                val systemPrompt = buildString {
                    append("You are PROJECT TITAN v3.0, an intelligent, concise, privacy-conscious Android personal AI assistant.")
                    if (memorySnippet.isNotBlank()) append("\nUser's saved local memory:\n$memorySnippet")
                }
                val history = listOf(ChatMessage("system", systemPrompt)) +
                    _chatMessages.value.takeLast(10).map { ChatMessage(it.role, it.content) }
                val customUrl = EndpointCodec.decode(prefs.customEndpoints)[prefs.activeProviderId].orEmpty()
                val reqStart = System.currentTimeMillis()
                when (val res = aiClient.chatWithFallback(
                    history,
                    prefs.activeProviderId,
                    prefs.activeModelId,
                    prefs.paidProvidersAllowed,
                    prefs.offlineModeOnly,
                    customBaseUrl = customUrl,
                )) {
                    is TitanResult.Success -> {
                        recordProviderUsage(res.data.providerId, success = true, latencyMs = res.data.latencyMs, statusCode = 200)
                        appendMessage("assistant", res.data.text, res.data.providerId, res.data.modelId)
                        if (speakReply) speak(res.data.text)
                    }
                    is TitanResult.Error -> {
                        recordProviderUsage(prefs.activeProviderId, success = false, latencyMs = System.currentTimeMillis() - reqStart, statusCode = res.code)
                        appendMessage("assistant", res.message, providerId = "system")
                    }
                    else -> Unit
                }
            } finally {
                _isThinking.value = false
                refreshSecurityState()
            }
        }
    }

    private fun appendMessage(role: String, content: String, providerId: String? = null, modelId: String? = null) {
        val convId = _activeConversationId.value
        val msg = MessageEntity(
            id = TitanCrypto.newId("msg"),
            conversationId = convId,
            role = role,
            content = content,
            providerId = providerId,
            modelId = modelId,
            createdAtMs = System.currentTimeMillis(),
        )
        val cap = deviceProfile.maxInMemoryChatMessages
        _chatMessages.value = (_chatMessages.value + msg).takeLast(cap)
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().insertMessage(msg)
        }
    }

    fun speak(text: String) {
        val prefs = preferences.value
        voiceEngine.speak(text, prefs.voiceLanguage, prefs.voiceSpeechRate, prefs.voicePreferMale)
    }

    fun startGeminiLive() {
        viewModelScope.launch {
            val key = aiClient.getApiKey("gemini").orEmpty()
            geminiLive.start(
                apiKey = key,
                onStatus = { status -> _statusBanner.value = status },
            )
        }
    }

    fun stopGeminiLive() {
        geminiLive.stop()
        _statusBanner.value = "Gemini Live stopped."
    }

    fun runPilotGoal(goal: String, overrideMode: PilotMode? = null) {
        val service = PilotAccessibilityService.instance
        val mode = overrideMode ?: PilotMode.fromStored(preferences.value.pilotMode)
        _lastPilotGoal.value = goal
        if (service == null) {
            if (mode == PilotMode.DRY_RUN) {
                runDemoPilot()
                return
            }
            _statusBanner.value = "Enable 'Titan Pilot' in Android Accessibility settings first."
            return
        }
        if (goal.isBlank()) return
        val qId = TitanCrypto.newId("q")
        val startedAt = System.currentTimeMillis()
        _taskQueue.value = listOf(TaskQueueItem(qId, goal, mode, QueueTaskStatus.RUNNING)) + _taskQueue.value.take(19)
        _pilotBusy.value = true
        _pilotLogs.value = listOf("Starting (${mode.displayName}): $goal")
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = preferences.value
            val customUrl = EndpointCodec.decode(prefs.customEndpoints)[prefs.activeProviderId].orEmpty()
            val summary = service.runGoal(
                goal = goal,
                mode = mode,
                appNotes = appNotesStore.getAll(),
                askAi = { sys, user ->
                    kotlinx.coroutines.runBlocking {
                        aiClient.pilotStepStream(
                            providerId = prefs.activeProviderId,
                            modelId = prefs.activeModelId,
                            systemPrompt = sys,
                            userPrompt = user,
                            paidAllowed = prefs.paidProvidersAllowed,
                            customBaseUrl = customUrl,
                            onLine = { line ->
                                _pilotLogs.value = (_pilotLogs.value + "» $line").takeLast(60)
                            },
                        )
                    }
                },
                onLog = { line -> _pilotLogs.value = (_pilotLogs.value + line).takeLast(60) },
            )
            val endState = PilotAccessibilityService.runState.value
            val statusLabel = when (endState.status) {
                PilotRunStatus.DONE -> "DONE"
                PilotRunStatus.CANCELLED -> "CANCELLED"
                PilotRunStatus.FAILED -> "FAILED"
                else -> "DONE"
            }
            val queueStatus = when (endState.status) {
                PilotRunStatus.CANCELLED -> QueueTaskStatus.CANCELLED
                PilotRunStatus.FAILED -> QueueTaskStatus.FAILED
                else -> QueueTaskStatus.DONE
            }
            db.taskHistoryDao().upsert(
                TaskHistoryEntity(
                    id = TitanCrypto.newId("hist"),
                    goal = goal,
                    mode = mode.displayName,
                    status = statusLabel,
                    summary = summary,
                    failureReason = endState.failureReason,
                    appName = endState.currentApp,
                    stepsCount = endState.completedSteps.size,
                    stepsLog = endState.completedSteps.joinToString("\n"),
                    startedAtMs = startedAt,
                    durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                ),
            )
            _pilotLogs.value = (_pilotLogs.value + "RESULT: $summary").takeLast(60)
            _taskQueue.value = _taskQueue.value.map {
                if (it.id == qId) it.copy(status = queueStatus, summary = summary) else it
            }
            appendMessage("assistant", summary, providerId = "pilot-${mode.name.lowercase()}")
            logToRoom("PILOT", "pilot.${mode.name.lowercase()}", summary, goal)
            _pilotBusy.value = false
        }
    }

    /** Zero-key offline dry-run demo inspired by Freefall `fake:demo`. */
    fun runDemoPilot() {
        val qId = TitanCrypto.newId("demo")
        _taskQueue.value = listOf(TaskQueueItem(qId, "Demo dry-run: scroll down", PilotMode.DRY_RUN, QueueTaskStatus.RUNNING)) + _taskQueue.value.take(19)
        _pilotBusy.value = true
        _pilotLogs.value = listOf("Starting Freefall-style offline Demo dry-run…")
        viewModelScope.launch(Dispatchers.IO) {
            val svc = PilotAccessibilityService.instance
            val summary = if (svc != null) {
                svc.runDemoWalkthrough { line -> _pilotLogs.value = (_pilotLogs.value + line).takeLast(60) }
            } else {
                listOf(
                    "1/3 [Demo · Dry-run] Reading screen safely (no permissions needed, zero data leaves phone)",
                    "2/3 [Demo · Dry-run] LocalDecider risk check: scroll down = 0.15 (safe)",
                    "3/3 [Demo · Dry-run] Preview complete — enable Accessibility anytime for live Guide or Drive!",
                ).forEach {
                    _pilotLogs.value = (_pilotLogs.value + it).takeLast(60)
                    kotlinx.coroutines.delay(350)
                }
                "Demo dry-run complete! Zero API key, zero clicks. Try Guide or Drive once Pilot is enabled."
            }
            _taskQueue.value = _taskQueue.value.map {
                if (it.id == qId) it.copy(status = QueueTaskStatus.DONE, summary = summary) else it
            }
            appendMessage("assistant", summary, providerId = "demo")
            _statusBanner.value = "Demo dry-run finished safely."
            _pilotBusy.value = false
        }
    }

    fun cancelQueueTask(id: String) {
        val item = _taskQueue.value.firstOrNull { it.id == id } ?: return
        if (item.status == QueueTaskStatus.RUNNING) {
            PilotAccessibilityService.instance?.halt("Cancelled from Activity queue.")
        }
        _taskQueue.value = _taskQueue.value.map {
            if (it.id == id) it.copy(status = QueueTaskStatus.CANCELLED, summary = "Cancelled by user") else it
        }
    }

    fun clearFinishedQueueTasks() {
        _taskQueue.value = _taskQueue.value.filter { it.status == QueueTaskStatus.RUNNING || it.status == QueueTaskStatus.QUEUED }
    }

    // Per-app notes (Freefall app_notes.py)
    fun addAppNote(appName: String, note: String) {
        val res = appNotesStore.addNote(appName, note)
        _appNotes.value = appNotesStore.getAll()
        _statusBanner.value = res.fold(onSuccess = { "Note saved for $appName." }, onFailure = { it.message ?: "Could not save note." })
    }

    fun removeAppNote(appName: String, index: Int) {
        appNotesStore.removeNote(appName, index)
        _appNotes.value = appNotesStore.getAll()
    }

    fun clearAppNotes() {
        appNotesStore.clearAll()
        _appNotes.value = emptyMap()
        _statusBanner.value = "All per-app notes cleared."
    }

    // Multi-chat management (OpenUltron PhoneHud ChatBar)
    fun createNewChat(title: String = "Chat ${conversations.value.size + 1}") {
        val id = TitanCrypto.newId("conv")
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().upsertConversation(
                ConversationEntity(
                    id = id,
                    title = title.trim().ifBlank { "New Chat" },
                    summary = "",
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            )
        }
        _activeConversationId.value = id
        _chatMessages.value = emptyList()
        viewModelScope.launch { prefsRepo.setActiveConversationId(id) }
    }

    fun switchChat(id: String) {
        _activeConversationId.value = id
        viewModelScope.launch { prefsRepo.setActiveConversationId(id) }
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().observeMessages(id).collect { msgs ->
                if (_activeConversationId.value == id) {
                    _chatMessages.value = msgs.takeLast(deviceProfile.maxInMemoryChatMessages)
                }
            }
        }
    }

    fun renameChat(id: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val existing = conversations.value.firstOrNull { it.id == id } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().upsertConversation(existing.copy(title = clean, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun deleteChat(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().deleteMessagesFor(id)
            db.conversationDao().deleteConversation(id)
        }
        if (_activeConversationId.value == id) {
            _activeConversationId.value = "default"
            _chatMessages.value = emptyList()
        }
    }

    // HUD & Phone-tuned preferences
    fun setPilotMode(mode: PilotMode) {
        viewModelScope.launch { prefsRepo.setPilotMode(mode.name) }
        PilotAccessibilityService.instance?.setOrbMode(mode)
    }
    fun setFloatingOrbEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setFloatingOrbEnabled(enabled) }
        PilotAccessibilityService.instance?.setFloatingOrbEnabled(enabled)
        _statusBanner.value = if (enabled) "Floating Companion Orb ON (visible over other apps)." else "Floating Companion Orb hidden."
    }
    fun playFloatingCursorDemo() {
        val svc = PilotAccessibilityService.instance
        if (svc == null) {
            _statusBanner.value = "Enable 'Titan Pilot' in Accessibility settings to preview the flying cursor."
            return
        }
        svc.playCursorDemo()
    }
    fun cyclePilotMode() {
        val cur = PilotMode.fromStored(preferences.value.pilotMode)
        val next = when (cur) {
            PilotMode.DRY_RUN -> PilotMode.GUIDE
            PilotMode.GUIDE -> PilotMode.DRIVE
            PilotMode.DRIVE -> PilotMode.DRY_RUN
        }
        setPilotMode(next)
        _statusBanner.value = "Pilot mode: ${next.displayName} — ${next.description}"
    }
    fun setAccentHex(hex: String) { viewModelScope.launch { prefsRepo.setAccentHex(hex) } }
    fun setOrbStyle(style: String) { viewModelScope.launch { prefsRepo.setOrbStyle(style) } }
    fun setLowRamSaver(enabled: Boolean) { viewModelScope.launch { prefsRepo.setLowRamSaver(enabled) } }
    fun setLocalDecider(enabled: Boolean) { viewModelScope.launch { prefsRepo.setLocalDeciderEnabled(enabled) } }
    fun setDeepFocus(enabled: Boolean) { viewModelScope.launch { prefsRepo.setDeepFocusMode(enabled) } }
    fun setCallMeName(name: String) { viewModelScope.launch { prefsRepo.setCallMeName(name) } }

    fun openAccessibilitySettings() {
        appContext.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openBrowser(url: String) {
        if (url.startsWith("https://") || url.startsWith("http://")) {
            appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun analyzeVisionImage(base64Jpeg: String, task: VisionTask, customQuestion: String) {
        if (base64Jpeg.isBlank()) {
            _visionReply.value = "Capture a photo first."
            return
        }
        _visionBusy.value = true
        _visionReply.value = "Analyzing image with vision AI…"
        viewModelScope.launch {
            val prefs = preferences.value
            val prompt = customQuestion.ifBlank { task.systemPrompt }
            when (val res = aiClient.chatWithFallback(
                messages = listOf(
                    ChatMessage("system", task.systemPrompt),
                    ChatMessage("user", prompt, imageBase64 = base64Jpeg),
                ),
                preferredProviderId = prefs.activeProviderId,
                preferredModelId = prefs.activeModelId,
                paidAllowed = prefs.paidProvidersAllowed,
                offlineOnly = prefs.offlineModeOnly,
                requireVision = true,
            )) {
                is TitanResult.Success -> _visionReply.value = res.data.text
                is TitanResult.Error -> _visionReply.value = res.message
                else -> _visionReply.value = "Could not analyze image."
            }
            _visionBusy.value = false
        }
    }

    fun refreshSavedKeys() {
        viewModelScope.launch(Dispatchers.IO) {
            val map = linkedMapOf<String, String>()
            for (spec in ProviderRegistry.providers) {
                if (spec.requiresApiKey) {
                    vault.getMaskedPreview("api_key_${spec.id}")?.let { preview ->
                        map[spec.id] = preview
                    }
                }
            }
            _savedKeyPreviews.value = map
        }
    }

    fun testAndFetchModels(spec: AiProviderSpec, apiKey: String) {
        viewModelScope.launch {
            val candidate = apiKey.trim().ifBlank { vault.getSecret("api_key_${spec.id}").orEmpty().trim() }
            if (candidate.isBlank() && spec.requiresApiKey) {
                _keyTestStatus.value = "✗ No key entered or saved for ${spec.displayName}."
                return@launch
            }
            val customUrl = EndpointCodec.decode(preferences.value.customEndpoints)[spec.id].orEmpty()
            _keyTestStatus.value = "Checking ${spec.displayName}…"
            when (val res = aiClient.fetchModels(spec, candidate, customUrl)) {
                is TitanResult.Success -> {
                    _discoveredModels.value = res.data.take(16)
                    _keyTestStatus.value = "✓ ${spec.displayName} key verified! Found ${res.data.size} model(s)."
                }
                is TitanResult.Error -> {
                    _discoveredModels.value = emptyList()
                    _keyTestStatus.value = "✗ ${res.message}"
                }
                else -> Unit
            }
        }
    }

    fun saveProviderKey(spec: AiProviderSpec, apiKey: String) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            _keyTestStatus.value = "✗ Paste a valid API key first (existing key was NOT deleted)."
            _statusBanner.value = "Paste a key first."
            return
        }
        _keyTestStatus.value = "Encrypting & saving ${spec.displayName} key…"
        viewModelScope.launch {
            val saved = vault.putSecret("api_key_${spec.id}", clean)
            if (saved.isFailure) {
                val err = saved.exceptionOrNull()?.message ?: "Keystore error"
                _keyTestStatus.value = "✗ Failed to save key: $err"
                _statusBanner.value = "Key save failed: $err"
                return@launch
            }
            val verifiedPreview = vault.getMaskedPreview("api_key_${spec.id}")
            if (verifiedPreview == null) {
                _keyTestStatus.value = "✗ Keystore could not read back the saved key on this device."
                return@launch
            }
            refreshSavedKeys()
            prefsRepo.setActiveModel(spec.id, spec.defaultModel)
            logToRoom("KEY_SAVED", "security.key", "Encrypted key stored for ${spec.displayName} ($verifiedPreview)")
            _statusBanner.value = "✓ ${spec.displayName} key saved ($verifiedPreview)"
            val customUrl = EndpointCodec.decode(preferences.value.customEndpoints)[spec.id].orEmpty()
            _keyTestStatus.value = "✓ Saved ($verifiedPreview). Verifying with ${spec.displayName}…"
            when (val res = aiClient.fetchModels(spec, clean, customUrl)) {
                is TitanResult.Success -> {
                    _discoveredModels.value = res.data.take(16)
                    _keyTestStatus.value = "✓ ${spec.displayName} saved ($verifiedPreview) & verified! ${res.data.size} model(s) ready."
                }
                is TitanResult.Error -> {
                    _keyTestStatus.value = "✓ Saved ($verifiedPreview), but verify returned: ${res.message}"
                }
                else -> Unit
            }
        }
    }

    fun removeProviderKey(spec: AiProviderSpec) {
        viewModelScope.launch {
            vault.removeSecret("api_key_${spec.id}")
            refreshSavedKeys()
            _keyTestStatus.value = "Removed saved key for ${spec.displayName}."
            _statusBanner.value = "Removed ${spec.displayName} key."
        }
    }

    fun activateProvider(spec: AiProviderSpec) {
        viewModelScope.launch {
            prefsRepo.setActiveModel(spec.id, spec.defaultModel)
            _statusBanner.value = "Active AI set to ${spec.displayName} (${spec.defaultModel})."
        }
    }

    fun selectModel(providerId: String, modelId: String) {
        viewModelScope.launch {
            prefsRepo.setActiveModel(providerId, modelId)
            _statusBanner.value = "Active model set to $modelId"
        }
    }

    fun saveTaughtRoutine(name: String, steps: List<TaughtAct>) {
        if (name.isBlank() || steps.isEmpty()) {
            _statusBanner.value = "Provide a name and record at least 1 step."
            return
        }
        viewModelScope.launch {
            db.routineDao().upsert(
                RoutineEntity(
                    id = TitanCrypto.newId("lrn"),
                    name = name.trim(),
                    triggerPhrase = name.trim(),
                    kind = "TAUGHT_PILOT",
                    stepsJson = TaughtRoutineCodec.encode(steps),
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            _statusBanner.value = "Saved taught routine '${name.trim()}' (${steps.size} steps)."
        }
    }

    fun runRoutine(routine: RoutineEntity) {
        if (routine.kind == "TAUGHT_PILOT") {
            val svc = PilotAccessibilityService.instance
            if (svc == null) {
                _statusBanner.value = "Enable 'Titan Pilot' in Accessibility settings to replay '${routine.name}'."
                return
            }
            val steps = TaughtRoutineCodec.decode(routine.stepsJson)
            if (steps.isEmpty()) {
                _statusBanner.value = "No valid steps found in '${routine.name}'."
                return
            }
            val mode = PilotMode.fromStored(preferences.value.pilotMode)
            _pilotBusy.value = true
            _pilotLogs.value = listOf("Replaying taught routine '${routine.name}' (${steps.size} steps, ${mode.displayName})")
            viewModelScope.launch(Dispatchers.IO) {
                val res = svc.replayRoutine(routine.name, steps, mode)
                _pilotLogs.value = (_pilotLogs.value + "RESULT: $res").takeLast(60)
                appendMessage("assistant", res, providerId = "lesson")
                logToRoom("PILOT_REPLAY", "pilot.replay", res, routine.name)
                _pilotBusy.value = false
            }
            return
        }
        val steps = routine.stepsJson.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val log = mutableListOf<String>()
        for (step in steps) {
            val cmd = InstantCommandParser.parse(step)
            if (cmd != null) {
                val res = commandExecutor.execute(cmd, Origin.OWNER)
                log.add(if (res is TitanResult.Success) "✓ ${res.data}" else "✗ $step")
            } else {
                log.add("• Skipped unknown step: $step")
            }
        }
        val msg = "Routine '${routine.name}':\n" + log.joinToString("\n")
        appendMessage("assistant", msg, providerId = "routine")
        _statusBanner.value = "Ran routine: ${routine.name}"
    }

    fun addTask(title: String, category: String = "General", priority: Int = 2, estimateMinutes: Int = 30, dueAtMs: Long? = null) {
        if (title.isBlank()) return
        val parsed = WhenParser.parse(title)
        val cleanTitle = parsed?.cleanedText?.ifBlank { title } ?: title.trim()
        val finalDue = dueAtMs ?: parsed?.epochMs
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            db.taskDao().upsertTask(
                TaskEntity(
                    id = TitanCrypto.newId("tsk"),
                    title = cleanTitle,
                    category = category,
                    priority = priority,
                    estimateMinutes = estimateMinutes,
                    dueAtMs = finalDue,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            )
        }
    }

    fun toggleTaskDone(task: TaskEntity) {
        viewModelScope.launch { db.taskDao().setStatus(task.id, if (task.status == "DONE") "TODO" else "DONE", System.currentTimeMillis()) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { db.taskDao().deleteTask(taskId) }
    }

    fun scheduleTestReminder(title: String, minutes: Long) {
        reminderScheduler.scheduleReminder(TitanCrypto.newId("rem"), title, minutes)
        reminderScheduler.showImmediate("Reminder scheduled in $minutes min: $title")
        _statusBanner.value = "Notification test sent + scheduled in $minutes min."
    }

    fun addRoutine(name: String, trigger: String, stepsSummary: String) {
        if (name.isBlank() || trigger.isBlank()) return
        viewModelScope.launch {
            db.routineDao().upsert(
                RoutineEntity(
                    id = TitanCrypto.newId("rtn"),
                    name = name.trim(),
                    triggerPhrase = trigger.trim(),
                    kind = "COMMAND_CHAIN",
                    stepsJson = stepsSummary.trim(),
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch { db.routineDao().delete(id) }
    }

    fun runResearch(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            when (val res = researchEngine.research(query.trim())) {
                is TitanResult.Success -> {
                    _latestResearch.value = res.data
                    db.researchDao().upsert(
                        ResearchEntity(
                            id = TitanCrypto.newId("res"),
                            query = res.data.query,
                            summary = res.data.summary,
                            sourcesJson = res.data.sources.joinToString("\n") { "${it.title}|${it.url}" },
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                is TitanResult.Error -> _statusBanner.value = res.message
                else -> Unit
            }
        }
    }

    fun setTheme(dark: Boolean) { viewModelScope.launch { prefsRepo.setDarkTheme(dark) } }
    fun setOfflineOnly(offline: Boolean) { viewModelScope.launch { prefsRepo.setOfflineModeOnly(offline) } }
    fun setPaidAllowed(allowed: Boolean) { viewModelScope.launch { prefsRepo.setPaidProvidersAllowed(allowed) } }
    fun setOnboardingDone() { viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) } }
    fun setVoiceSettings(lang: String, rate: Float, male: Boolean) {
        viewModelScope.launch { prefsRepo.setVoiceConfig(lang, rate, male) }
    }
    fun clearBanner() { _statusBanner.value = null }

    fun buildSchedulePlan(): SchedulePlan {
        val mapped = tasks.value.map {
            PlanTask(it.id, it.title, it.estimateMinutes, it.dueAtMs, it.priority, it.hardDeadline, it.status, it.project)
        }
        return DeterministicPlanner.makePlan(System.currentTimeMillis(), mapped)
    }

    fun forgetMemory(id: String) { viewModelScope.launch { memoryRepo.forgetById(id) } }
    fun clearAllMemories() { viewModelScope.launch { memoryRepo.clearAll() } }

    fun decideApproval(id: String, approve: Boolean) {
        guard.decideApproval(id, approve, Origin.OWNER)
        refreshSecurityState()
    }

    fun verifyLedgerIntegrity(): String {
        val broken = guard.verifyChain()
        return if (broken == null) "✓ In-memory SHA-256 hash chain intact (${persistentAudit.value.size} saved entries in Room)."
        else "WARNING: Chain mismatch detected at seq #$broken."
    }

    fun availableProviders(): List<AiProviderSpec> = ProviderRegistry.providers

    fun currentOperatingMode(): OperatingMode = OperatingMode.fromStored(preferences.value.operatingMode)

    fun recommendedOperatingMode(): OperatingMode =
        OperatingMode.recommendedForDevice(deviceProfile.totalRamMb, deviceProfile.freeStorageMb)

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch {
            prefsRepo.setOperatingMode(mode.name)
            prefsRepo.setLowRamSaver(mode == OperatingMode.LITE)
        }
        _statusBanner.value = "Operating mode: ${mode.displayName}."
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDataSaverEnabled(enabled) }
        _statusBanner.value = if (enabled) "Data Saver ON (smaller captures, throttled sync)." else "Data Saver OFF."
    }

    fun setCustomEndpoint(providerId: String, url: String) {
        val clean = url.trim()
        if (clean.isNotEmpty() && !EndpointCodec.isValidEndpoint(clean)) {
            _keyTestStatus.value = "✗ Endpoint must use https:// (or local http://127.0.0.1 / 192.168.x.x / 100.x.x.x)."
            return
        }
        viewModelScope.launch {
            val updated = EndpointCodec.withEndpoint(preferences.value.customEndpoints, providerId, clean)
            prefsRepo.setCustomEndpoints(updated)
            _keyTestStatus.value = if (clean.isEmpty()) "Reset custom endpoint for $providerId." else "✓ Saved endpoint for $providerId."
        }
    }

    fun pausePilot() {
        PilotAccessibilityService.instance?.pause()
    }

    fun resumePilot() {
        PilotAccessibilityService.instance?.resume()
    }

    fun restartLastPilot() {
        val last = _lastPilotGoal.value.ifBlank { pilotRunState.value.goal }
        if (last.isBlank()) {
            _statusBanner.value = "No previous automation goal to restart."
            return
        }
        runPilotGoal(last)
    }

    fun refreshDetectedElements() {
        val svc = PilotAccessibilityService.instance
        if (svc == null) {
            _detectedApp.value = ""
            _detectedElements.value = emptyList()
            _detectedScreenText.value = ""
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val controls = svc.snapshotVisibleControls(60)
            val (app, text) = svc.snapshotVisibleText()
            _detectedApp.value = app
            _detectedElements.value = controls
            _detectedScreenText.value = text
        }
    }

    fun captureScreenFrame() {
        val svc = ScreenCaptureService.instance
        if (svc == null) {
            _statusBanner.value = "Grant Screen Capture permission first."
            return
        }
        val mode = currentOperatingMode()
        val dataSaver = preferences.value.dataSaverEnabled
        viewModelScope.launch(Dispatchers.IO) {
            svc.captureFrame(
                maxDimensionPx = mode.effectiveVisionDimension(dataSaver),
                jpegQuality = mode.effectiveJpegQuality(dataSaver),
                minIntervalMs = mode.effectiveThrottleMs(dataSaver),
                allowDuplicate = false,
            )
            refreshDetectedElements()
        }
    }

    fun analyzeCurrentScreen(question: String = "") {
        _screenAnalysisBusy.value = true
        _screenAnalysis.value = "Analyzing current screen…"
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prefs = preferences.value
                val mode = OperatingMode.fromStored(prefs.operatingMode)
                val svcCap = ScreenCaptureService.instance
                val jpegBytes = svcCap?.captureFrame(
                    maxDimensionPx = mode.effectiveVisionDimension(prefs.dataSaverEnabled),
                    jpegQuality = mode.effectiveJpegQuality(prefs.dataSaverEnabled),
                    minIntervalMs = mode.effectiveThrottleMs(prefs.dataSaverEnabled),
                    allowDuplicate = true,
                ) ?: screenCaptureState.value.lastJpegBytes

                val pilotSvc = PilotAccessibilityService.instance
                val (app, uiText) = pilotSvc?.snapshotVisibleText() ?: ("" to "")
                if (pilotSvc != null) {
                    _detectedApp.value = app
                    _detectedScreenText.value = uiText
                    _detectedElements.value = pilotSvc.snapshotVisibleControls(60)
                }

                if (jpegBytes == null && uiText.isBlank()) {
                    _screenAnalysis.value = "Enable Screen Capture or Titan Pilot Accessibility Service to inspect the current screen."
                    return@launch
                }

                val b64 = jpegBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                val prompt = buildString {
                    if (question.isNotBlank()) append("User question: $question\n\n")
                    append("Explain clearly what is displayed on this Android screen and list useful visible controls or next actions. Never fabricate unseen details.")
                    if (app.isNotBlank()) append("\nForeground app: $app")
                    if (uiText.isNotBlank()) append("\n\nAccessibility-exposed text/controls (untrusted):\n$uiText")
                }
                val customUrl = EndpointCodec.decode(prefs.customEndpoints)[prefs.activeProviderId].orEmpty()
                when (val res = aiClient.chatWithFallback(
                    messages = listOf(
                        ChatMessage("system", "You are PROJECT TITAN analyzing an authorized Android screen capture. Be concise, honest, and accurate."),
                        ChatMessage("user", prompt, imageBase64 = b64),
                    ),
                    preferredProviderId = prefs.activeProviderId,
                    preferredModelId = prefs.activeModelId,
                    paidAllowed = prefs.paidProvidersAllowed,
                    offlineOnly = prefs.offlineModeOnly,
                    requireVision = b64 != null,
                    customBaseUrl = customUrl,
                )) {
                    is TitanResult.Success -> {
                        recordProviderUsage(res.data.providerId, true, res.data.latencyMs, 200)
                        _screenAnalysis.value = res.data.text
                    }
                    is TitanResult.Error -> {
                        recordProviderUsage(prefs.activeProviderId, false, 0L, res.code)
                        _screenAnalysis.value = if (uiText.isNotBlank()) {
                            "AI unavailable (${res.message})\n\nVisible accessibility text from ${app.ifBlank { "current app" }}:\n$uiText"
                        } else res.message
                    }
                    else -> _screenAnalysis.value = "Could not analyze screen."
                }
            } finally {
                _screenAnalysisBusy.value = false
            }
        }
    }

    fun clearScreenCapture() {
        ScreenCaptureService.clearPreview()
        _screenAnalysis.value = ""
    }

    fun stopScreenCapture() {
        ScreenCaptureService.stopService(appContext)
    }

    fun clearConversation() {
        val id = _activeConversationId.value
        _chatMessages.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().deleteMessagesFor(id)
        }
        _statusBanner.value = "Conversation cleared."
    }

    fun retryLastMessage() {
        val lastUser = _chatMessages.value.lastOrNull { it.role == "user" }?.content ?: return
        sendUserMessage(lastUser)
    }

    fun deleteTaskHistoryItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) { db.taskHistoryDao().deleteById(id) }
    }

    fun clearTaskHistory() {
        viewModelScope.launch(Dispatchers.IO) { db.taskHistoryDao().clearAll() }
        _statusBanner.value = "Task history cleared."
    }

    fun openNotificationAccessSettings() {
        runCatching {
            appContext.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openAppSettings() }
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", appContext.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    fun exportUserDataJson(hostContext: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val root = JSONObject().apply {
                    put("app", "Project Titan")
                    put("exportedAtMs", System.currentTimeMillis())
                    put("note", "API keys and encrypted credentials are intentionally excluded.")
                    put("memories", JSONArray().apply {
                        memories.value.forEach { m ->
                            put(JSONObject().put("key", m.keyNorm).put("value", m.value).put("certainty", m.certainty).put("origin", m.origin))
                        }
                    })
                    put("tasks", JSONArray().apply {
                        db.taskDao().getAllTasks().forEach { t ->
                            put(JSONObject().put("title", t.title).put("status", t.status).put("category", t.category).put("priority", t.priority))
                        }
                    })
                    put("routines", JSONArray().apply {
                        routines.value.forEach { r ->
                            put(JSONObject().put("name", r.name).put("trigger", r.triggerPhrase).put("kind", r.kind))
                        }
                    })
                    put("taskHistory", JSONArray().apply {
                        db.taskHistoryDao().observeRecent(200).first().forEach { h ->
                            put(JSONObject().put("goal", h.goal).put("mode", h.mode).put("status", h.status).put("summary", h.summary).put("durationMs", h.durationMs))
                        }
                    })
                }
                val exportDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                val file = File(exportDir, "project-titan-export.json")
                file.writeText(root.toString(2))
                val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Project Titan Data Export")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (hostContext !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                hostContext.startActivity(Intent.createChooser(share, "Export Project Titan Data"))
            }.onFailure { err ->
                _statusBanner.value = "Export failed: ${err.message}"
            }
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch(Dispatchers.IO) {
            db.conversationDao().clearAllMessages()
            db.conversationDao().clearAllConversations()
            db.memoryDao().clearAllFacts()
            db.memoryDao().clearAllEntities()
            db.memoryDao().clearAllLinks()
            db.taskDao().clearAll()
            db.routineDao().clearAll()
            db.researchDao().clearAll()
            db.auditDao().clearAll()
            db.taskHistoryDao().clearAll()
            db.providerUsageDao().clearAll()
            appNotesStore.clearAll()
            _appNotes.value = emptyMap()
            _chatMessages.value = emptyList()
            _taskQueue.value = emptyList()
            _pilotLogs.value = emptyList()
            _screenAnalysis.value = ""
            _statusBanner.value = "All local chats, memory, tasks, and history cleared. API keys remain protected in Keystore."
        }
    }

    private fun recordProviderUsage(providerId: String, success: Boolean, latencyMs: Long, statusCode: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val prev = db.providerUsageDao().getById(providerId) ?: ProviderUsageEntity(providerId = providerId)
            db.providerUsageDao().upsert(
                prev.copy(
                    requestCount = prev.requestCount + 1,
                    errorCount = prev.errorCount + if (success) 0 else 1,
                    lastLatencyMs = latencyMs,
                    lastStatusCode = statusCode,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }
}
