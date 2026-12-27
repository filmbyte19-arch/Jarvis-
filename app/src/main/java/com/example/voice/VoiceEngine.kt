package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.MicActivityState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisVoiceEngine"
private const val WAKE_DEBOUNCE_MS = 950L

data class VoiceTelemetry(
    val micState: MicActivityState = MicActivityState.OFF,
    val isTtsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isSpeechRecognizerAvailable: Boolean = false,
    val rmsNormalized: Float = 0f,
    val lastPartialTranscript: String = "",
    val lastEngineNotice: String = ""
)

class VoiceEngine(
    private val context: Context,
    private val silenceController: SilenceController,
    private val onStopDetected: (String) -> Unit,
    private val onWakeDetected: (String) -> Unit,
    private val onCommandTranscript: (String) -> Unit,
    private val onSendUltron: (String) -> Unit = {},
    private val onReturnJarvis: () -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isDestroyed = false

    private var wakeWordEnabled = true
    private var preferOfflineSetting = false
    private var offlineFallbackActive = false
    private var consecutiveOfflineErrors = 0
    private var batterySaverMode = false
    private var speechRate = 1.0f
    private var speechPitch = 0.96f

    private var restartScheduled = false
    private var activeListeningRequested = false
    private var currentTtsEpoch: Long = 0L
    private var recognizerGeneration: Long = 0L
    private var lastWakeTriggerAtMs: Long = 0L
    private var consumeNextFinalAfterPartialWake: Boolean = false

    private val _telemetry = MutableStateFlow(VoiceTelemetry())
    val telemetry: StateFlow<VoiceTelemetry> = _telemetry.asStateFlow()

    private val abortHook: () -> Unit = {
        emergencySilenceAndReset()
    }

    init {
        silenceController.registerAbortHook(abortHook)
        initTts()
        checkRecognizerAvailability()
    }

    private fun checkRecognizerAvailability() {
        val available = SpeechRecognizer.isRecognitionAvailable(context)
        _telemetry.value = _telemetry.value.copy(
            isSpeechRecognizerAvailable = available,
            lastEngineNotice = if (available) "" else "Voice engine unavailable on this device. Tap sphere or swipe up."
        )
    }

    private fun initTts() {
        mainHandler.post {
            if (isDestroyed) return@post
            runCatching {
                tts = TextToSpeech(context.applicationContext) { status ->
                    val ready = status == TextToSpeech.SUCCESS
                    Log.d(TAG, "TTS initialized: ready=$ready status=$status")
                    if (ready) {
                        tts?.language = Locale.getDefault()
                        tts?.setSpeechRate(speechRate)
                        tts?.setPitch(speechPitch)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                if (!silenceController.isEpochValid(currentTtsEpoch)) {
                                    emergencyStopTtsOnly()
                                    return
                                }
                                mainHandler.post {
                                    _telemetry.value = _telemetry.value.copy(
                                        isSpeaking = true,
                                        micState = MicActivityState.SPEAKING,
                                        rmsNormalized = 0.65f
                                    )
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    _telemetry.value = _telemetry.value.copy(
                                        isSpeaking = false,
                                        rmsNormalized = 0f,
                                        micState = resolveIdleMicState()
                                    )
                                    if (!silenceController.isSilentMode && wakeWordEnabled) {
                                        activeListeningRequested = true
                                        scheduleRecognizerRestart(60L)
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                onDone(utteranceId)
                            }
                        })
                    }
                    _telemetry.value = _telemetry.value.copy(isTtsReady = ready)
                }
            }.onFailure { err ->
                Log.e(TAG, "TTS init failed", err)
                _telemetry.value = _telemetry.value.copy(
                    isTtsReady = false,
                    lastEngineNotice = "Text-to-speech engine could not be initialized."
                )
            }
        }
    }

    fun updatePreferences(
        wakeWordEnabled: Boolean,
        offlineOnlySpeech: Boolean,
        batterySaverMode: Boolean,
        speechRate: Float,
        speechPitch: Float
    ) {
        val offlineChanged = this.preferOfflineSetting != offlineOnlySpeech
        this.wakeWordEnabled = wakeWordEnabled
        this.preferOfflineSetting = offlineOnlySpeech
        if (offlineChanged) {
            offlineFallbackActive = false
            consecutiveOfflineErrors = 0
        }
        this.batterySaverMode = batterySaverMode
        this.speechRate = speechRate
        this.speechPitch = speechPitch
        mainHandler.post {
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
            if (!wakeWordEnabled) {
                stopListeningLoop()
            }
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun emergencySilenceAndReset() {
        activeListeningRequested = false
        consumeNextFinalAfterPartialWake = false
        currentTtsEpoch = 0L
        emergencyStopTtsOnly()
        mainHandler.post {
            stopRecognizerInternal()
            _telemetry.value = _telemetry.value.copy(
                isSpeaking = false,
                rmsNormalized = 0f,
                lastPartialTranscript = "",
                micState = resolveIdleMicState()
            )
            if (wakeWordEnabled && hasMicPermission() && _telemetry.value.isSpeechRecognizerAvailable) {
                scheduleRecognizerRestart(if (batterySaverMode) 500L else 160L)
            }
        }
    }

    private fun emergencyStopTtsOnly() {
        runCatching { tts?.stop() }
    }

    /**
     * Speaks ONLY if SilenceController validates both !isSilentMode and matching epoch.
     * Returns true ONLY if speech was accepted & queued; callers should start listening
     * immediately when this returns false.
     */
    fun speakIfAllowed(text: String, sessionEpoch: Long): Boolean {
        if (!silenceController.canSpeak(sessionEpoch)) {
            emergencyStopTtsOnly()
            return false
        }
        val engine = tts
        if (engine == null || !_telemetry.value.isTtsReady) {
            Log.w(TAG, "TTS not ready yet; skipping audio playback")
            return false
        }
        currentTtsEpoch = sessionEpoch
        val utteranceId = "jv_${UUID.randomUUID()}"
        val speakResult = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (speakResult != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TTS speak() returned error=$speakResult")
            return false
        }

        mainHandler.post {
            if (!silenceController.isEpochValid(sessionEpoch)) {
                emergencyStopTtsOnly()
                return@post
            }
            stopRecognizerInternal()
            _telemetry.value = _telemetry.value.copy(
                isSpeaking = true,
                micState = MicActivityState.SPEAKING,
                rmsNormalized = 0.60f
            )
        }
        return true
    }

    fun startWakeWordMonitoringIfPermitted() {
        mainHandler.post {
            if (!wakeWordEnabled) {
                stopListeningLoop()
                return@post
            }
            if (!hasMicPermission()) {
                _telemetry.value = _telemetry.value.copy(
                    micState = MicActivityState.PERMISSION_REQUIRED,
                    lastEngineNotice = "Microphone permission needed — tap sphere or swipe up."
                )
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _telemetry.value = _telemetry.value.copy(
                    isSpeechRecognizerAvailable = false,
                    micState = MicActivityState.UNAVAILABLE,
                    lastEngineNotice = "Voice engine unavailable on this device. Tap sphere or swipe up."
                )
                return@post
            }
            _telemetry.value = _telemetry.value.copy(isSpeechRecognizerAvailable = true)
            if (_telemetry.value.isSpeaking) {
                return@post
            }
            activeListeningRequested = !silenceController.isSilentMode
            if (speechRecognizer == null) {
                startRecognizerInternal()
            }
        }
    }

    fun beginActiveCommandListen() {
        mainHandler.post {
            if (!hasMicPermission()) {
                _telemetry.value = _telemetry.value.copy(
                    micState = MicActivityState.PERMISSION_REQUIRED,
                    lastEngineNotice = "Microphone permission needed — tap sphere or swipe up."
                )
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _telemetry.value = _telemetry.value.copy(
                    isSpeechRecognizerAvailable = false,
                    micState = MicActivityState.UNAVAILABLE,
                    lastEngineNotice = "Voice engine unavailable on this device. Tap sphere or swipe up."
                )
                return@post
            }
            emergencyStopTtsOnly()
            activeListeningRequested = true
            consumeNextFinalAfterPartialWake = false
            _telemetry.value = _telemetry.value.copy(
                isSpeaking = false,
                micState = MicActivityState.ACTIVE_LISTENING,
                lastEngineNotice = ""
            )
            startRecognizerInternal()
        }
    }

    fun stopListeningLoop() {
        mainHandler.post {
            activeListeningRequested = false
            restartScheduled = false
            consumeNextFinalAfterPartialWake = false
            stopRecognizerInternal()
            _telemetry.value = _telemetry.value.copy(
                rmsNormalized = 0f,
                lastPartialTranscript = "",
                micState = if (hasMicPermission()) MicActivityState.OFF else MicActivityState.PERMISSION_REQUIRED
            )
        }
    }

    private fun resolveIdleMicState(): MicActivityState {
        if (!hasMicPermission()) return MicActivityState.PERMISSION_REQUIRED
        if (!_telemetry.value.isSpeechRecognizerAvailable) return MicActivityState.UNAVAILABLE
        if (!wakeWordEnabled) return MicActivityState.OFF
        return if (silenceController.isSilentMode) {
            MicActivityState.WAKE_WORD_ONLY
        } else {
            MicActivityState.ACTIVE_LISTENING
        }
    }

    private fun stopRecognizerInternal() {
        recognizerGeneration++
        mainHandler.removeCallbacks(restartRunnable)
        restartScheduled = false
        val old = speechRecognizer
        speechRecognizer = null
        if (old != null) {
            runCatching {
                old.cancel()
                old.destroy()
            }
        }
    }

    private val restartRunnable = Runnable {
        restartScheduled = false
        if (!isDestroyed && wakeWordEnabled && hasMicPermission() && !_telemetry.value.isSpeaking) {
            startRecognizerInternal()
        }
    }

    private fun scheduleRecognizerRestart(delayMs: Long) {
        if (restartScheduled || isDestroyed) return
        restartScheduled = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun startRecognizerInternal() {
        if (isDestroyed || !hasMicPermission()) return
        stopRecognizerInternal()

        val myGeneration = recognizerGeneration
        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        }.getOrNull()

        if (recognizer == null) {
            _telemetry.value = _telemetry.value.copy(
                isSpeechRecognizerAvailable = false,
                micState = MicActivityState.UNAVAILABLE,
                lastEngineNotice = "Could not create SpeechRecognizer. Tap sphere or swipe up."
            )
            return
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (myGeneration != recognizerGeneration) return
                val state = if (silenceController.isSilentMode && !activeListeningRequested) {
                    MicActivityState.WAKE_WORD_ONLY
                } else {
                    MicActivityState.ACTIVE_LISTENING
                }
                _telemetry.value = _telemetry.value.copy(micState = state, lastEngineNotice = "")
                Log.d(TAG, "onReadyForSpeech mode=$state preferOffline=${preferOfflineSetting && !offlineFallbackActive}")
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                if (myGeneration != recognizerGeneration) return
                val normalized = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                val displayLevel = if (silenceController.isSilentMode) normalized * 0.25f else normalized
                _telemetry.value = _telemetry.value.copy(rmsNormalized = displayLevel)
            }

            override fun onBufferReceived(buffer: ByteArray?) {
                // Discarded immediately: zero audio buffering or uploading.
            }

            override fun onEndOfSpeech() {
                if (myGeneration != recognizerGeneration) return
                _telemetry.value = _telemetry.value.copy(rmsNormalized = 0f)
            }

            override fun onError(error: Int) {
                if (myGeneration != recognizerGeneration) return
                _telemetry.value = _telemetry.value.copy(rmsNormalized = 0f)
                Log.w(TAG, "SpeechRecognizer onError code=$error")

                // Automatic fallback when offline language pack is missing or blocked
                val isOfflineOrLangError = error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_SERVER ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED

                if (preferOfflineSetting && !offlineFallbackActive && isOfflineOrLangError) {
                    consecutiveOfflineErrors++
                    if (consecutiveOfflineErrors >= 1) {
                        offlineFallbackActive = true
                        Log.w(TAG, "Offline speech pack unavailable; falling back to standard recognizer")
                        _telemetry.value = _telemetry.value.copy(
                            lastEngineNotice = "Offline speech pack missing — using standard voice recognition."
                        )
                        scheduleRecognizerRestart(350L)
                        return
                    }
                }

                val retryDelay = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        _telemetry.value = _telemetry.value.copy(
                            micState = MicActivityState.PERMISSION_REQUIRED,
                            lastEngineNotice = "Microphone permission needed — tap sphere or swipe up."
                        )
                        return
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> 450L
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> if (batterySaverMode) 350L else 100L
                    SpeechRecognizer.ERROR_AUDIO -> {
                        _telemetry.value = _telemetry.value.copy(
                            lastEngineNotice = "Microphone audio unavailable — check emulator/device mic."
                        )
                        1200L
                    }
                    else -> if (batterySaverMode) 500L else 220L
                }
                if (wakeWordEnabled || activeListeningRequested) {
                    scheduleRecognizerRestart(retryDelay)
                }
            }

            override fun onResults(results: Bundle?) {
                if (myGeneration != recognizerGeneration) return
                consecutiveOfflineErrors = 0
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                Log.d(TAG, "onResults: $matches")
                handleTranscriptCandidates(matches, isFinal = true)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (myGeneration != recognizerGeneration) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (matches.isNotEmpty()) {
                    Log.d(TAG, "onPartialResults: $matches")
                }
                handleTranscriptCandidates(matches, isFinal = false)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val useOffline = preferOfflineSetting && !offlineFallbackActive
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, useOffline)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 350L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure { err ->
            Log.e(TAG, "startListening failed", err)
            _telemetry.value = _telemetry.value.copy(
                micState = MicActivityState.UNAVAILABLE,
                lastEngineNotice = "Could not start speech recognizer. Tap sphere or swipe up."
            )
        }
    }

    private fun handleTranscriptCandidates(candidates: List<String>, isFinal: Boolean) {
        val top = candidates.firstOrNull()?.trim().orEmpty()
        if (top.isEmpty()) {
            if (isFinal && wakeWordEnabled) {
                consumeNextFinalAfterPartialWake = false
                scheduleRecognizerRestart(if (batterySaverMode) 350L else 100L)
            }
            return
        }

        // Priority 1: Check ALL candidates for Strict Silence Override ("Stop") — instant even on partial
        for (candidate in candidates) {
            if (WakeWordDetector.classify(candidate) == VoiceTrigger.STOP_OVERRIDE) {
                consumeNextFinalAfterPartialWake = false
                _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "")
                onStopDetected(candidate)
                return
            }
        }

        // Priority 2: Persona switch ("Hey Jarvis send Ultron" / "Return Jarvis")
        for (candidate in candidates) {
            when (WakeWordDetector.classify(candidate, allowPartialWake = false)) {
                VoiceTrigger.SEND_ULTRON -> {
                    val remainder = WakeWordDetector.stripUltronActivation(candidate)
                    if (!isFinal) {
                        _telemetry.value = _telemetry.value.copy(
                            lastPartialTranscript = candidate,
                            micState = MicActivityState.ACTIVE_LISTENING
                        )
                        // Wait for final so "Hey Jarvis send Ultron and ..." isn't cut off mid-sentence
                        return
                    }
                    if (isWithinWakeDebounce()) {
                        consumeNextFinalAfterPartialWake = false
                        return
                    }
                    lastWakeTriggerAtMs = SystemClock.elapsedRealtime()
                    consumeNextFinalAfterPartialWake = false
                    _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "")
                    onSendUltron(remainder)
                    return
                }
                VoiceTrigger.RETURN_JARVIS -> {
                    if (isWithinWakeDebounce()) {
                        if (isFinal) consumeNextFinalAfterPartialWake = false
                        return
                    }
                    lastWakeTriggerAtMs = SystemClock.elapsedRealtime()
                    consumeNextFinalAfterPartialWake = !isFinal
                    _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "")
                    onReturnJarvis()
                    return
                }
                else -> {}
            }
        }

        // If we already acted on a partial wake/switch, ignore the matching final echo
        if (isFinal && consumeNextFinalAfterPartialWake) {
            consumeNextFinalAfterPartialWake = false
            val cleanedEcho = WakeWordDetector.stripLeadingWakeWord(top)
            if (cleanedEcho.isBlank()) {
                _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "")
                if (wakeWordEnabled && !_telemetry.value.isSpeaking) {
                    scheduleRecognizerRestart(80L)
                }
                return
            }
        }

        if (silenceController.isSilentMode) {
            val wakeMatch = candidates.firstOrNull {
                WakeWordDetector.classify(it) == VoiceTrigger.TALK_WAKE
            }
            if (wakeMatch != null) {
                if (!isFinal) {
                    // Instantly reflect live wake energy without killing the mic mid-sentence
                    _telemetry.value = _telemetry.value.copy(
                        lastPartialTranscript = wakeMatch,
                        micState = MicActivityState.ACTIVE_LISTENING
                    )
                    return
                }
                if (isWithinWakeDebounce()) return
                lastWakeTriggerAtMs = SystemClock.elapsedRealtime()
                val remainder = WakeWordDetector.stripLeadingWakeWord(wakeMatch)
                consumeNextFinalAfterPartialWake = false
                activeListeningRequested = true
                _telemetry.value = _telemetry.value.copy(
                    lastPartialTranscript = "",
                    micState = MicActivityState.ACTIVE_LISTENING
                )
                onWakeDetected(remainder)
                if (remainder.isEmpty() && !_telemetry.value.isSpeaking) {
                    scheduleRecognizerRestart(100L)
                }
            } else if (isFinal) {
                _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "")
                if (wakeWordEnabled) {
                    scheduleRecognizerRestart(if (batterySaverMode) 350L else 100L)
                }
            }
            return
        }

        // Active Mode
        if (isFinal) {
            _telemetry.value = _telemetry.value.copy(lastPartialTranscript = "", rmsNormalized = 0f)
            val cleaned = WakeWordDetector.stripLeadingWakeWord(top).ifBlank { top }
            // Avoid sending a bare repeated "Hey Jarvis" to Gemini if already awake
            if (WakeWordDetector.classify(top) == VoiceTrigger.TALK_WAKE &&
                WakeWordDetector.stripLeadingWakeWord(top).isBlank()
            ) {
                onWakeDetected("")
                if (wakeWordEnabled && !_telemetry.value.isSpeaking) {
                    scheduleRecognizerRestart(100L)
                }
                return
            }
            onCommandTranscript(cleaned)
            if (wakeWordEnabled && !_telemetry.value.isSpeaking) {
                scheduleRecognizerRestart(if (batterySaverMode) 350L else 120L)
            }
        } else {
            _telemetry.value = _telemetry.value.copy(lastPartialTranscript = top)
        }
    }

    private fun isWithinWakeDebounce(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return (now - lastWakeTriggerAtMs) < WAKE_DEBOUNCE_MS
    }

    fun release() {
        isDestroyed = true
        silenceController.unregisterAbortHook(abortHook)
        stopRecognizerInternal()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
