package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.data.ActivePersona
import com.example.data.VoiceMode
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class SpherePoint(val x: Float, val y: Float, val z: Float, val phi: Float, val theta: Float)

private val JarvisDeepBlue = Color(0xFF0066FF)
private val JarvisBrightCyan = Color(0xFF33D6FF)
private val JarvisCoreWhite = Color(0xFFE3F9FF)

private val UltronDeepRed = Color(0xFFD60D0D)
private val UltronBrightRed = Color(0xFFFF4532)
private val UltronCoreWhite = Color(0xFFFFE5E0)

/**
 * Pure Jetpack Compose 3D revolving holographic sphere.
 *
 * - Jarvis: deep electric blue / cyan sphere.
 * - Ultron: fierce crimson / red sphere.
 * - Reacts to wake activation ("Hey Jarvis" / "Hey Jarvis send Ultron"),
 *   thinking, speaking, and live microphone RMS amplitude.
 * - Calms down immediately when Strict Silence Mode ("Stop") engages.
 */
@Composable
fun RevolvingOrbSphere(
    voiceMode: VoiceMode,
    activePersona: ActivePersona,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val isSilent = voiceMode == VoiceMode.SILENT_MODE
    val isUltron = activePersona == ActivePersona.ULTRON
    val isSpeaking = voiceMode == VoiceMode.SPEAKING
    val isThinking = voiceMode == VoiceMode.THINKING
    val isListening = voiceMode == VoiceMode.ACTIVE_LISTENING

    // Smooth activation energy: 0 = calm idle/silent, 0.6 = awake/listening, 0.85 = thinking, 1.0 = speaking
    val targetActivation = when {
        isSilent -> 0f
        isSpeaking -> 1.0f
        isThinking -> 0.85f
        isListening -> 0.65f
        else -> 0.15f
    }
    val activation by animateFloatAsState(
        targetValue = targetActivation,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "orb_activation"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = if (isSilent) 0f else audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "orb_audio"
    )

    val scaleMultiplier by animateFloatAsState(
        targetValue = when {
            isSilent -> 0.88f
            isSpeaking -> 1.12f + smoothLevel * 0.08f
            isThinking -> 1.06f
            isListening -> 1.04f + smoothLevel * 0.05f
            else -> 0.96f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 140f),
        label = "orb_scale"
    )

    val primaryColor by animateColorAsState(
        targetValue = if (isUltron) UltronDeepRed else JarvisDeepBlue,
        animationSpec = tween(durationMillis = 650),
        label = "orb_primary_color"
    )
    val glowColor by animateColorAsState(
        targetValue = if (isUltron) UltronBrightRed else JarvisBrightCyan,
        animationSpec = tween(durationMillis = 650),
        label = "orb_glow_color"
    )
    val coreColor by animateColorAsState(
        targetValue = if (isUltron) UltronCoreWhite else JarvisCoreWhite,
        animationSpec = tween(durationMillis = 650),
        label = "orb_core_color"
    )

    // Precompute evenly distributed Fibonacci sphere lattice points once
    val latticePoints = remember {
        val count = 260
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        List(count) { i ->
            val y = 1f - (i.toFloat() / (count - 1f)) * 2f
            val radiusAtY = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            val x = cos(theta) * radiusAtY
            val z = sin(theta) * radiusAtY
            val phi = acos(y.coerceIn(-1f, 1f))
            SpherePoint(x, y, z, phi, theta)
        }
    }

    // Continuous smooth frame-driven rotation whose angular speed accelerates on activation
    var angleY by remember { mutableFloatStateOf(0f) }
    var angleX by remember { mutableFloatStateOf(0.28f) }
    var ripplePhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    val speedBoost = 0.28f + activation * 1.35f + smoothLevel * 0.9f
                    angleY += dt * speedBoost
                    angleX = 0.24f + sin(angleY * 0.35f) * (0.14f + activation * 0.10f)
                    ripplePhase += dt * (1.2f + activation * 2.8f + smoothLevel * 2.0f)
                }
                lastNanos = nanos
            }
        }
    }

    val desc = when {
        isSilent && isUltron -> "Ultron red sphere in calm silent standby"
        isSilent -> "Jarvis blue sphere in calm silent standby"
        isUltron -> "Ultron red sphere actively revolving"
        else -> "Jarvis blue sphere actively revolving"
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = desc }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = (size.minDimension * 0.31f) * scaleMultiplier
        val energy = (activation * 0.7f + smoothLevel * 0.55f).coerceIn(0f, 1.3f)

        // 1. Wide atmospheric halo against pure black
        val haloAlpha = (0.16f + activation * 0.24f + smoothLevel * 0.12f).coerceIn(0.10f, 0.52f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = haloAlpha),
                    primaryColor.copy(alpha = haloAlpha * 0.45f),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius * (1.95f + energy * 0.35f)
            ),
            radius = baseRadius * (1.95f + energy * 0.35f),
            center = center
        )

        // 2. Expanding activation pulse rings (visible when awake/listening/speaking)
        if (activation > 0.08f) {
            for (r in 0..1) {
                val p = ((ripplePhase * 0.28f + r * 0.5f) % 1f)
                val ringRadius = baseRadius * (1.02f + p * 0.68f)
                val ringAlpha = ((1f - p) * (0.28f + smoothLevel * 0.24f) * activation).coerceIn(0f, 0.6f)
                drawCircle(
                    color = glowColor.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 1.6f + (1f - p) * 2.2f)
                )
            }
        }

        // 3. Soft translucent inner sphere body
        val bodyAlpha = 0.20f + activation * 0.22f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreColor.copy(alpha = bodyAlpha * 0.85f),
                    glowColor.copy(alpha = bodyAlpha * 0.55f),
                    primaryColor.copy(alpha = bodyAlpha * 0.28f),
                    Color.Transparent
                ),
                center = Offset(center.x - baseRadius * 0.12f, center.y - baseRadius * 0.12f),
                radius = baseRadius * 1.05f
            ),
            radius = baseRadius * 1.02f,
            center = center
        )

        // 4. Revolving 3D tilted meridian / orbital rings
        drawTiltedOrbitRing(
            center = center,
            radius = baseRadius * 1.04f,
            tiltX = angleX + 0.55f,
            rotY = angleY * 0.9f,
            color = glowColor.copy(alpha = (0.22f + activation * 0.40f).coerceAtMost(0.75f)),
            strokeWidth = 1.6f + activation * 1.1f
        )
        drawTiltedOrbitRing(
            center = center,
            radius = baseRadius * 1.14f,
            tiltX = -angleX + 1.05f,
            rotY = -angleY * 0.65f,
            color = primaryColor.copy(alpha = (0.18f + activation * 0.34f).coerceAtMost(0.62f)),
            strokeWidth = 1.2f + activation * 0.9f
        )
        drawTiltedOrbitRing(
            center = center,
            radius = baseRadius * 0.82f,
            tiltX = 0.85f,
            rotY = angleY * 1.35f,
            color = coreColor.copy(alpha = (0.10f + activation * 0.28f).coerceAtMost(0.45f)),
            strokeWidth = 1.1f
        )

        // 5. 3D Fibonacci Particle Lattice (perspective projected + depth-shaded)
        val cosY = cos(angleY)
        val sinY = sin(angleY)
        val cosX = cos(angleX)
        val sinX = sin(angleX)

        val projected = ArrayList<Pair<Float, Triple<Float, Float, Float>>>(latticePoints.size)
        for (pt in latticePoints) {
            val wave = if (activation > 0.04f) {
                sin(pt.phi * 5f + ripplePhase) * cos(pt.theta * 3f - ripplePhase * 0.7f) *
                    (0.03f + activation * 0.055f + smoothLevel * 0.09f)
            } else {
                0f
            }
            val rScale = 1f + wave
            val px = pt.x * rScale
            val py = pt.y * rScale
            val pz = pt.z * rScale

            // Rotate around Y then X
            val x1 = px * cosY + pz * sinY
            val z1 = -px * sinY + pz * cosY
            val y2 = py * cosX - z1 * sinX
            val z2 = py * sinX + z1 * cosX

            val persp = 2.65f / (2.65f - z2)
            val sx = center.x + x1 * baseRadius * persp
            val sy = center.y + y2 * baseRadius * persp
            projected.add(z2 to Triple(sx, sy, persp))
        }

        // Draw back-to-front for natural volumetric depth
        projected.sortBy { it.first }

        for ((z, coords) in projected) {
            val (sx, sy, persp) = coords
            val depthNorm = ((z + 1.1f) / 2.2f).coerceIn(0f, 1f)
            val alpha = (0.10f + depthNorm * (0.48f + activation * 0.42f)).coerceIn(0.08f, 0.96f)
            val dotRadius = (1.3f + depthNorm * (2.6f + activation * 1.3f + smoothLevel * 1.2f)) * persp * 0.78f

            val dotColor = when {
                depthNorm > 0.80f && activation > 0.35f -> coreColor.copy(alpha = alpha)
                depthNorm > 0.45f -> glowColor.copy(alpha = alpha)
                else -> primaryColor.copy(alpha = alpha * 0.75f)
            }

            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(sx, sy)
            )
        }

        // 6. Luminous inner nucleus core
        val nucleusRadius = baseRadius * (0.16f + activation * 0.14f + smoothLevel * 0.10f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreColor.copy(alpha = 0.55f + activation * 0.42f),
                    glowColor.copy(alpha = 0.32f + activation * 0.38f),
                    Color.Transparent
                ),
                center = center,
                radius = nucleusRadius * 2.1f
            ),
            radius = nucleusRadius * 2.1f,
            center = center
        )
    }
}

private fun DrawScope.drawTiltedOrbitRing(
    center: Offset,
    radius: Float,
    tiltX: Float,
    rotY: Float,
    color: Color,
    strokeWidth: Float
) {
    val segments = 72
    val cosX = cos(tiltX)
    val sinX = sin(tiltX)
    val cosY = cos(rotY)
    val sinY = sin(rotY)
    val path = Path()

    for (i in 0..segments) {
        val t = (i.toFloat() / segments.toFloat()) * (2f * PI.toFloat())
        val x = cos(t)
        val y = sin(t)
        val z = 0f

        val x1 = x * cosY + z * sinY
        val z1 = -x * sinY + z * cosY
        val y2 = y * cosX - z1 * sinX
        val z2 = y * sinX + z1 * cosX

        val persp = 2.65f / (2.65f - z2)
        val sx = center.x + x1 * radius * persp
        val sy = center.y + y2 * radius * persp

        if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
