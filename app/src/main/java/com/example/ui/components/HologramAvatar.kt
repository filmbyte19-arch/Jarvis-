package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActivePersona
import com.example.data.VoiceMode
import com.example.ui.theme.CyanCore
import com.example.ui.theme.IceBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.SilentSlate
import com.example.ui.theme.TealPulse
import com.example.ui.theme.UltronAmber
import com.example.ui.theme.UltronEmber

@Composable
fun HologramAvatar(
    voiceMode: VoiceMode,
    audioLevel: Float,
    activePersona: ActivePersona = ActivePersona.JARVIS,
    modifier: Modifier = Modifier
) {
    val isSilent = voiceMode == VoiceMode.SILENT_MODE
    val isUltron = activePersona == ActivePersona.ULTRON
    val isSpeaking = voiceMode == VoiceMode.SPEAKING
    val isThinking = voiceMode == VoiceMode.THINKING

    val infiniteTransition = rememberInfiniteTransition(label = "hud_rings")
    val outerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSilent -> 48000
                    isThinking -> 5000
                    isUltron -> 10000
                    isSpeaking -> 9000
                    else -> 18000
                },
                easing = LinearEasing
            )
        ),
        label = "outer_rot"
    )
    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSilent -> 60000
                    isThinking -> 3800
                    isUltron -> 8000
                    else -> 13000
                },
                easing = LinearEasing
            )
        ),
        label = "inner_rot"
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSilent) 3600 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val animatedLevel by animateFloatAsState(
        targetValue = if (isSilent) 0f else audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "audio_level"
    )

    val primaryRingColor by animateColorAsState(
        targetValue = when {
            isSilent -> SilentCrimson.copy(alpha = 0.65f)
            isUltron -> UltronEmber
            isThinking -> SilentAmber
            isSpeaking -> IceBlue
            else -> CyanCore
        },
        animationSpec = tween(durationMillis = 320),
        label = "ring_primary"
    )

    val secondaryRingColor by animateColorAsState(
        targetValue = when {
            isSilent -> SilentSlate.copy(alpha = 0.35f)
            isUltron -> UltronAmber.copy(alpha = 0.80f)
            isThinking -> CyanCore.copy(alpha = 0.7f)
            else -> TealPulse.copy(alpha = 0.75f)
        },
        animationSpec = tween(durationMillis = 320),
        label = "ring_secondary"
    )

    Box(
        modifier = modifier
            .sizeIn(maxWidth = 280.dp, maxHeight = 280.dp)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = minDim / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryRingColor.copy(alpha = (0.20f + animatedLevel * 0.16f) * breathe),
                        primaryRingColor.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = center
            )

            drawCircle(
                color = primaryRingColor.copy(alpha = 0.20f),
                radius = baseRadius * 0.90f,
                center = center,
                style = Stroke(width = 1.5f)
            )

            val outerR = baseRadius * 0.90f
            val outerSize = Size(outerR * 2f, outerR * 2f)
            val outerTopLeft = Offset(center.x - outerR, center.y - outerR)
            val sweepBoost = animatedLevel * 28f
            val outerSegments = if (isUltron && !isSilent) 4 else 3
            val step = 360f / outerSegments
            for (segment in 0 until outerSegments) {
                drawArc(
                    color = primaryRingColor.copy(alpha = if (isSilent) 0.45f else 0.90f),
                    startAngle = outerRotation + segment * step,
                    sweepAngle = (if (isSilent) 28f else if (isUltron) 48f else 64f) + sweepBoost,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = outerSize,
                    style = Stroke(width = if (isSpeaking || isUltron) 4.5f else 3f, cap = StrokeCap.Round)
                )
            }

            val innerR = baseRadius * 0.81f
            val innerSize = Size(innerR * 2f, innerR * 2f)
            val innerTopLeft = Offset(center.x - innerR, center.y - innerR)
            for (segment in 0..3) {
                drawArc(
                    color = secondaryRingColor,
                    startAngle = innerRotation + segment * 90f,
                    sweepAngle = 36f + animatedLevel * 18f,
                    useCenter = false,
                    topLeft = innerTopLeft,
                    size = innerSize,
                    style = Stroke(width = 2f, cap = StrokeCap.Round)
                )
            }

            val tickOuter = baseRadius * 0.97f
            val tickInner = baseRadius * 0.94f
            for (i in 0 until 36) {
                val angleRad = Math.toRadians((i * 10.0))
                val cos = kotlin.math.cos(angleRad).toFloat()
                val sin = kotlin.math.sin(angleRad).toFloat()
                drawLine(
                    color = primaryRingColor.copy(alpha = if (i % 3 == 0) 0.48f else 0.16f),
                    start = Offset(center.x + cos * tickInner, center.y + sin * tickInner),
                    end = Offset(center.x + cos * tickOuter, center.y + sin * tickOuter),
                    strokeWidth = if (i % 3 == 0) 2f else 1f
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(34.dp)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = primaryRingColor.copy(alpha = 0.60f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            val visualKey = when {
                isSilent -> "SILENT"
                isUltron -> "ULTRON"
                else -> "JARVIS"
            }

            Crossfade(
                targetState = visualKey,
                animationSpec = tween(durationMillis = 360),
                label = "avatar_crossfade"
            ) { stateKey ->
                val resId = when (stateKey) {
                    "SILENT" -> R.drawable.img_jarvis_avatar_silent
                    "ULTRON" -> R.drawable.img_ultron_avatar
                    else -> R.drawable.img_jarvis_avatar
                }
                val preview = if (LocalInspectionMode.current) painterResource(resId) else null
                val desc = when (stateKey) {
                    "SILENT" -> stringResource(R.string.cd_avatar_silent)
                    "ULTRON" -> "Ultron holographic tactical avatar active"
                    else -> stringResource(R.string.cd_avatar_active)
                }
                AsyncImage(
                    model = resId,
                    contentDescription = desc,
                    placeholder = preview,
                    error = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (stateKey == "SILENT") 0.85f else 0.96f)
                )
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            ObsidianBg.copy(alpha = 0.55f),
                            ObsidianBg.copy(alpha = 0.90f)
                        ),
                        radius = size.minDimension / 2f
                    )
                )
            }
        }
    }
}
