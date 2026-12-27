package com.example.data

import kotlinx.coroutines.flow.Flow

class JarvisRepository(
    private val db: JarvisDatabase,
    private val settingsStore: SettingsStore
) {
    val messages: Flow<List<ConversationMessageEntity>> = db.conversationDao().observeAll()
    val connectedApps: Flow<List<ConnectedAppEntity>> = db.connectedAppDao().observeAll()
    val tasks: Flow<List<JarvisTaskEntity>> = db.taskDao().observeTasks()
    val taskSteps: Flow<List<TaskStepEntity>> = db.taskDao().observeAllSteps()
    val privacyEvents: Flow<List<PrivacyEventEntity>> = db.privacyEventDao().observeRecent()
    val ultronArtifacts: Flow<List<UltronArtifactEntity>> = db.ultronArtifactDao().observeAll()
    val settings: Flow<JarvisSettings> = settingsStore.settingsFlow

    suspend fun seedDefaultConnectorsIfNeeded() {
        val defaults = listOf(
            ConnectedAppEntity(
                id = "alarms",
                displayName = "Clock & Alarms",
                category = "System",
                description = "Create alarms and timers through Android AlarmClock intents.",
                grantedScopes = "Set Alarm, Set Timer",
                isConnected = true,
                requiresApprovalForWrites = false,
                intentActionKey = "SET_ALARM"
            ),
            ConnectedAppEntity(
                id = "calendar",
                displayName = "Calendar",
                category = "Productivity",
                description = "Open your calendar schedule and review upcoming events.",
                grantedScopes = "Launch Calendar View",
                isConnected = true,
                requiresApprovalForWrites = false,
                intentActionKey = "OPEN_CALENDAR"
            ),
            ConnectedAppEntity(
                id = "maps",
                displayName = "Maps & Navigation",
                category = "Navigation",
                description = "Open directions or search nearby places using geo intents.",
                grantedScopes = "Open Maps Query",
                isConnected = true,
                requiresApprovalForWrites = false,
                intentActionKey = "OPEN_MAPS"
            ),
            ConnectedAppEntity(
                id = "camera",
                displayName = "Camera",
                category = "Hardware",
                description = "Launch the device camera without requesting background storage.",
                grantedScopes = "Launch Still Camera",
                isConnected = true,
                requiresApprovalForWrites = false,
                intentActionKey = "OPEN_CAMERA"
            ),
            ConnectedAppEntity(
                id = "browser",
                displayName = "Web Browser",
                category = "Search",
                description = "Open verified HTTPS links or web searches in your default browser.",
                grantedScopes = "Open HTTPS Links",
                isConnected = true,
                requiresApprovalForWrites = false,
                intentActionKey = "OPEN_BROWSER"
            ),
            ConnectedAppEntity(
                id = "phone",
                displayName = "Phone & Dialer",
                category = "Communication",
                description = "Pre-fill numbers in the dialer. Always requires explicit approval.",
                grantedScopes = "Prepare Dialer (No Auto-Call)",
                isConnected = false,
                requiresApprovalForWrites = true,
                intentActionKey = "DIAL_PHONE"
            ),
            ConnectedAppEntity(
                id = "messages",
                displayName = "Messages (SMS)",
                category = "Communication",
                description = "Draft text messages in your default SMS app. Approval gated.",
                grantedScopes = "Draft SMS Composer",
                isConnected = false,
                requiresApprovalForWrites = true,
                intentActionKey = "SEND_SMS"
            ),
            ConnectedAppEntity(
                id = "email",
                displayName = "Email Client",
                category = "Communication",
                description = "Open pre-addressed email drafts in your authorized mail app.",
                grantedScopes = "Draft Email Composer",
                isConnected = false,
                requiresApprovalForWrites = true,
                intentActionKey = "SEND_EMAIL"
            ),
            ConnectedAppEntity(
                id = "settings",
                displayName = "System Settings",
                category = "System",
                description = "Open Android Settings or Wi-Fi controls on your instruction.",
                grantedScopes = "Open Settings Screens",
                isConnected = true,
                requiresApprovalForWrites = true,
                intentActionKey = "OPEN_SETTINGS"
            )
        )
        db.connectedAppDao().insertAllIgnore(defaults)
    }

    suspend fun addMessage(
        role: MessageRole,
        text: String,
        actionStatus: ActionStatus = ActionStatus.NONE,
        actionDetail: String? = null,
        spokenOutputAllowed: Boolean = false
    ): Long {
        return db.conversationDao().insert(
            ConversationMessageEntity(
                role = role.name,
                text = text,
                actionStatus = actionStatus.name,
                actionDetail = actionDetail,
                spokenOutputAllowed = spokenOutputAllowed
            )
        )
    }

    suspend fun logPrivacyEvent(eventType: String, detail: String) {
        db.privacyEventDao().insert(PrivacyEventEntity(eventType = eventType, detail = detail))
    }

    suspend fun setConnectorEnabled(id: String, enabled: Boolean) {
        db.connectedAppDao().setConnected(id, enabled)
        logPrivacyEvent(
            eventType = if (enabled) "CONNECTOR_AUTH" else "CONNECTOR_REVOKED",
            detail = "Connector '$id' ${if (enabled) "authorized" else "revoked"} by user."
        )
    }

    suspend fun isConnectorAuthorized(id: String): Boolean {
        return db.connectedAppDao().getById(id)?.isConnected ?: false
    }

    suspend fun touchConnector(id: String) {
        db.connectedAppDao().touchLastUsed(id, System.currentTimeMillis())
    }

    suspend fun createTaskWithSteps(
        title: String,
        sourceCommand: String,
        steps: List<TaskStepDraft>,
        initialStatus: TaskStatus = TaskStatus.PENDING
    ): Long {
        val taskId = db.taskDao().insertTask(
            JarvisTaskEntity(
                title = title,
                sourceCommand = sourceCommand,
                status = initialStatus.name,
                summary = if (initialStatus == TaskStatus.AWAITING_APPROVAL) {
                    "Paused for user approval before sensitive action."
                } else {
                    "${steps.size} step${if (steps.size == 1) "" else "s"} queued."
                }
            )
        )
        val entities = steps.mapIndexed { idx, draft ->
            TaskStepEntity(
                taskId = taskId,
                stepIndex = idx,
                title = draft.title,
                actionType = draft.actionType,
                actionPayload = draft.actionPayload,
                isSensitive = draft.isSensitive,
                status = StepStatus.PENDING.name
            )
        }
        db.taskDao().insertSteps(entities)
        return taskId
    }

    suspend fun getTaskById(taskId: Long): JarvisTaskEntity? = db.taskDao().getTaskById(taskId)
    suspend fun getStepsForTask(taskId: Long): List<TaskStepEntity> = db.taskDao().getStepsForTask(taskId)

    suspend fun updateTaskStatus(taskId: Long, status: TaskStatus, summary: String) {
        db.taskDao().updateTaskStatus(taskId, status.name, summary)
    }

    suspend fun updateStepStatus(stepId: Long, status: StepStatus, resultNote: String) {
        db.taskDao().updateStepStatus(stepId, status.name, resultNote)
    }

    suspend fun cancelAllActiveTasksAndSteps() {
        db.taskDao().cancelAllActiveTasks()
        db.taskDao().cancelAllActiveSteps()
    }

    suspend fun clearConversationHistory() {
        db.conversationDao().clearAll()
        logPrivacyEvent("HISTORY_CLEARED", "Local conversation transcript wiped by user.")
    }

    suspend fun wipeAllLocalData() {
        db.conversationDao().clearAll()
        db.taskDao().clearAllSteps()
        db.taskDao().clearAllTasks()
        db.privacyEventDao().clearAll()
        db.ultronArtifactDao().clearAll()
        settingsStore.resetPrivacyCounters()
        logPrivacyEvent("DATA_WIPED", "All local records wiped. Silent Mode enforced.")
    }

    suspend fun saveUltronArtifact(artifact: UltronArtifactEntity): Long {
        return db.ultronArtifactDao().insert(artifact)
    }

    suspend fun deleteUltronArtifact(id: Long) {
        db.ultronArtifactDao().deleteById(id)
    }

    suspend fun setDefaultUserEmail(email: String) = settingsStore.setDefaultUserEmail(email)

    suspend fun recordStopOverride() = settingsStore.recordStopOverride()
    suspend fun recordTalkActivation() = settingsStore.recordTalkActivation()
    suspend fun setWakeWordEnabled(enabled: Boolean) = settingsStore.setWakeWordEnabled(enabled)
    suspend fun setBackgroundServiceEnabled(enabled: Boolean) = settingsStore.setBackgroundServiceEnabled(enabled)
    suspend fun setOfflineOnlySpeech(enabled: Boolean) = settingsStore.setOfflineOnlySpeech(enabled)
    suspend fun setBatterySaverMode(enabled: Boolean) = settingsStore.setBatterySaverMode(enabled)
    suspend fun setSpeechRate(rate: Float) = settingsStore.setSpeechRate(rate)
    suspend fun setSpeechPitch(pitch: Float) = settingsStore.setSpeechPitch(pitch)
}

data class TaskStepDraft(
    val title: String,
    val actionType: String,
    val actionPayload: String,
    val isSensitive: Boolean = false
)
