package com.titan.assistant.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.titan.core.ai.AiProviderSpec
import com.titan.core.ai.ChatMessage
import com.titan.core.ai.ProviderRegistry
import com.titan.core.ai.TitanAiClient
import com.titan.core.commands.InstantCommandExecutor
import com.titan.core.commands.InstantCommandParser
import com.titan.core.common.Origin
import com.titan.core.common.TitanCrypto
import com.titan.core.common.TitanResult
import com.titan.core.database.MessageEntity
import com.titan.core.database.PreferencesRepository
import com.titan.core.database.ResearchEntity
import com.titan.core.database.RoutineEntity
import com.titan.core.database.TaskEntity
import com.titan.core.database.TitanDatabase
import com.titan.core.database.TitanPreferences
import com.titan.core.memory.TitanMemoryRepository
import com.titan.core.pilot.PilotAccessibilityService
import com.titan.core.planner.DeterministicPlanner
import com.titan.core.planner.PlanTask
import com.titan.core.planner.ReminderScheduler
import com.titan.core.planner.SchedulePlan
import com.titan.core.research.ResearchEngine
import com.titan.core.research.ResearchReport
import com.titan.core.security.AuditEntry
import com.titan.core.security.GuardEngine
import com.titan.core.security.KeystoreVault
import com.titan.core.security.PendingApproval
import com.titan.core.voice.TitanVoiceEngine
import com.titan.core.voice.VoiceState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TitanViewModel @Inject constructor(
    val guard: GuardEngine,
    private val vault: KeystoreVault,
    private val db: TitanDatabase,
    private val prefsRepo: PreferencesRepository,
    private val aiClient: TitanAiClient,
    val voiceEngine: TitanVoiceEngine,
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

    val voiceState: StateFlow<VoiceState> = voiceEngine.state
    val pilotConnected: StateFlow<Boolean> = PilotAccessibilityService.connected

    private val _chatMessages = MutableStateFlow<List<MessageEntity>>(
        listOf(
            MessageEntity(
                id = "welcome",
                conversationId = "default",
                role = "assistant",
                content = "Welcome to PROJECT TITAN. I can run instant commands offline, remember facts locally, plan your day, research with real links, and connect to your chosen AI provider.",
                createdAtMs = System.currentTimeMillis(),
            ),
        ),
    )
    val chatMessages: StateFlow<List<MessageEntity>> = _chatMessages.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _latestResearch = MutableStateFlow<ResearchReport?>(null)
    val latestResearch: StateFlow<ResearchReport?> = _latestResearch.asStateFlow()

    private val _auditEntries = MutableStateFlow<List<AuditEntry>>(emptyList())
    val auditEntries: StateFlow<List<AuditEntry>> = _auditEntries.asStateFlow()

    private val _pendingApprovals = MutableStateFlow<List<PendingApproval>>(emptyList())
    val pendingApprovals: StateFlow<List<PendingApproval>> = _pendingApprovals.asStateFlow()

    private val _emergencyStopped = MutableStateFlow(false)
    val emergencyStopped: StateFlow<Boolean> = _emergencyStopped.asStateFlow()

    init {
        voiceEngine.initTts()
        refreshSecurityState()
    }

    fun refreshSecurityState() {
        _auditEntries.value = guard.history(100)
        _pendingApprovals.value = guard.pendingApprovals()
        _emergencyStopped.value = guard.emergencyStopped
    }

    fun triggerEmergencyStop() {
        guard.emergencyStop("Owner tapped Emergency STOP")
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
        refreshSecurityState()
        _statusBanner.value = "Emergency STOP engaged. All active operations halted."
    }

    fun resumeFromStop() {
        guard.resume(Origin.OWNER)
        refreshSecurityState()
        _statusBanner.value = "Resumed safely."
    }

    fun sendUserMessage(text: String, speakReply: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        appendMessage("user", trimmed)

        // 1. Instant zero-API-call command engine first
        InstantCommandParser.parse(trimmed)?.let { cmd ->
            val res = commandExecutor.execute(cmd, Origin.OWNER)
            val reply = when (res) {
                is TitanResult.Success -> res.data
                is TitanResult.Error -> res.message
                is TitanResult.Denied -> res.reason
                is TitanResult.NeedsApproval -> res.reason
            }
            appendMessage("assistant", reply, providerId = "instant")
            if (speakReply) speak(reply)
            refreshSecurityState()
            return
        }

        // 2. Deterministic memory command ("remember that ...")
        Regex("""^remember\s+(?:that\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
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

        // 3. Deterministic planner intent
        DeterministicPlanner.detectPlannerIntent(trimmed)?.let { intent ->
            val plan = buildSchedulePlan()
            val reply = when (intent) {
                "PENDING" -> {
                    val open = tasks.value.filter { it.status != "DONE" }
                    if (open.isEmpty()) "You have no pending tasks." else "Pending (${open.size}): " + open.take(5).joinToString("; ") { it.title }
                }
                "DAILY_PLAN" -> if (plan.blocks.isEmpty()) "Your task list is clear. Add tasks in Planner to generate a schedule." else {
                    "Today's deterministic plan (${plan.blocks.size} blocks, ${plan.totalOpenMinutes.toInt()}m total): " +
                        plan.blocks.take(4).joinToString(" → ") { it.title }
                }
                "MOVE_TOMORROW" -> {
                    viewModelScope.launch {
                        val tomorrow = System.currentTimeMillis() + 86_400_000L
                        val moved = db.taskDao().moveOverdueTo(System.currentTimeMillis(), tomorrow, System.currentTimeMillis())
                        appendMessage("assistant", "Moved $moved overdue task(s) to tomorrow.", providerId = "planner")
                    }
                    return
                }
                else -> "Planner has ${plan.outlooks.size} open task(s) and ${plan.needsToday.size} needing attention today."
            }
            appendMessage("assistant", reply, providerId = "planner")
            if (speakReply) speak(reply)
            return
        }

        // 4. Route to TITAN CORE AI provider
        viewModelScope.launch {
            val prefs = preferences.value
            val memorySnippet = if (prefs.memoryEnabled) memoryRepo.buildContextSnippet(trimmed) else ""
            val systemPrompt = buildString {
                append("You are PROJECT TITAN, a helpful, concise, privacy-conscious Android personal AI assistant.")
                if (memorySnippet.isNotBlank()) {
                    append("\nUser's saved local memory:\n$memorySnippet")
                }
            }
            val history = listOf(ChatMessage("system", systemPrompt)) +
                _chatMessages.value.takeLast(10).map { ChatMessage(it.role, it.content) }
            when (val res = aiClient.chatWithFallback(history, prefs.activeProviderId, prefs.activeModelId, prefs.paidProvidersAllowed, prefs.offlineModeOnly)) {
                is TitanResult.Success -> {
                    appendMessage("assistant", res.data.text, res.data.providerId, res.data.modelId)
                    if (speakReply) speak(res.data.text)
                }
                is TitanResult.Error -> {
                    appendMessage("assistant", res.message, providerId = "system")
                }
                else -> Unit
            }
            refreshSecurityState()
        }
    }

    private fun appendMessage(role: String, content: String, providerId: String? = null, modelId: String? = null) {
        _chatMessages.value = _chatMessages.value + MessageEntity(
            id = TitanCrypto.newId("msg"),
            conversationId = "default",
            role = role,
            content = content,
            providerId = providerId,
            modelId = modelId,
            createdAtMs = System.currentTimeMillis(),
        )
    }

    fun speak(text: String) {
        val prefs = preferences.value
        voiceEngine.speak(text, prefs.voiceLanguage, prefs.voiceSpeechRate, prefs.voicePreferMale)
    }

    fun addTask(title: String, category: String = "General", priority: Int = 2, estimateMinutes: Int = 30, dueAtMs: Long? = null) {
        if (title.isBlank()) return
        val now = System.currentTimeMillis()
        val task = TaskEntity(
            id = TitanCrypto.newId("tsk"),
            title = title.trim(),
            category = category,
            priority = priority,
            estimateMinutes = estimateMinutes,
            dueAtMs = dueAtMs,
            createdAtMs = now,
            updatedAtMs = now,
        )
        viewModelScope.launch { db.taskDao().upsertTask(task) }
    }

    fun toggleTaskDone(task: TaskEntity) {
        val next = if (task.status == "DONE") "TODO" else "DONE"
        viewModelScope.launch { db.taskDao().setStatus(task.id, next, System.currentTimeMillis()) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { db.taskDao().deleteTask(taskId) }
    }

    fun scheduleTestReminder(title: String, minutes: Long) {
        reminderScheduler.scheduleReminder(TitanCrypto.newId("rem"), title, minutes)
        _statusBanner.value = "Reminder scheduled in $minutes min: $title"
    }

    fun addRoutine(name: String, trigger: String, stepsSummary: String) {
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

    fun saveProviderKey(spec: AiProviderSpec, apiKey: String) {
        viewModelScope.launch {
            vault.putSecret("api_key_${spec.id}", apiKey)
            prefsRepo.setActiveModel(spec.id, spec.defaultModel)
            _statusBanner.value = "${spec.displayName} key encrypted in Android Keystore."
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

    fun forgetMemory(id: String) {
        viewModelScope.launch { memoryRepo.forgetById(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch { memoryRepo.clearAll() }
    }

    fun decideApproval(id: String, approve: Boolean) {
        guard.decideApproval(id, approve, Origin.OWNER)
        refreshSecurityState()
    }

    fun verifyLedgerIntegrity(): String {
        val broken = guard.verifyChain()
        return if (broken == null) "Audit ledger hash chain is intact." else "WARNING: Chain mismatch detected at seq #$broken."
    }

    fun availableProviders(): List<AiProviderSpec> = ProviderRegistry.providers
}
