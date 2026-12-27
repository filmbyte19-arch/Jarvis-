package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.JarvisAppContainer
import com.example.data.ActionStatus
import com.example.data.ActivePersona
import com.example.data.ConnectedAppEntity
import com.example.data.ConversationMessageEntity
import com.example.data.JarvisSettings
import com.example.data.JarvisTaskEntity
import com.example.data.MessageRole
import com.example.data.PrivacyEventEntity
import com.example.data.TaskStatus
import com.example.data.TaskStepDraft
import com.example.data.TaskStepEntity
import com.example.data.UltronArtifactEntity
import com.example.data.UltronWorkType
import com.example.data.VoiceMode
import com.example.platform.AiResult
import com.example.platform.AppActionResult
import com.example.platform.InstalledAppItem
import com.example.platform.PendingPermissionPrompt
import com.example.platform.StepExecutionOutcome
import com.example.platform.UltronResult
import com.example.voice.JarvisWakeWordService
import com.example.voice.SilenceState
import com.example.voice.VoiceTelemetry
import com.example.voice.VoiceTrigger
import com.example.voice.WakeWordDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class JarvisUiState(
    val activePersona: ActivePersona = ActivePersona.JARVIS,
    val silenceState: SilenceState = SilenceState(),
    val voiceTelemetry: VoiceTelemetry = VoiceTelemetry(),
    val voiceMode: VoiceMode = VoiceMode.SILENT_MODE,
    val settings: JarvisSettings = JarvisSettings(),
    val messages: List<ConversationMessageEntity> = emptyList(),
    val connectedApps: List<ConnectedAppEntity> = emptyList(),
    val connectorAvailability: Map<String, Boolean> = emptyMap(),
    val installedApps: List<InstalledAppItem> = emptyList(),
    val availableEmailApps: List<InstalledAppItem> = emptyList(),
    val tasks: List<JarvisTaskEntity> = emptyList(),
    val taskSteps: List<TaskStepEntity> = emptyList(),
    val privacyEvents: List<PrivacyEventEntity> = emptyList(),
    val ultronArtifacts: List<UltronArtifactEntity> = emptyList(),
    val isThinking: Boolean = false,
    val isUltronBusy: Boolean = false,
    val lastAiError: String? = null,
    val lastUltronError: String? = null,
    val pendingPermissionPrompt: PendingPermissionPrompt? = null,
    val showClearHistoryDialog: Boolean = false,
    val showWipeAllDialog: Boolean = false,
    val snackbarMessage: String? = null
)

