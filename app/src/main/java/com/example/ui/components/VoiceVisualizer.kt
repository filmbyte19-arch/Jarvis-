package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.example.data.ActivePersona
import com.example.data.VoiceMode
import com.example.ui.theme.CyanCore
import com.example.ui.theme.IceBlue
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.UltronEmber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VoiceVisualizer(
    voiceMode: VoiceMode,
    audioLevel: Float,
    activePersona: ActivePersona = ActivePersona.JARVIS,
    modifier: Modifier = Modifier
) {
    val isSilent = voiceMode == VoiceMode.SILENT_MODE
    val isUltron = activePersona == ActivePersona.ULTRON
    val isSpeaking = voiceMode == VoiceMode.SPEAKING
    val isThinking = voiceMode == VoiceMode.THINKING

    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSpeaking -> 900
                    isThinking -> 1400
                    else -> 2200
                },
                easing = LinearEasing
            )
        ),
        label = "phase"
    )

    val barColor by animateColorAsState(
        targetValue = when {
            isSilent -> SilentCrimson.copy(alpha = 0.45f)
            isUltron -> UltronEmber
            isThinking -> SilentAmber
            isSpeaking -> IceBlue
            else -> CyanCore
        },
        animationSpec = tween(durationMillis = 280),
        label = "wave_color"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        val barCount = 29
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.46f).coerceAtLeast(3f)
        val centerY = size.height / 2f
        val maxHalfHeight = size.height * 0.44f

        for (i in 0 until barCount) {
            val normalizedPos = (i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
            val envelope = (1f - normalizedPos * normalizedPos).coerceAtLeast(0.14f)

            val dynamicAmp = when {
                isSilent -> 0.08f
                isSpeaking -> {
                    val w1 = abs(sin(phase + i * 0.42f))
                    val w2 = abs(sin(phase * 1.6f - i * 0.28f))
                    ((w1 * 0.65f + w2 * 0.35f) * 0.85f + 0.15f)
                }
                isThinking -> {
                    val pulse = abs(sin(phase + i * 0.30f))
                    pulse * 0.55f + 0.16f
                }
                else -> {
                    val base = abs(sin(phase + i * 0.35f)) * 0.22f + 0.12f
                    (base + audioLevel * 0.72f).coerceIn(0.12f, 1f)
                }
            }

            val halfHeight = (maxHalfHeight * envelope * dynamicAmp).coerceAtLeast(2.5f)
            val x = i * spacing + (spacing - barWidth) / 2f

            drawRoundRect(
                color = barColor.copy(alpha = (0.38f + envelope * 0.62f).coerceAtMost(1f)),
                topLeft = Offset(x, centerY - halfHeight),
                size = Size(barWidth, halfHeight * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
