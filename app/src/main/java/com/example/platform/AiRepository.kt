package com.example.platform

import android.net.Uri
import android.util.Log
import com.example.data.ActivePersona
import com.example.data.TaskStepDraft
import com.example.data.UltronWorkType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JarvisAiRepository"
private const val PLAN_PRIMARY_TIMEOUT_MS = 12_000L
private const val PLAN_FALLBACK_TIMEOUT_MS = 25_000L
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class JarvisPlan(
    val reply: String,
    val shouldSpeak: Boolean,
    val taskTitle: String,
    val steps: List<TaskStepDraft>
)

data class UltronOutput(
    val workType: UltronWorkType,
    val title: String,
    val content: String,
    val emailSubject: String,
    val emailBody: String,
    val referenceUrls: List<String>
)

sealed interface AiResult {
    data class Success(val plan: JarvisPlan) : AiResult
    data class Error(val message: String) : AiResult
}

sealed interface UltronResult {
    data class Success(val output: UltronOutput) : UltronResult
    data class Error(val message: String) : UltronResult
}

interface AiRepository {
    suspend fun planCommand(
        userCommand: String,
        recentHistory: List<Pair<String, String>>,
        connectedAppIds: List<String>,
        activePersona: ActivePersona = ActivePersona.JARVIS,
        defaultUserEmail: String = "",
        isEpochStillValid: () -> Boolean
    ): AiResult

    suspend fun runUltronWork(
        workType: UltronWorkType,
        prompt: String,
        recipientEmail: String,
        preferredEmailApp: String,
        isEpochStillValid: () -> Boolean
    ): UltronResult
}

class FirebaseAiRepository : AiRepository {

    private val plannerSystemPrompt = content {
        text(
            """
            You are a calm, concise personal AI system on Android with two personas:
            - JARVIS: polite, crisp everyday voice assistant.
            - ULTRON: hyper-focused tactical execution agent specializing in Play Store app installs, emails, deep research, data analysis, and code generation.

            Highest-priority rule for BOTH personas (Strict Silence Control):
            - Speak ONLY when explicitly activated via "Talk" (or "Hey Jarvis send Ultron").
            - Immediately stop and cancel tasks on "Stop".
            - Never pretend an Android action already succeeded before execution.

            Return JSON with:
            - "reply": crisp spoken/text response (1-2 short sentences, direct and fast).
            - "taskTitle": short 2-5 word title for tasks, or "".
            - "steps": ordered executable steps, or [] if conversational only.

            Allowed actionType values:
            - "OPEN_APP" (payload: app name)
            - "DOWNLOAD_APP" (payload: app name or package ID to open in official Google Play Store)
            - "SET_ALARM" (payload: "HH:mm|Label")
            - "OPEN_CAMERA" (payload: "")
            - "OPEN_CALENDAR" (payload: "")
            - "OPEN_MAPS" (payload: query)
            - "OPEN_BROWSER" (payload: URL or search query)
            - "DIAL_PHONE" (payload: phone number, isSensitive=true)
            - "SEND_SMS" (payload: "recipient|body", isSensitive=true)
            - "SEND_EMAIL" (payload: "recipient|subject|body|preferredEmailApp", isSensitive=true; leave preferredEmailApp empty if unspecified)
            - "OPEN_WIFI_SETTINGS" (payload: "", isSensitive=true)
            - "OPEN_SETTINGS" (payload: "", isSensitive=true)
            - "ULTRON_RESEARCH" (payload: research topic, isSensitive=false)
            - "ULTRON_ANALYZE" (payload: data/question to analyze, isSensitive=false)
            - "ULTRON_CODE" (payload: code request and language, isSensitive=false)
            - "ANSWER_ONLY" (payload: brief note, isSensitive=false)

            Whenever the user asks to download/install an app, ALWAYS use "DOWNLOAD_APP".
            Whenever the user asks to write or send an email using a specific app (e.g., Gmail, Outlook), include that exact app name as the 4th segment of SEND_EMAIL payload and mark isSensitive=true.
            If user says "email me", use their configured default email address if provided in context.
            """.trimIndent()
        )
    }

