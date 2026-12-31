package com.titan.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.core.voice.VoiceState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ambient drifting radial aura inspired by OpenUltron's PhoneHud.
 * Pure lightweight Compose Canvas — smooth & memory-safe on 2.7 GB RAM Android 10 phones.
 */
@Composable
fun TitanAmbientAura(
    active: Boolean,
    thinking: Boolean,
    deepFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = if (deepFocus) TitanColors.AmberWarn else LocalTitanAccent.current
    val transition = rememberInfiniteTransition(label = "aura")
    val drift by transition.animateFloat(
        initialValue = -0.08f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            tween(if (thinking) 3200 else 10000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drift",
    )
    val alpha = when {
        active -> 0.42f
        thinking -> 0.34f
        else -> 0.22f
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = alpha), Color.Transparent),
                center = Offset(w * (0.35f + drift), h * 0.92f),
                radius = w * 0.95f,
            ),
            center = Offset(w * (0.35f + drift), h * 0.92f),
            radius = w * 0.95f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TitanColors.IndigoAccent.copy(alpha = alpha * 0.65f), Color.Transparent),
                center = Offset(w * (0.72f - drift), h * 0.14f),
                radius = w * 0.7f,
            ),
            center = Offset(w * (0.72f - drift), h * 0.14f),
            radius = w * 0.7f,
        )
    }
}

/**
 * Living holographic neural orb for PROJECT TITAN v3.0.
 * Lightweight 2D Canvas inspired by OpenUltron PhoneHud's core ring & sweeping arc,
 * auto-tuned via `particleCount` for low-RAM Android 10 devices (e.g. vivo 1929).
 */