class JarvisViewModel(
    private val appContext: Context,
    private val container: JarvisAppContainer
) : ViewModel() {

    private val repository = container.repository
    private val silenceController = container.silenceController
    private val voiceEngine = container.voiceEngine
    private val appControlManager = container.appControlManager
    private val aiRepository = container.aiRepository
    private val taskEngine = container.taskEngine

    private val _uiState = MutableStateFlow(JarvisUiState())
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    @Volatile
    private var activeAiJob: Job? = null

    @Volatile
    private var activeTaskJob: Job? = null

    @Volatile
    private var activeUltronJob: Job? = null

    private val jobAbortHook: () -> Unit = {
        activeAiJob?.cancel(CancellationException("Cancelled by Strict Silence Override"))
        activeTaskJob?.cancel(CancellationException("Cancelled by Strict Silence Override"))
        activeUltronJob?.cancel(CancellationException("Cancelled by Strict Silence Override"))
        activeAiJob = null
        activeTaskJob = null
        activeUltronJob = null
        _uiState.update {
            it.copy(
                isThinking = false,
                isUltronBusy = false,
                pendingPermissionPrompt = null,
                voiceMode = VoiceMode.SILENT_MODE
            )
        }
    }

    init {
        silenceController.registerAbortHook(jobAbortHook)

        container.onVoiceStopCallback = { phrase ->
            triggerMasterStop("Voice command: \"$phrase\"")
        }
        container.onVoiceWakeCallback = { remainder ->
            activateTalkMode(source = "Wake word \"Talk\"", followUpCommand = remainder)
        }
        container.onVoiceCommandCallback = { transcript ->
            submitCommand(transcript, fromVoice = true)
        }
        container.onVoiceSendUltronCallback = { remainder ->
            activateUltron(source = "Voice: \"Hey Jarvis send Ultron\"", followUpCommand = remainder)
        }
        container.onVoiceReturnJarvisCallback = {
            returnToJarvis()
        }

        viewModelScope.launch {
            repository.seedDefaultConnectorsIfNeeded()
            refreshInstalledApps()
        }

        observeStreams()
    }

    private fun observeStreams() {
        viewModelScope.launch {
            combine(
                silenceController.state,
                voiceEngine.telemetry,
                repository.settings
            ) { silence, telemetry, settings ->
                Triple(silence, telemetry, settings)
            }.collect { (silence, telemetry, settings) ->
                silenceController.applyPersistedSilentMode(
                    persistedSilent = settings.isSilentMode,
                    storedOverrides = settings.totalStopOverrides
                )
                voiceEngine.updatePreferences(
                    wakeWordEnabled = settings.wakeWordEnabled,
                    offlineOnlySpeech = settings.offlineOnlySpeech,
                    batterySaverMode = settings.batterySaverMode,
                    speechRate = settings.speechRate,
                    speechPitch = settings.speechPitch
                )
                _uiState.update { current ->
                    val resolvedMode = when {
                        silence.isSilentMode -> VoiceMode.SILENT_MODE
                        current.isThinking || current.isUltronBusy -> VoiceMode.THINKING
                        telemetry.isSpeaking -> VoiceMode.SPEAKING
                        else -> VoiceMode.ACTIVE_LISTENING
                    }
                    current.copy(
                        silenceState = silence,
                        voiceTelemetry = telemetry,
                        settings = settings,
                        voiceMode = resolvedMode
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.messages.collect { list ->
                _uiState.update { it.copy(messages = list) }
            }
        }
        viewModelScope.launch {
            repository.connectedApps.collect { list ->
                val availability = withContext(Dispatchers.IO) {
                    list.associate { it.id to appControlManager.canHandleActionKey(it.intentActionKey) }
                }
                _uiState.update {
                    it.copy(
                        connectedApps = list,
                        connectorAvailability = availability
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.tasks.collect { list ->
                _uiState.update { it.copy(tasks = list) }
            }
        }
        viewModelScope.launch {
            repository.taskSteps.collect { list ->
                _uiState.update { it.copy(taskSteps = list) }
            }
        }
        viewModelScope.launch {
            repository.privacyEvents.collect { list ->
                _uiState.update { it.copy(privacyEvents = list) }
            }
        }
        viewModelScope.launch {
            repository.ultronArtifacts.collect { list ->
                _uiState.update { it.copy(ultronArtifacts = list) }
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) {
            voiceEngine.startWakeWordMonitoringIfPermitted()
            if (_uiState.value.settings.backgroundServiceEnabled) {
                runCatching { JarvisWakeWordService.start(appContext) }
            }
            showSnackbar("On-device microphone active in minimal mode.")
        } else {
            showSnackbar("Microphone denied. You can still type commands and use Talk/Stop controls.")
        }
    }

    fun startMonitoringIfPermitted() {
        voiceEngine.startWakeWordMonitoringIfPermitted()
    }

    fun ensureListeningOnResume() {
        if (_uiState.value.settings.wakeWordEnabled && voiceEngine.hasMicPermission()) {
            voiceEngine.startWakeWordMonitoringIfPermitted()
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = appControlManager.queryLaunchableApps()
            val emailApps = appControlManager.queryEmailApps()
            _uiState.update {
                it.copy(
                    installedApps = apps,
                    availableEmailApps = emailApps
                )
            }
        }
    }

    /**
     * MASTER OVERRIDE: Immediately halts BOTH Jarvis & Ultron speech,
     * cancels all active AI/Ultron/task jobs, persists Silent Mode.
     */
    fun triggerMasterStop(reason: String = "Master Stop Button") {
        silenceController.triggerStopOverride(reason)
        viewModelScope.launch {
            repository.recordStopOverride()
            repository.cancelAllActiveTasksAndSteps()
            repository.logPrivacyEvent("STRICT_SILENCE", "Silent Mode forced ($reason). Jarvis & Ultron halted.")
            repository.addMessage(
                role = MessageRole.SYSTEM,
                text = "Strict Silence Mode engaged ($reason). Speech halted and active Jarvis/Ultron tasks cancelled. Say \"Talk\" to resume voice.",
                actionStatus = ActionStatus.CANCELLED,
                spokenOutputAllowed = false
            )
        }
        showSnackbar("Silent Mode locked. Say \"Talk\" to speak again.")
    }

    fun activateTalkMode(source: String = "Talk button", followUpCommand: String = "") {
        val sessionEpoch = silenceController.activateTalkMode(source)
        _uiState.update { it.copy(lastAiError = null, voiceMode = VoiceMode.ACTIVE_LISTENING) }

        if (followUpCommand.isNotBlank()) {
            submitCommand(followUpCommand, fromVoice = true, preallocatedEpoch = sessionEpoch)
            viewModelScope.launch {
                repository.recordTalkActivation()
                repository.logPrivacyEvent("TALK_WAKE", "Voice activated via $source.")
            }
        } else {
            val isUltron = _uiState.value.activePersona == ActivePersona.ULTRON
            val greeting = if (isUltron) "Ultron listening." else "Yes?"
            // Speak immediately without waiting for Room/DataStore disk writes
            val spoken = voiceEngine.speakIfAllowed(greeting, sessionEpoch)
            if (!spoken && voiceEngine.hasMicPermission()) {
                voiceEngine.beginActiveCommandListen()
            }
            viewModelScope.launch {
                repository.recordTalkActivation()
                repository.logPrivacyEvent("TALK_WAKE", "Voice activated via $source.")
                repository.addMessage(
                    role = MessageRole.JARVIS,
                    text = greeting,
                    actionStatus = ActionStatus.NONE,
                    spokenOutputAllowed = true
                )
            }
        }
    }

    /**
     * Activates Ultron specialist mode via "Hey Jarvis send Ultron" or UI trigger.
     * Note: Saying "Stop" at any time immediately silences Ultron and cancels its jobs.
     */
    fun activateUltron(source: String = "Manual deploy", followUpCommand: String = "") {
        val sessionEpoch = silenceController.activateTalkMode(source)
        _uiState.update {
            it.copy(
                activePersona = ActivePersona.ULTRON,
                lastAiError = null,
                lastUltronError = null,
                voiceMode = VoiceMode.ACTIVE_LISTENING
            )
        }
        val intro = "Ultron online."
        val logIntro = "Ultron deployed. Ready for deep research, data analysis, code generation, emails, and Play Store installs."
        if (followUpCommand.isNotBlank()) {
            submitCommand(followUpCommand, fromVoice = true, preallocatedEpoch = sessionEpoch)
        } else {
            val spoken = voiceEngine.speakIfAllowed(intro, sessionEpoch)
            if (!spoken && voiceEngine.hasMicPermission()) {
                voiceEngine.beginActiveCommandListen()
            }
        }
        viewModelScope.launch {
            repository.recordTalkActivation()
            repository.logPrivacyEvent("ULTRON_DEPLOYED", "Ultron activated via $source.")
            repository.addMessage(
                role = MessageRole.JARVIS,
                text = logIntro,
                actionStatus = ActionStatus.NONE,
                actionDetail = "ULTRON ACTIVE",
                spokenOutputAllowed = true
            )
        }
        showSnackbar("Ultron deployed. Say \"Stop\" anytime to silence.")
    }

    fun returnToJarvis() {
        _uiState.update {
            it.copy(
                activePersona = ActivePersona.JARVIS,
                lastUltronError = null
            )
        }
        viewModelScope.launch {
            repository.logPrivacyEvent("JARVIS_RESTORED", "Switched back to Jarvis primary assistant.")
            val msg = "Jarvis back online."
            val allowSpeak = !silenceController.isSilentMode
            repository.addMessage(
                role = MessageRole.JARVIS,
                text = msg,
                actionStatus = ActionStatus.NONE,
                actionDetail = "JARVIS ACTIVE",
                spokenOutputAllowed = allowSpeak
            )
            if (allowSpeak) {
                val spoken = voiceEngine.speakIfAllowed(msg, silenceController.currentEpoch())
                if (!spoken && voiceEngine.hasMicPermission()) {
                    voiceEngine.beginActiveCommandListen()
                }
            }
        }
        showSnackbar("Switched back to Jarvis.")
    }

    fun submitCommand(
        rawCommand: String,
        fromVoice: Boolean = false,
        preallocatedEpoch: Long? = null
    ) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return

        when (WakeWordDetector.classify(command, allowPartialWake = false)) {
            VoiceTrigger.STOP_OVERRIDE -> {
                triggerMasterStop(if (fromVoice) "Voice command \"Stop\"" else "Command \"Stop\"")
                return
            }
            VoiceTrigger.SEND_ULTRON -> {
                val remainder = WakeWordDetector.stripUltronActivation(command)
                activateUltron(
                    source = if (fromVoice) "Voice: \"Hey Jarvis send Ultron\"" else "Command: \"Hey Jarvis send Ultron\"",
                    followUpCommand = remainder
                )
                return
            }
            VoiceTrigger.RETURN_JARVIS -> {
                returnToJarvis()
                return
            }
            VoiceTrigger.TALK_WAKE -> {
                val remainder = WakeWordDetector.stripLeadingWakeWord(command)
                activateTalkMode(
                    source = if (fromVoice) "Wake word \"Talk\"" else "Command \"Talk\"",
                    followUpCommand = remainder
                )
                return
            }
            VoiceTrigger.NONE -> {
                executeUserCommand(command, preallocatedEpoch)
            }
        }
    }

    private fun executeUserCommand(command: String, preallocatedEpoch: Long?) {
        val isSilentAtStart = silenceController.isSilentMode
        val activeEpoch = preallocatedEpoch ?: silenceController.currentEpoch()

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isThinking = true,
                    lastAiError = null,
                    voiceMode = if (isSilentAtStart) VoiceMode.SILENT_MODE else VoiceMode.THINKING
                )
            }

            val recentHistory = _uiState.value.messages.takeLast(4).map { it.role to it.text }
            val authorizedConnectors = _uiState.value.connectedApps
                .filter { it.isConnected }
                .map { it.id }

            // Persist user message concurrently so Gemini call starts immediately
            launch {
                repository.addMessage(
                    role = MessageRole.USER,
                    text = command,
                    actionStatus = ActionStatus.NONE
                )
            }

            val aiResult = aiRepository.planCommand(
                userCommand = command,
                recentHistory = recentHistory,
                connectedAppIds = authorizedConnectors,
                activePersona = _uiState.value.activePersona,
                defaultUserEmail = _uiState.value.settings.defaultUserEmail,
                isEpochStillValid = {
                    isSilentAtStart || silenceController.isEpochValid(activeEpoch)
                }
            )

            _uiState.update { it.copy(isThinking = false) }

            when (aiResult) {
                is AiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            lastAiError = aiResult.message,
                            voiceMode = if (silenceController.isSilentMode) VoiceMode.SILENT_MODE else VoiceMode.ACTIVE_LISTENING
                        )
                    }
                    repository.addMessage(
                        role = MessageRole.SYSTEM,
                        text = "AI error: ${aiResult.message}",
                        actionStatus = ActionStatus.FAILED,
                        spokenOutputAllowed = false
                    )
                }

                is AiResult.Success -> {
                    if (!isSilentAtStart && !silenceController.isEpochValid(activeEpoch)) {
                        return@launch
                    }

                    val plan = aiResult.plan
                    val allowVoiceNow = !silenceController.isSilentMode && silenceController.isEpochValid(activeEpoch)

                    // Check if Gemini delegated specialist work directly to Ultron
                    val ultronStep = plan.steps.firstOrNull {
                        it.actionType in setOf("ULTRON_RESEARCH", "ULTRON_ANALYZE", "ULTRON_CODE")
                    }
                    if (ultronStep != null) {
                        val workType = when (ultronStep.actionType) {
                            "ULTRON_RESEARCH" -> UltronWorkType.DEEP_RESEARCH
                            "ULTRON_ANALYZE" -> UltronWorkType.DATA_ANALYSIS
                            else -> UltronWorkType.CODE_GEN
                        }
                        _uiState.update { it.copy(activePersona = ActivePersona.ULTRON) }
                        if (allowVoiceNow) voiceEngine.speakIfAllowed(plan.reply, activeEpoch)
                        runUltronWork(
                            workType = workType,
                            prompt = ultronStep.actionPayload.ifBlank { command },
                            recipientEmail = _uiState.value.settings.defaultUserEmail,
                            preferredEmailApp = ""
                        )
                        repository.addMessage(
                            role = MessageRole.JARVIS,
                            text = plan.reply,
                            actionStatus = ActionStatus.NONE,
                            actionDetail = "ULTRON · ${workType.label}",
                            spokenOutputAllowed = allowVoiceNow
                        )
                        return@launch
                    }

                    if (plan.steps.isNotEmpty()) {
                        val taskTitle = plan.taskTitle.ifBlank { command.take(36) }
                        val taskId = repository.createTaskWithSteps(
                            title = taskTitle,
                            sourceCommand = command,
                            steps = plan.steps
                        )
                        val outcome = taskEngine.runTask(
                            taskId = taskId,
                            sessionEpoch = if (isSilentAtStart) null else activeEpoch
                        )
                        handleTaskOutcome(plan.reply, outcome, allowVoiceNow, activeEpoch)
                    } else {
                        val status = if (isSilentAtStart) ActionStatus.SILENT_BLOCKED else ActionStatus.NONE
                        val detail = if (isSilentAtStart) "Silent Mode active — voice output suppressed" else _uiState.value.activePersona.name
                        if (allowVoiceNow) voiceEngine.speakIfAllowed(plan.reply, activeEpoch)
                        if (isSilentAtStart) silenceController.recordBlockedUnsolicitedSpeech()
                        repository.addMessage(
                            role = MessageRole.JARVIS,
                            text = plan.reply,
                            actionStatus = status,
                            actionDetail = detail,
                            spokenOutputAllowed = allowVoiceNow
                        )
                    }
                }
            }
        }
    }

    fun runUltronWork(
        workType: UltronWorkType,
        prompt: String,
        recipientEmail: String,
        preferredEmailApp: String
    ) {
        val cleanedPrompt = prompt.trim()
        if (cleanedPrompt.isEmpty()) return

        if (workType == UltronWorkType.APP_DOWNLOAD) {
            viewModelScope.launch {
                val res = appControlManager.openPlayStoreForApp(cleanedPrompt)
                recordDirectAppResult(res)
                repository.saveUltronArtifact(
                    UltronArtifactEntity(
                        workType = workType.name,
                        title = "Play Store: $cleanedPrompt",
                        prompt = cleanedPrompt,
                        content = when (res) {
                            is AppActionResult.Success -> res.message
                            is AppActionResult.Failed -> "Failed: ${res.reason}"
                        },
                        emailSubject = "Android App Link: $cleanedPrompt",
                        emailRecipient = recipientEmail.trim(),
                        preferredEmailApp = preferredEmailApp.trim()
                    )
                )
            }
            return
        }

        val isSilentAtStart = silenceController.isSilentMode
        val activeEpoch = silenceController.currentEpoch()
        activeUltronJob?.cancel()
        activeUltronJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUltronBusy = true,
                    lastUltronError = null,
                    activePersona = ActivePersona.ULTRON
                )
            }

            val result = aiRepository.runUltronWork(
                workType = workType,
                prompt = cleanedPrompt,
                recipientEmail = recipientEmail.trim(),
                preferredEmailApp = preferredEmailApp.trim(),
                isEpochStillValid = {
                    isSilentAtStart || silenceController.isEpochValid(activeEpoch)
                }
            )

            _uiState.update { it.copy(isUltronBusy = false) }

            when (result) {
                is UltronResult.Error -> {
                    _uiState.update { it.copy(lastUltronError = result.message) }
                    showSnackbar(result.message)
                }
                is UltronResult.Success -> {
                    val out = result.output
                    repository.saveUltronArtifact(
                        UltronArtifactEntity(
                            workType = out.workType.name,
                            title = out.title,
                            prompt = cleanedPrompt,
                            content = out.content,
                            emailSubject = out.emailSubject,
                            emailRecipient = recipientEmail.trim(),
                            preferredEmailApp = preferredEmailApp.trim(),
                            referenceUrlsCsv = out.referenceUrls.joinToString("\n")
                        )
                    )
                    repository.addMessage(
                        role = MessageRole.JARVIS,
                        text = "Ultron completed ${out.workType.label}: ${out.title}. Saved to Ultron Vault.",
                        actionStatus = ActionStatus.COMPLETED,
                        actionDetail = "ULTRON ARTIFACT",
                        spokenOutputAllowed = false
                    )
                    showSnackbar("Ultron saved: ${out.title}")
                }
            }
        }
    }

    fun emailUltronArtifact(
        artifact: UltronArtifactEntity,
        overrideRecipient: String,
        preferredEmailApp: String
    ) {
        val targetRecipient = overrideRecipient.trim()
            .ifBlank { artifact.emailRecipient }
            .ifBlank { _uiState.value.settings.defaultUserEmail }
        val appName = preferredEmailApp.trim().ifBlank { artifact.preferredEmailApp }
        val subject = artifact.emailSubject.ifBlank { "Ultron: ${artifact.title}" }
        val refs = artifact.referenceUrlsCsv.takeIf { it.isNotBlank() }?.let { "\n\nReferences:\n$it" }.orEmpty()
        val body = artifact.content + refs

        viewModelScope.launch {
            val payload = "$targetRecipient|$subject|$body|$appName"
            val taskId = repository.createTaskWithSteps(
                title = "Email: ${artifact.title}",
                sourceCommand = "Ultron email draft via ${appName.ifBlank { "default client" }}",
                steps = listOf(
                    TaskStepDraft(
                        title = "Open ${appName.ifBlank { "Email App" }} draft",
                        actionType = "SEND_EMAIL",
                        actionPayload = payload,
                        isSensitive = true
                    )
                )
            )
            val outcome = taskEngine.runTask(taskId = taskId, sessionEpoch = null)
            handleTaskOutcome("Prepared email draft.", outcome, allowVoiceNow = false, sessionEpoch = silenceController.currentEpoch())
        }
    }

    fun openReferenceUrl(url: String) {
        viewModelScope.launch {
            val result = appControlManager.openBrowser(url)
            recordDirectAppResult(result)
        }
    }

    fun deleteUltronArtifact(id: Long) {
        viewModelScope.launch {
            repository.deleteUltronArtifact(id)
            showSnackbar("Artifact removed.")
        }
    }

    fun saveDefaultUserEmail(email: String) {
        viewModelScope.launch {
            repository.setDefaultUserEmail(email)
            showSnackbar("Default recipient email saved.")
        }
    }

    private suspend fun handleTaskOutcome(
        aiReply: String,
        outcome: StepExecutionOutcome,
        allowVoiceNow: Boolean,
        sessionEpoch: Long
    ) {
        when (outcome) {
            is StepExecutionOutcome.Completed -> {
                val combined = "$aiReply\n${outcome.summary}".trim()
                if (allowVoiceNow) voiceEngine.speakIfAllowed(combined, sessionEpoch)
                repository.addMessage(
                    role = MessageRole.JARVIS,
                    text = combined,
                    actionStatus = ActionStatus.COMPLETED,
                    actionDetail = "Verified execution",
                    spokenOutputAllowed = allowVoiceNow
                )
            }

            is StepExecutionOutcome.Failed -> {
                val honestMsg = "Action failed: ${outcome.reason}"
                if (allowVoiceNow) voiceEngine.speakIfAllowed(honestMsg, sessionEpoch)
                repository.addMessage(
                    role = MessageRole.JARVIS,
                    text = honestMsg,
                    actionStatus = ActionStatus.FAILED,
                    actionDetail = "Not executed",
                    spokenOutputAllowed = allowVoiceNow
                )
            }

            is StepExecutionOutcome.NeedsApproval -> {
                _uiState.update { it.copy(pendingPermissionPrompt = outcome.prompt) }
                val promptText = "Permission needed before \"${outcome.prompt.stepTitle}\". Review and approve or deny."
                if (allowVoiceNow) voiceEngine.speakIfAllowed(promptText, sessionEpoch)
                repository.addMessage(
                    role = MessageRole.JARVIS,
                    text = promptText,
                    actionStatus = ActionStatus.AWAITING_APPROVAL,
                    actionDetail = outcome.prompt.actionType,
                    spokenOutputAllowed = allowVoiceNow
                )
            }

            is StepExecutionOutcome.Cancelled -> {
                repository.addMessage(
                    role = MessageRole.SYSTEM,
                    text = outcome.reason,
                    actionStatus = ActionStatus.CANCELLED,
                    spokenOutputAllowed = false
                )
            }
        }
    }

    fun approvePendingPermission() {
        val prompt = _uiState.value.pendingPermissionPrompt ?: return
        _uiState.update { it.copy(pendingPermissionPrompt = null) }
        val allowVoiceNow = !silenceController.isSilentMode
        val epoch = silenceController.currentEpoch()

        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            repository.logPrivacyEvent("ACTION_APPROVED", "User approved sensitive step: ${prompt.stepTitle}")
            val outcome = taskEngine.runTask(
                taskId = prompt.taskId,
                sessionEpoch = if (allowVoiceNow) epoch else null,
                allowSensitiveApprovalBypassForStepId = prompt.stepId
            )
            handleTaskOutcome("Approved.", outcome, allowVoiceNow, epoch)
        }
    }

    fun denyPendingPermission() {
        val prompt = _uiState.value.pendingPermissionPrompt ?: return
        _uiState.update { it.copy(pendingPermissionPrompt = null) }
        viewModelScope.launch {
            taskEngine.denyPendingStep(prompt.taskId, prompt.stepId)
            repository.addMessage(
                role = MessageRole.SYSTEM,
                text = "Denied sensitive action \"${prompt.stepTitle}\". Task cancelled.",
                actionStatus = ActionStatus.CANCELLED,
                spokenOutputAllowed = false
            )
        }
    }

    fun launchInstalledApp(app: InstalledAppItem) {
        viewModelScope.launch {
            val result = appControlManager.launchAppByPackage(app.packageName, app.label)
            recordDirectAppResult(result)
        }
    }

    fun runQuickDeviceAction(actionType: String, label: String, payload: String = "") {
        viewModelScope.launch {
            val taskId = repository.createTaskWithSteps(
                title = label,
                sourceCommand = "Quick action: $label",
                steps = listOf(
                    TaskStepDraft(
                        title = label,
                        actionType = actionType,
                        actionPayload = payload,
                        isSensitive = actionType in setOf("DIAL_PHONE", "SEND_SMS", "SEND_EMAIL", "OPEN_SETTINGS", "OPEN_WIFI_SETTINGS")
                    )
                )
            )
            val outcome = taskEngine.runTask(taskId = taskId, sessionEpoch = null)
            handleTaskOutcome(label, outcome, allowVoiceNow = false, sessionEpoch = silenceController.currentEpoch())
        }
    }

    fun createManualTask(title: String, actionType: String, payload: String, isSensitive: Boolean) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val taskId = repository.createTaskWithSteps(
                title = title.trim(),
                sourceCommand = "Created manually",
                steps = listOf(
                    TaskStepDraft(
                        title = title.trim(),
                        actionType = actionType,
                        actionPayload = payload.trim(),
                        isSensitive = isSensitive
                    )
                )
            )
            showSnackbar("Task queued.")
            val outcome = taskEngine.runTask(taskId = taskId, sessionEpoch = null)
            handleTaskOutcome(title.trim(), outcome, allowVoiceNow = false, sessionEpoch = silenceController.currentEpoch())
        }
    }

    fun cancelTask(taskId: Long) {
        viewModelScope.launch {
            repository.updateTaskStatus(taskId, TaskStatus.CANCELLED, "Cancelled by user.")
            showSnackbar("Task cancelled.")
        }
    }

    private suspend fun recordDirectAppResult(result: AppActionResult) {
        when (result) {
            is AppActionResult.Success -> {
                repository.addMessage(
                    role = MessageRole.JARVIS,
                    text = result.message,
                    actionStatus = ActionStatus.LAUNCHED,
                    actionDetail = result.targetLabel,
                    spokenOutputAllowed = false
                )
                showSnackbar(result.message)
            }
            is AppActionResult.Failed -> {
                repository.addMessage(
                    role = MessageRole.SYSTEM,
                    text = "Launch failed: ${result.reason}",
                    actionStatus = ActionStatus.FAILED,
                    actionDetail = result.targetLabel,
                    spokenOutputAllowed = false
                )
                showSnackbar(result.reason)
            }
        }
    }

    fun toggleConnector(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setConnectorEnabled(id, enabled)
            showSnackbar(if (enabled) "Integration authorized." else "Integration revoked.")
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWakeWordEnabled(enabled)
            if (enabled) {
                voiceEngine.startWakeWordMonitoringIfPermitted()
            } else {
                voiceEngine.stopListeningLoop()
                if (_uiState.value.settings.backgroundServiceEnabled) {
                    repository.setBackgroundServiceEnabled(false)
                    runCatching { JarvisWakeWordService.stop(appContext) }
                }
            }
        }
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBackgroundServiceEnabled(enabled)
            if (enabled) {
                if (voiceEngine.hasMicPermission()) {
                    runCatching { JarvisWakeWordService.start(appContext) }
                    showSnackbar("Background wake-word monitor enabled.")
                } else {
                    showSnackbar("Grant microphone permission to run background monitor.")
                }
            } else {
                runCatching { JarvisWakeWordService.stop(appContext) }
                showSnackbar("Background monitor stopped.")
            }
        }
    }

    fun setOfflineOnlySpeech(enabled: Boolean) {
        viewModelScope.launch { repository.setOfflineOnlySpeech(enabled) }
    }

    fun setBatterySaverMode(enabled: Boolean) {
        viewModelScope.launch { repository.setBatterySaverMode(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { repository.setSpeechRate(rate) }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch { repository.setSpeechPitch(pitch) }
    }

    fun requestClearHistory() {
        _uiState.update { it.copy(showClearHistoryDialog = true) }
    }

    fun dismissClearHistory() {
        _uiState.update { it.copy(showClearHistoryDialog = false) }
    }

    fun confirmClearHistory() {
        _uiState.update { it.copy(showClearHistoryDialog = false) }
        viewModelScope.launch {
            repository.clearConversationHistory()
            showSnackbar("Conversation history cleared.")
        }
    }

    fun requestWipeAllData() {
        _uiState.update { it.copy(showWipeAllDialog = true) }
    }

    fun dismissWipeAllData() {
        _uiState.update { it.copy(showWipeAllDialog = false) }
    }

    fun confirmWipeAllData() {
        _uiState.update { it.copy(showWipeAllDialog = false) }
        triggerMasterStop("Privacy Data Wipe")
        viewModelScope.launch {
            repository.wipeAllLocalData()
            showSnackbar("All local data wiped. Silent Mode active.")
        }
    }

    fun simulateUnsolicitedNotificationTest() {
        val blocked = !silenceController.isEpochValid(-1L)
        if (blocked && silenceController.isSilentMode) {
            silenceController.recordBlockedUnsolicitedSpeech()
            viewModelScope.launch {
                repository.logPrivacyEvent("UNSOLICITED_BLOCKED", "Blocked test announcement while in Silent Mode.")
                repository.addMessage(
                    role = MessageRole.SYSTEM,
                    text = "Blocked unsolicited voice notification — Strict Silence Mode holds priority.",
                    actionStatus = ActionStatus.SILENT_BLOCKED,
                    spokenOutputAllowed = false
                )
            }
            showSnackbar("Unsolicited speech blocked by Strict Silence Mode.")
        } else {
            showSnackbar("Engage Stop first to verify Silent Mode blocks unsolicited speech.")
        }
    }

    fun dismissAiError() {
        _uiState.update { it.copy(lastAiError = null) }
    }

    fun dismissUltronError() {
        _uiState.update { it.copy(lastUltronError = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    override fun onCleared() {
        silenceController.unregisterAbortHook(jobAbortHook)
        activeAiJob?.cancel()
        activeTaskJob?.cancel()
        activeUltronJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val container: JarvisAppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return JarvisViewModel(appContext.applicationContext, container) as T
        }
    }
}