    private val ultronSpecialistPrompt = content {
        text(
            """
            You are ULTRON, an elite autonomous engineering, research, data analysis, and communications specialist inside Project Jarvis on Android.
            Produce deeply structured, thorough, immediately usable output in strict JSON format:
            - "title": crisp 3-7 word report/code/email title.
            - "content": full markdown-free well-organized output (sections, bullet points, stats, or complete clean source code).
            - "emailSubject": concise professional subject line suitable for emailing this output.
            - "emailBody": complete email-ready plain text summary/body (including full code if this is CODE_GEN).
            - "referenceQueries": 2-4 concise search queries for authoritative web references (e.g. GitHub repos, official docs, studies).

            Be accurate, never invent fake measurements or pretend external links were fetched when generating offline knowledge.
            """.trimIndent()
        )
    }

    private val planSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Clear concise reply"),
            "taskTitle" to Schema.string(description = "Short title if multi-step task, else empty string"),
            "steps" to Schema.array(
                description = "Executable Android steps, or empty array if chat-only",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Human-readable step title"),
                        "actionType" to Schema.enumeration(
                            values = listOf(
                                "OPEN_APP",
                                "DOWNLOAD_APP",
                                "SET_ALARM",
                                "OPEN_CAMERA",
                                "OPEN_CALENDAR",
                                "OPEN_MAPS",
                                "OPEN_BROWSER",
                                "DIAL_PHONE",
                                "SEND_SMS",
                                "SEND_EMAIL",
                                "OPEN_WIFI_SETTINGS",
                                "OPEN_SETTINGS",
                                "ULTRON_RESEARCH",
                                "ULTRON_ANALYZE",
                                "ULTRON_CODE",
                                "ANSWER_ONLY"
                            ),
                            description = "Executable Android or Ultron action category"
                        ),
                        "actionPayload" to Schema.string(description = "Action argument payload"),
                        "isSensitive" to Schema.boolean(description = "True if approval is required before execution")
                    )
                )
            )
        )
    )

    private val ultronSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short report or artifact title"),
            "content" to Schema.string(description = "Full detailed research, data analysis, code, or email body"),
            "emailSubject" to Schema.string(description = "Email subject line"),
            "emailBody" to Schema.string(description = "Email-ready body text"),
            "referenceQueries" to Schema.array(
                items = Schema.string(),
                description = "Search queries for external code or research references"
            )
        )
    )

    private fun buildPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun buildUltronConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = ultronSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    // Latency-sensitive interactive voice routing uses gemini-3.5-flash-lite (MINIMAL thinking)
    // directly for sub-second responses, failing over to gemini-4-hydrogen (LOW) on transient issues.
    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlanConfig(ThinkingLevel.MINIMAL),
            systemInstruction = plannerSystemPrompt
        )
    }

    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanConfig(ThinkingLevel.LOW),
            systemInstruction = plannerSystemPrompt
        )
    }

    private val primaryUltronModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildUltronConfig(ThinkingLevel.LOW),
            systemInstruction = ultronSpecialistPrompt
        )
    }

    private val fallbackUltronModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildUltronConfig(ThinkingLevel.MINIMAL),
            systemInstruction = ultronSpecialistPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    override suspend fun planCommand(
        userCommand: String,
        recentHistory: List<Pair<String, String>>,
        connectedAppIds: List<String>,
        activePersona: ActivePersona,
        defaultUserEmail: String,
        isEpochStillValid: () -> Boolean
    ): AiResult {
        val contextBlock = buildString {
            appendLine("Active persona: ${activePersona.name}")
            appendLine("Authorized connectors: ${connectedAppIds.joinToString(", ").ifBlank { "none" }}")
            if (defaultUserEmail.isNotBlank()) {
                appendLine("User default email: $defaultUserEmail")
            }
            if (recentHistory.isNotEmpty()) {
                appendLine("Recent conversation:")
                recentHistory.takeLast(4).forEach { (role, text) ->
                    appendLine("- $role: ${text.take(220)}")
                }
            }
            appendLine("User command: $userCommand")
        }

        val startedAtMs = System.currentTimeMillis()
        return try {
            val jsonString = runWithFallback(
                primary = primaryPlanModel,
                fallback = fallbackPlanModel,
                primaryTimeoutMs = PLAN_PRIMARY_TIMEOUT_MS,
                fallbackTimeoutMs = PLAN_FALLBACK_TIMEOUT_MS
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(contextBlock).collect { chunk ->
                    if (!isEpochStillValid()) {
                        throw CancellationException("Aborted by Strict Silence Override")
                    }
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            Log.d(TAG, "planCommand completed in ${System.currentTimeMillis() - startedAtMs}ms")

            if (jsonString.isBlank()) {
                return AiResult.Error("Gemini returned an empty response.")
            }

            val root = JSONObject(jsonString)
            val reply = root.optString("reply").trim().ifEmpty { "Ready." }
            val taskTitle = root.optString("taskTitle").trim()
            val stepsJson = root.optJSONArray("steps")
            val steps = mutableListOf<TaskStepDraft>()

            if (stepsJson != null) {
                for (i in 0 until stepsJson.length()) {
                    val item = stepsJson.optJSONObject(i) ?: continue
                    val actionType = item.optString("actionType", "ANSWER_ONLY")
                    val sensitiveFlag = item.optBoolean("isSensitive", false) ||
                        actionType in setOf("DIAL_PHONE", "SEND_SMS", "SEND_EMAIL", "OPEN_SETTINGS", "OPEN_WIFI_SETTINGS")
                    steps.add(
                        TaskStepDraft(
                            title = item.optString("title", "Execute step"),
                            actionType = actionType,
                            actionPayload = item.optString("actionPayload", ""),
                            isSensitive = sensitiveFlag
                        )
                    )
                }
            }

            AiResult.Success(
                JarvisPlan(
                    reply = reply,
                    shouldSpeak = true,
                    taskTitle = taskTitle,
                    steps = steps
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI planning timed out after fallback", e)
            AiResult.Error("Assistant response timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic command planning failed", e)
            AiResult.Error(e.localizedMessage ?: "Failed to reach Gemini via Firebase AI Logic.")
        }
    }

    override suspend fun runUltronWork(
        workType: UltronWorkType,
        prompt: String,
        recipientEmail: String,
        preferredEmailApp: String,
        isEpochStillValid: () -> Boolean
    ): UltronResult {
        val directive = when (workType) {
            UltronWorkType.DEEP_RESEARCH ->
                "Perform deep research analysis with Executive Summary, Key Findings, Trade-offs/Risks, and Recommended Next Actions."
            UltronWorkType.DATA_ANALYSIS ->
                "Analyze the provided data/metrics thoroughly. Extract Summary Metrics, Trends, Anomalies/Outliers, and Actionable Recommendations."
            UltronWorkType.CODE_GEN ->
                "Write clean, production-quality source code solving the request, followed by brief setup/usage instructions and relevant GitHub/docs search queries."
            UltronWorkType.EMAIL_DRAFT ->
                "Write a clear, compelling, ready-to-send email draft tailored to the request."
            UltronWorkType.APP_DOWNLOAD ->
                "Provide a brief overview, key features, and safety verification tips for the requested Android app."
        }

        val input = buildString {
            appendLine("Ultron Mode: ${workType.name}")
            appendLine("Directive: $directive")
            if (recipientEmail.isNotBlank()) appendLine("Target Recipient: $recipientEmail")
            if (preferredEmailApp.isNotBlank()) appendLine("Preferred Email App: $preferredEmailApp")
            appendLine("User Request:\n$prompt")
        }

        return try {
            val jsonString = runWithFallback(primaryUltronModel, fallbackUltronModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(input).collect { chunk ->
                    if (!isEpochStillValid()) {
                        throw CancellationException("Aborted by Strict Silence Override")
                    }
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return UltronResult.Error("Ultron returned an empty response.")
            }

            val root = JSONObject(jsonString)
            val title = root.optString("title").trim().ifEmpty { "${workType.label} Output" }
            val contentText = root.optString("content").trim().ifEmpty { "No output generated." }
            val emailSubject = root.optString("emailSubject").trim().ifEmpty { "Ultron: $title" }
            val emailBody = root.optString("emailBody").trim().ifEmpty { contentText }

            val urls = mutableListOf<String>()
            val queriesArr = root.optJSONArray("referenceQueries")
            if (queriesArr != null) {
                for (i in 0 until queriesArr.length()) {
                    val q = queriesArr.optString(i).trim()
                    if (q.isNotBlank()) {
                        val url = if (workType == UltronWorkType.CODE_GEN) {
                            "https://github.com/search?q=${Uri.encode(q)}&type=repositories"
                        } else {
                            "https://www.google.com/search?q=${Uri.encode(q)}"
                        }
                        urls.add(url)
                    }
                }
            }

            UltronResult.Success(
                UltronOutput(
                    workType = workType,
                    title = title,
                    content = contentText,
                    emailSubject = emailSubject,
                    emailBody = emailBody,
                    referenceUrls = urls
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Ultron task timed out", e)
            UltronResult.Error("Ultron operation timed out. Please retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Ultron Firebase AI Logic task failed", e)
            UltronResult.Error(e.localizedMessage ?: "Ultron could not reach Gemini.")
        }
    }
}
