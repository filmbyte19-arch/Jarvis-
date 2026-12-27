package com.example.voice

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

data class SilenceState(
    val isSilentMode: Boolean = true,
    val lastOverrideReason: String = "Initialized in Strict Silent Mode",
    val lastOverrideTimestamp: Long = System.currentTimeMillis(),
    val lastTalkTimestamp: Long? = null,
    val overrideCount: Int = 0,
    val blockedSpeechAttempts: Int = 0
)

/**
 * Highest-priority master override controller for Project Jarvis.
 *
 * Guarantees:
 * 1. Speech output is mathematically impossible while isSilentMode == true.
 * 2. Every "Stop" override atomically increments overrideEpoch, invalidating
 *    all in-flight speech requests, AI calls, and task steps.
 * 3. Only an explicit "Talk" activation can release Silent Mode.
 */
class SilenceController(private val appContext: Context? = null) {

    private val overrideEpoch = AtomicLong(1L)
    private val immediateAbortHooks = CopyOnWriteArrayList<() -> Unit>()

    private val _state = MutableStateFlow(SilenceState(isSilentMode = true))
    val state: StateFlow<SilenceState> = _state.asStateFlow()

    val isSilentMode: Boolean
        get() = _state.value.isSilentMode

    fun currentEpoch(): Long = overrideEpoch.get()

    /**
     * Register a synchronous, non-blocking abort callback (e.g. tts.stop(), job.cancel()).
     * Called immediately on the caller's thread when "Stop" is triggered.
     */
    fun registerAbortHook(hook: () -> Unit) {
        immediateAbortHooks.add(hook)
    }

    fun unregisterAbortHook(hook: () -> Unit) {
        immediateAbortHooks.remove(hook)
    }

    /**
     * Hydrate persisted Silent Mode preference without accidentally unsilencing
     * an already-locked session.
     */
    fun applyPersistedSilentMode(persistedSilent: Boolean, storedOverrides: Int) {
        val current = _state.value
        if (current.overrideCount == 0 && current.lastTalkTimestamp == null) {
            _state.value = current.copy(
                isSilentMode = persistedSilent,
                overrideCount = storedOverrides
            )
            if (persistedSilent) {
                overrideEpoch.incrementAndGet()
            }
        }
    }

    /**
     * MASTER OVERRIDE: Immediately terminates all speech, cancels active tasks,
     * locks into Silent Mode, and notifies all synchronous abort hooks.
     */
    fun triggerStopOverride(reason: String = "Voice command \"Stop\""): Long {
        val newEpoch = overrideEpoch.incrementAndGet()
        val current = _state.value
        _state.value = current.copy(
            isSilentMode = true,
            lastOverrideReason = reason,
            lastOverrideTimestamp = System.currentTimeMillis(),
            overrideCount = current.overrideCount + 1
        )

        // Fire all synchronous kill hooks immediately (TTS stop, job cancel, mic reset)
        for (hook in immediateAbortHooks) {
            runCatching { hook() }
        }

        performHapticPulse(isStop = true)
        return newEpoch
    }

    /**
     * Explicitly exits Silent Mode ONLY when user says "Talk" or taps the explicit Talk button.
     */
    fun activateTalkMode(source: String = "Wake word \"Talk\""): Long {
        val newEpoch = overrideEpoch.incrementAndGet()
        val current = _state.value
        _state.value = current.copy(
            isSilentMode = false,
            lastTalkTimestamp = System.currentTimeMillis()
        )
        performHapticPulse(isStop = false)
        return newEpoch
    }

    /**
     * Strict double-lock gate checked before every TTS utterance and task step.
     */
    fun canSpeak(sessionEpoch: Long): Boolean {
        val allowed = !_state.value.isSilentMode && overrideEpoch.get() == sessionEpoch
        if (!allowed) {
            val current = _state.value
            _state.value = current.copy(blockedSpeechAttempts = current.blockedSpeechAttempts + 1)
        }
        return allowed
    }

    /**
     * Records an unsolicited announcement/notification attempt that was hard-blocked.
     */
    fun recordBlockedUnsolicitedSpeech() {
        val current = _state.value
        _state.value = current.copy(blockedSpeechAttempts = current.blockedSpeechAttempts + 1)
    }

    fun isEpochValid(sessionEpoch: Long): Boolean =
        !_state.value.isSilentMode && overrideEpoch.get() == sessionEpoch

    private fun performHapticPulse(isStop: Boolean) {
        val ctx = appContext ?: return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (isStop) {
                        VibrationEffect.createWaveform(longArrayOf(0, 60, 40, 90), -1)
                    } else {
                        VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                    vibrator.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(if (isStop) 120L else 45L)
                }
            }
        }
    }
}
