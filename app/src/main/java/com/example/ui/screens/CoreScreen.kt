package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ActivePersona
import com.example.data.MicActivityState
import com.example.ui.JarvisUiState
import com.example.ui.components.RevolvingOrbSphere

/**
 * Pure black minimalist sphere screen with ZERO buttons on display.
 *
 * Interactions:
 * - Voice "Hey Jarvis" / "Talk"  -> activates the revolving blue sphere
 * - Voice "Hey Jarvis send Ultron" -> morphs into the revolving red Ultron sphere
 * - Voice "Stop"                 -> immediately silences & calms the sphere
 * - Single tap on sphere         -> wakes/activates voice (accessible fallback)
 * - Double tap on sphere         -> instant Master STOP override
 * - Long press on sphere         -> toggles Jarvis (blue) / Ultron (red)
 * - Swipe up                     -> opens the hidden Command & Management sheet
 */
@Composable
fun CoreScreen(
    uiState: JarvisUiState,
    onTalkClick: () -> Unit,
    onStopClick: () -> Unit,
    onSendUltron: () -> Unit,
    onReturnJarvis: () -> Unit,
    onOpenCommandSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUltron = uiState.activePersona == ActivePersona.ULTRON
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    val telemetry = uiState.voiceTelemetry
    val whisperText = remember(
        telemetry.lastPartialTranscript,
        telemetry.lastEngineNotice,
        telemetry.micState
    ) {
        when {
            telemetry.lastPartialTranscript.isNotBlank() -> telemetry.lastPartialTranscript.trim()
            telemetry.lastEngineNotice.isNotBlank() -> telemetry.lastEngineNotice.trim()
            telemetry.micState == MicActivityState.PERMISSION_REQUIRED ->
                "Microphone permission needed — tap sphere or swipe up."
            telemetry.micState == MicActivityState.UNAVAILABLE ->
                "Voice engine unavailable — tap sphere or swipe up."
            else -> ""
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("pure_black_orb_screen")
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { accumulatedDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        accumulatedDrag += dragAmount
                        if (accumulatedDrag < -110f) {
                            accumulatedDrag = 0f
                            onOpenCommandSheet()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .sizeIn(maxWidth = 420.dp, maxHeight = 420.dp)
                .padding(16.dp)
                .testTag("revolving_orb_touch_target")
                .pointerInput(isUltron, uiState.silenceState.isSilentMode) {
                    detectTapGestures(
                        onTap = { onTalkClick() },
                        onDoubleTap = { onStopClick() },
                        onLongPress = {
                            if (isUltron) onReturnJarvis() else onSendUltron()
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            RevolvingOrbSphere(
                voiceMode = uiState.voiceMode,
                activePersona = uiState.activePersona,
                audioLevel = telemetry.rmsNormalized
            )
        }

        AnimatedVisibility(
            visible = whisperText.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Text(
                text = whisperText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("orb_status_whisper")
            )
        }
    }
}
