package com.example

import com.example.voice.SilenceController
import com.example.voice.VoiceTrigger
import com.example.voice.WakeWordDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordDetectorTest {

    @Test
    fun stopAlwaysOverridesTalkAndUltron() {
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("Talk then stop"))
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("Hey Jarvis send Ultron stop"))
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("stop"))
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("Jarvis stop talking"))
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("Hey Jarvis stop"))
        assertEquals(VoiceTrigger.STOP_OVERRIDE, WakeWordDetector.classify("please silence"))
    }

    @Test
    fun ultronActivationAndReturnPhrasesMatch() {
        assertEquals(VoiceTrigger.SEND_ULTRON, WakeWordDetector.classify("Hey Jarvis send Ultron"))
        assertEquals(VoiceTrigger.SEND_ULTRON, WakeWordDetector.classify("send Ultron"))
        assertEquals(VoiceTrigger.SEND_ULTRON, WakeWordDetector.classify("Activate Ultron and research Kotlin"))
        assertEquals(
            "research Kotlin",
            WakeWordDetector.stripUltronActivation("Hey Jarvis send Ultron and research Kotlin")
        )
        assertEquals(VoiceTrigger.RETURN_JARVIS, WakeWordDetector.classify("switch to Jarvis"))
        assertEquals(VoiceTrigger.RETURN_JARVIS, WakeWordDetector.classify("dismiss Ultron"))
    }

    @Test
    fun talkAndHeyJarvisTriggerWakeWord() {
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("Talk"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("Hey Jarvis"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("Jarvis"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("hey jarvez"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("ok jarvish"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("Hey Jarvis open camera"))
        assertEquals(VoiceTrigger.TALK_WAKE, WakeWordDetector.classify("Talk open camera"))
        assertEquals("open camera", WakeWordDetector.stripLeadingWakeWord("Talk open camera"))
        assertEquals("open camera", WakeWordDetector.stripLeadingWakeWord("Hey Jarvis open camera"))
        assertEquals("open camera", WakeWordDetector.stripLeadingWakeWord("Jarvis open camera"))
    }

    @Test
    fun ambientSpeechIsIgnored() {
        assertEquals(VoiceTrigger.NONE, WakeWordDetector.classify("what time is dinner"))
        assertEquals(VoiceTrigger.NONE, WakeWordDetector.classify("   "))
    }

    @Test
    fun silenceControllerEnforcesEpochAndBlocksSpeech() {
        val controller = SilenceController(appContext = null)
        var killHookFired = false
        controller.registerAbortHook { killHookFired = true }

        assertTrue(controller.isSilentMode)
        assertFalse(controller.canSpeak(controller.currentEpoch()))

        val talkEpoch = controller.activateTalkMode("unit_test")
        assertFalse(controller.isSilentMode)
        assertTrue(controller.canSpeak(talkEpoch))

        controller.triggerStopOverride("unit_test_stop")
        assertTrue(killHookFired)
        assertTrue(controller.isSilentMode)
        assertFalse(controller.canSpeak(talkEpoch))
        assertFalse(controller.canSpeak(controller.currentEpoch()))
    }
}