@Composable
fun TitanOrb(
    state: VoiceState = VoiceState.IDLE,
    emergencyStopped: Boolean = false,
    size: Dp = 210.dp,
    rms: Float = 0f,
    style: String = "NEURAL",
    particleCount: Int = 20,
    deepFocus: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accent = LocalTitanAccent.current
    val transition = rememberInfiniteTransition(label = "titanOrb")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(
                when (state) {
                    VoiceState.PROCESSING -> 2200
                    VoiceState.LISTENING -> 4200
                    else -> 14000
                },
                easing = LinearEasing,
            ),
        ),
        label = "angle",
    )
    val arcAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "arc",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            tween(if (state == VoiceState.SPEAKING) 420 else 2200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )

    val primaryColor = when {
        emergencyStopped -> TitanColors.DangerRose
        deepFocus -> TitanColors.AmberWarn
        state == VoiceState.LISTENING -> TitanColors.EmeraldOk
        state == VoiceState.PROCESSING -> TitanColors.IndigoAccent
        else -> accent
    }
    val secondaryColor = if (state == VoiceState.PROCESSING) accent else TitanColors.IndigoAccent
    val rmsBoost = 1f + (rms.coerceIn(0f, 1f) * 0.14f)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseR = this.size.minDimension / 2f

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.36f), primaryColor.copy(alpha = 0.08f), Color.Transparent),
                    center = c,
                    radius = baseR * breathe * rmsBoost,
                ),
                radius = baseR * breathe * rmsBoost,
                center = c,
            )

            // Rotating dashed tick ring (like OpenUltron PhoneHud SVG ring)
            val ringR = baseR * 0.88f
            val ticks = if (style == "MINIMAL") 16 else 36
            for (i in 0 until ticks) {
                val rad = ((angle + i * (360f / ticks)) * PI / 180.0)
                val inner = ringR - if (i % 6 == 0) 8f else 3f
                val p1 = Offset(c.x + cos(rad).toFloat() * inner, c.y + sin(rad).toFloat() * inner)
                val p2 = Offset(c.x + cos(rad).toFloat() * ringR, c.y + sin(rad).toFloat() * ringR)
                drawLine(
                    color = primaryColor.copy(alpha = if (i % 6 == 0) 0.72f else 0.28f),
                    start = p1,
                    end = p2,
                    strokeWidth = if (i % 6 == 0) 3f else 2f,
                    cap = StrokeCap.Round,
                )
            }

            // Sweeping thinking / active arc
            if (state == VoiceState.PROCESSING || state == VoiceState.LISTENING || state == VoiceState.SPEAKING) {
                val arcR = baseR * 0.80f
                drawArc(
                    color = primaryColor.copy(alpha = 0.9f),
                    startAngle = arcAngle,
                    sweepAngle = if (state == VoiceState.PROCESSING) 85f else 135f,
                    useCenter = false,
                    topLeft = Offset(c.x - arcR, c.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
            }

            // Orbiting lightweight neural particles
            val safeParticles = particleCount.coerceIn(8, 36)
            if (style != "MINIMAL") {
                for (i in 0 until safeParticles) {
                    val phase = (angle * (if (i % 2 == 0) 1f else -1.2f) + i * (360f / safeParticles)) * PI / 180.0
                    val orbitR = baseR * (0.48f + (i % 3) * 0.085f) * rmsBoost
                    val px = c.x + cos(phase).toFloat() * orbitR
                    val py = c.y + sin(phase * if (i % 3 == 0) 1.0 else 0.85).toFloat() * orbitR
                    drawCircle(
                        color = (if (i % 2 == 0) primaryColor else Color.White).copy(alpha = 0.35f + (i % 4) * 0.14f),
                        radius = if (i % 4 == 0) 4.2f else 2.4f,
                        center = Offset(px, py),
                    )
                }
            }

            // Inner glowing core sphere
            val coreR = baseR * 0.44f * breathe * rmsBoost
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        primaryColor.copy(alpha = 0.92f),
                        secondaryColor.copy(alpha = 0.72f),
                        primaryColor.copy(alpha = 0.12f),
                    ),
                    center = Offset(c.x - coreR * 0.2f, c.y - coreR * 0.2f),
                    radius = coreR,
                ),
                radius = coreR,
                center = c,
            )

            // Counter-rotating gyroscope tool rings when thinking / driving Pilot (OpenUltron neuralOrb parity)
            if (state == VoiceState.PROCESSING || state == VoiceState.SPEAKING) {
                val gyroR = baseR * 0.66f
                drawArc(
                    color = primaryColor.copy(alpha = 0.72f),
                    startAngle = arcAngle,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(c.x - gyroR, c.y - gyroR),
                    size = Size(gyroR * 2f, gyroR * 2f),
                    style = Stroke(width = 3f, cap = StrokeCap.Round),
                )
                drawArc(
                    color = secondaryColor.copy(alpha = 0.65f),
                    startAngle = -arcAngle * 1.3f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(c.x - gyroR * 1.1f, c.y - gyroR * 1.1f),
                    size = Size(gyroR * 2.2f, gyroR * 2.2f),
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round),
                )
            }

            // Gyroscope base ring
            drawCircle(color = primaryColor.copy(alpha = 0.50f), radius = baseR * 0.58f, center = c, style = Stroke(2f))
        }
    }
}

/** Animated 4-bar equalizer shown in the dock while listening. */
@Composable
fun ListeningWaveformBars(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "bars")
    val b1 by transition.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1")
    val b2 by transition.animateFloat(1f, 0.35f, infiniteRepeatable(tween(360), RepeatMode.Reverse), label = "b2")
    val b3 by transition.animateFloat(0.4f, 0.95f, infiniteRepeatable(tween(510), RepeatMode.Reverse), label = "b3")
    val b4 by transition.animateFloat(0.85f, 0.3f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "b4")
    Row(
        modifier = modifier.height(22.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(b1, b2, b3, b4).forEach { scale ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height((22f * scale).dp)
                    .background(Color.White, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, TitanColors.GlassBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun EmergencyStopFab(
    stopped: Boolean,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onStop,
        containerColor = if (stopped) TitanColors.AmberWarn else TitanColors.DangerRose,
        contentColor = Color.White,
        modifier = modifier,
    ) {
        Icon(Icons.Default.Stop, contentDescription = "Emergency STOP")
    }
}
