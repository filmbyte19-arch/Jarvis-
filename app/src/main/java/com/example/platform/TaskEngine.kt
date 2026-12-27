package com.example.platform

import com.example.data.JarvisRepository
import com.example.data.StepStatus
import com.example.data.TaskStatus
import com.example.data.TaskStepEntity
import com.example.voice.SilenceController

data class PendingPermissionPrompt(
    val taskId: Long,
    val stepId: Long,
    val taskTitle: String,
    val stepTitle: String,
    val actionType: String,
    val actionPayload: String,
    val reason: String
)

sealed interface StepExecutionOutcome {
    data class Completed(val summary: String) : StepExecutionOutcome
    data class Failed(val reason: String) : StepExecutionOutcome
    data class NeedsApproval(val prompt: PendingPermissionPrompt) : StepExecutionOutcome
    data class Cancelled(val reason: String) : StepExecutionOutcome
}

class TaskEngine(
    private val repository: JarvisRepository,
    private val appControlManager: AppControlManager,
    private val silenceController: SilenceController
) {

    suspend fun runTask(
        taskId: Long,
        sessionEpoch: Long?,
        allowSensitiveApprovalBypassForStepId: Long? = null
    ): StepExecutionOutcome {
        val task = repository.getTaskById(taskId)
            ?: return StepExecutionOutcome.Failed("Task #$taskId could not be found.")

        val steps = repository.getStepsForTask(taskId)
        if (steps.isEmpty()) {
            repository.updateTaskStatus(taskId, TaskStatus.COMPLETED, "No device actions needed.")
            return StepExecutionOutcome.Completed("Task completed with no pending actions.")
        }

        repository.updateTaskStatus(taskId, TaskStatus.RUNNING, "Executing task steps…")
        val completedSummaries = mutableListOf<String>()

        for (step in steps) {
            // Strict Silence check: if "Stop" fired during a voice-initiated task, abort immediately.
            if (sessionEpoch != null && !silenceController.isEpochValid(sessionEpoch)) {
                repository.updateStepStatus(step.id, StepStatus.CANCELLED, "Aborted by Strict Silence Override.")
                repository.updateTaskStatus(taskId, TaskStatus.CANCELLED, "Cancelled immediately by Strict Silence Override (\"Stop\").")
                return StepExecutionOutcome.Cancelled("Task aborted by Strict Silence Override.")
            }

            if (step.status == StepStatus.COMPLETED.name || step.status == StepStatus.SKIPPED.name) {
                if (step.resultNote.isNotBlank()) completedSummaries.add(step.resultNote)
                continue
            }

            // Sensitive action permission gate
            if (step.isSensitive && step.id != allowSensitiveApprovalBypassForStepId) {
                val prompt = PendingPermissionPrompt(
                    taskId = taskId,
                    stepId = step.id,
                    taskTitle = task.title,
                    stepTitle = step.title,
                    actionType = step.actionType,
                    actionPayload = step.actionPayload,
                    reason = buildSensitivityReason(step)
                )
                repository.updateStepStatus(step.id, StepStatus.AWAITING_APPROVAL, "Waiting for explicit user approval.")
                repository.updateTaskStatus(taskId, TaskStatus.AWAITING_APPROVAL, "Approval required: ${step.title}")
                return StepExecutionOutcome.NeedsApproval(prompt)
            }

            // Authorization check against connected app toggles
            val requiredConnectorId = mapActionToConnectorId(step.actionType)
            if (requiredConnectorId != null && !repository.isConnectorAuthorized(requiredConnectorId)) {
                val msg = "Blocked: \"$requiredConnectorId\" connector is not authorized in Apps Hub."
                repository.updateStepStatus(step.id, StepStatus.FAILED, msg)
                repository.updateTaskStatus(taskId, TaskStatus.FAILED, msg)
                return StepExecutionOutcome.Failed(msg)
            }

            repository.updateStepStatus(step.id, StepStatus.RUNNING, "Running…")
            val result = executeSingleStep(step)

            when (result) {
                is AppActionResult.Success -> {
                    if (requiredConnectorId != null) {
                        repository.touchConnector(requiredConnectorId)
                    }
                    repository.updateStepStatus(step.id, StepStatus.COMPLETED, result.message)
                    completedSummaries.add(result.message)
                }

                is AppActionResult.Failed -> {
                    repository.updateStepStatus(step.id, StepStatus.FAILED, result.reason)
                    repository.updateTaskStatus(taskId, TaskStatus.FAILED, result.reason)
                    return StepExecutionOutcome.Failed(result.reason)
                }
            }
        }

        val summary = completedSummaries.joinToString(" · ").ifBlank { "All steps completed." }
        repository.updateTaskStatus(taskId, TaskStatus.COMPLETED, summary)
        return StepExecutionOutcome.Completed(summary)
    }

    suspend fun denyPendingStep(taskId: Long, stepId: Long) {
        repository.updateStepStatus(stepId, StepStatus.CANCELLED, "Denied by user.")
        repository.updateTaskStatus(taskId, TaskStatus.CANCELLED, "Cancelled — user denied sensitive action.")
        repository.logPrivacyEvent("ACTION_DENIED", "User denied sensitive task step #$stepId.")
    }

    private fun executeSingleStep(step: TaskStepEntity): AppActionResult {
        val payload = step.actionPayload.trim()
        return when (step.actionType) {
            "OPEN_APP" -> appControlManager.launchAppByQuery(payload)
            "DOWNLOAD_APP" -> appControlManager.openPlayStoreForApp(payload)
            "OPEN_CAMERA" -> appControlManager.openCamera()
            "OPEN_CALENDAR" -> appControlManager.openCalendar()
            "OPEN_MAPS" -> appControlManager.openMaps(payload)
            "OPEN_BROWSER" -> appControlManager.openBrowser(payload.ifBlank { "https://www.google.com" })
            "OPEN_WIFI_SETTINGS" -> appControlManager.openWifiSettings()
            "OPEN_SETTINGS" -> appControlManager.openSettings()
            "SET_ALARM" -> {
                val parts = payload.split("|")
                val timePart = parts.firstOrNull().orEmpty()
                val label = parts.getOrNull(1).orEmpty().ifBlank { "Jarvis Alarm" }
                val hhmm = timePart.split(":")
                val hour = hhmm.getOrNull(0)?.trim()?.toIntOrNull()
                val minute = hhmm.getOrNull(1)?.trim()?.toIntOrNull()
                if (hour == null || minute == null) {
                    appControlManager.openClockApp()
                } else {
                    appControlManager.setAlarm(hour, minute, label)
                }
            }
            "DIAL_PHONE" -> appControlManager.openDialer(payload)
            "SEND_SMS" -> {
                val parts = payload.split("|", limit = 2)
                appControlManager.composeSms(parts.getOrNull(0).orEmpty(), parts.getOrNull(1).orEmpty())
            }
            "SEND_EMAIL" -> {
                val parts = payload.split("|", limit = 4)
                val preferredApp = parts.getOrNull(3).orEmpty().trim()
                if (preferredApp.isNotBlank()) {
                    appControlManager.composeEmailViaApp(
                        recipient = parts.getOrNull(0).orEmpty(),
                        subject = parts.getOrNull(1).orEmpty(),
                        body = parts.getOrNull(2).orEmpty(),
                        preferredAppName = preferredApp
                    )
                } else {
                    appControlManager.composeEmail(
                        parts.getOrNull(0).orEmpty(),
                        parts.getOrNull(1).orEmpty(),
                        parts.getOrNull(2).orEmpty()
                    )
                }
            }
            "ULTRON_RESEARCH", "ULTRON_ANALYZE", "ULTRON_CODE", "ANSWER_ONLY" -> AppActionResult.Success(
                message = payload.ifBlank { "Delegated to Ultron specialist workspace." },
                targetLabel = step.actionType
            )
            else -> AppActionResult.Failed(
                reason = "Unsupported action type: ${step.actionType}",
                targetLabel = step.title
            )
        }
    }

    private fun mapActionToConnectorId(actionType: String): String? = when (actionType) {
        "SET_ALARM" -> "alarms"
        "OPEN_CALENDAR" -> "calendar"
        "OPEN_MAPS" -> "maps"
        "OPEN_CAMERA" -> "camera"
        "OPEN_BROWSER" -> "browser"
        "DIAL_PHONE" -> "phone"
        "SEND_SMS" -> "messages"
        "SEND_EMAIL" -> "email"
        "OPEN_SETTINGS", "OPEN_WIFI_SETTINGS" -> "settings"
        else -> null
    }

    private fun buildSensitivityReason(step: TaskStepEntity): String = when (step.actionType) {
        "DIAL_PHONE" -> "This will open your Phone dialer with \"${step.actionPayload.ifBlank { "a number" }}\". Jarvis never places calls automatically."
        "SEND_SMS" -> "This prepares a message draft in your SMS app. Review and send manually."
        "SEND_EMAIL" -> "This prepares an email draft${step.actionPayload.split("|").getOrNull(3)?.takeIf { it.isNotBlank() }?.let { " in $it" } ?: " in your Mail app"}. Review and send manually."
        "DOWNLOAD_APP" -> "This opens Google Play Store to install \"${step.actionPayload}\"."
        "OPEN_WIFI_SETTINGS" -> "This opens Android Wi-Fi system controls."
        "OPEN_SETTINGS" -> "This opens Android System Settings."
        else -> "This step is marked sensitive and requires your explicit permission."
    }
}
