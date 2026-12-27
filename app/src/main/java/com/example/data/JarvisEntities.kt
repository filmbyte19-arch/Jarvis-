package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class VoiceMode {
    SILENT_MODE,
    WAKE_WORD_ONLY,
    ACTIVE_LISTENING,
    SPEAKING,
    THINKING
}

enum class MicActivityState(val label: String) {
    OFF("MIC OFF"),
    PERMISSION_REQUIRED("MIC PERMISSION NEEDED"),
    UNAVAILABLE("ON-DEVICE SPEECH UNAVAILABLE"),
    WAKE_WORD_ONLY("WAKE-WORD ONLY · \"TALK\""),
    ACTIVE_LISTENING("ACTIVE LISTENING"),
    SPEAKING("SPEAKING · SAY \"STOP\"")
}

enum class MessageRole {
    USER,
    JARVIS,
    SYSTEM
}

enum class ActionStatus {
    NONE,
    LAUNCHED,
    COMPLETED,
    AWAITING_APPROVAL,
    FAILED,
    CANCELLED,
    SILENT_BLOCKED,
    SAMPLE_AI
}

enum class TaskStatus {
    PENDING,
    AWAITING_APPROVAL,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class StepStatus {
    PENDING,
    AWAITING_APPROVAL,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,
    SKIPPED
}

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionStatus: String = ActionStatus.NONE.name,
    val actionDetail: String? = null,
    val spokenOutputAllowed: Boolean = false
)

@Entity(tableName = "connected_apps")
data class ConnectedAppEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val category: String,
    val description: String,
    val grantedScopes: String,
    val isConnected: Boolean,
    val requiresApprovalForWrites: Boolean,
    val intentActionKey: String,
    val lastUsedAt: Long? = null
)

@Entity(tableName = "jarvis_tasks")
data class JarvisTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceCommand: String,
    val status: String = TaskStatus.PENDING.name,
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_steps")
data class TaskStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val stepIndex: Int,
    val title: String,
    val actionType: String,
    val actionPayload: String,
    val isSensitive: Boolean,
    val status: String = StepStatus.PENDING.name,
    val resultNote: String = ""
)

@Entity(tableName = "privacy_events")
data class PrivacyEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ActivePersona {
    JARVIS,
    ULTRON
}

enum class UltronWorkType(val label: String) {
    DEEP_RESEARCH("Deep Research"),
    DATA_ANALYSIS("Data Analysis"),
    CODE_GEN("Code Lab"),
    EMAIL_DRAFT("Email Draft"),
    APP_DOWNLOAD("Play Store")
}

@Entity(tableName = "ultron_artifacts")
data class UltronArtifactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workType: String,
    val title: String,
    val prompt: String,
    val content: String,
    val emailSubject: String = "",
    val emailRecipient: String = "",
    val preferredEmailApp: String = "",
    val referenceUrlsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
