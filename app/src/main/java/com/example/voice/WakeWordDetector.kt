package com.example.voice

import java.util.Locale

enum class VoiceTrigger {
    NONE,
    STOP_OVERRIDE,
    SEND_ULTRON,
    RETURN_JARVIS,
    TALK_WAKE
}

/**
 * Pure, deterministic on-device phrase detector.
 *
 * CRITICAL INVARIANT:
 * The "Stop" override always takes absolute precedence over Ultron,
 * "Hey Jarvis", "Talk", or any other command in the same utterance.
 */
object WakeWordDetector {

    private val jarvisToken = "(?:jarvis|jarviss|jarvis's|jarvez|jarvish|jervis|jarvas)"

    private val stopRegex = Regex(
        pattern = "\\b(stop|silence|quiet|mute|shut\\s+up|be\\s+quiet|hush|stop\\s+talking|stop\\s+speaking)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val sendUltronRegex = Regex(
        pattern = "\\b(?:(?:hey|ok|okay|hi)\\s+$jarvisToken\\s+)?(?:send|activate|summon|call|enable|wake|launch|switch\\s+to)\\s+ultron\\b|^\\s*ultron\\s*$",
        option = RegexOption.IGNORE_CASE
    )

    private val returnJarvisRegex = Regex(
        pattern = "\\b(?:hey\\s+ultron\\s+)?(?:send|return|back\\s+to|switch\\s+to|dismiss\\s+ultron|restore)\\s+$jarvisToken\\b|\\b(?:deactivate|dismiss|close)\\s+ultron\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val talkExactRegex = Regex(
        pattern = "^\\s*(?:hey\\s+|ok\\s+|okay\\s+|hi\\s+|$jarvisToken\\s+)?talk(?:\\s+$jarvisToken)?\\s*[.!?,]*\\s*$",
        option = RegexOption.IGNORE_CASE
    )

    private val heyJarvisRegex = Regex(
        pattern = "\\b(?:hey|ok|okay|hi|yo|a)\\s+$jarvisToken\\b|^\\s*$jarvisToken\\s*[.!?,]*\\s*$",
        option = RegexOption.IGNORE_CASE
    )

    private val talkWordRegex = Regex(
        pattern = "\\b(?:(?:hey|ok|okay|hi)\\s+$jarvisToken\\s+)?talk\\b",
        option = RegexOption.IGNORE_CASE
    )

    fun classify(rawUtterance: String, allowPartialWake: Boolean = true): VoiceTrigger {
        val normalized = rawUtterance.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return VoiceTrigger.NONE

        // Highest priority: strict silence override ALWAYS wins over both Jarvis and Ultron
        if (stopRegex.containsMatchIn(normalized)) {
            return VoiceTrigger.STOP_OVERRIDE
        }

        if (sendUltronRegex.containsMatchIn(normalized)) {
            return VoiceTrigger.SEND_ULTRON
        }

        if (returnJarvisRegex.containsMatchIn(normalized)) {
            return VoiceTrigger.RETURN_JARVIS
        }

        if (talkExactRegex.matches(normalized) || heyJarvisRegex.containsMatchIn(normalized)) {
            return VoiceTrigger.TALK_WAKE
        }

        if (allowPartialWake && talkWordRegex.containsMatchIn(normalized)) {
            return VoiceTrigger.TALK_WAKE
        }

        return VoiceTrigger.NONE
    }

    /**
     * Strips the leading "Talk" or "Hey Jarvis" wake word so the rest of a spoken phrase
     * (e.g. "Hey Jarvis open camera") can be executed cleanly after waking.
     */
    fun stripLeadingWakeWord(rawUtterance: String): String {
        return rawUtterance
            .trim()
            .replaceFirst(
                Regex("^(?:(?:hey|ok|okay|hi|yo|a)\\s+$jarvisToken|$jarvisToken\\s+talk|$jarvisToken|talk)\\b[,\\s.!?,]*", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
    }

    fun stripUltronActivation(rawUtterance: String): String {
        return rawUtterance
            .trim()
            .replaceFirst(
                Regex(
                    "^(?:(?:hey|ok|okay|hi)\\s+$jarvisToken\\s+)?(?:send|activate|summon|call|enable|wake|launch|switch\\s+to)\\s+ultron\\b[,\\s]*(?:and\\s+)?",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .trim()
    }
}
