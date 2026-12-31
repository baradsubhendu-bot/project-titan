package com.titan.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.theme.TitanColors
import com.titan.core.voice.VoiceState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original holographic geometric orb for PROJECT TITAN.
 * Cyan/indigo orbital rings pulse according to VoiceState (no third-party eye/character art).
 */
@Composable
fun TitanOrb(
    state: VoiceState = VoiceState.IDLE,
    emergencyStopped: Boolean = false,
    size: Dp = 180.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "titanOrb")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (state == VoiceState.LISTENING) 2600 else 7200, easing = LinearEasing)),
        label = "angle",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            tween(if (state == VoiceState.SPEAKING) 420 else 1600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val primaryColor = when {
        emergencyStopped -> TitanColors.DangerRose
        state == VoiceState.LISTENING -> TitanColors.EmeraldOk
        state == VoiceState.SPEAKING -> TitanColors.CyanGlow
        state == VoiceState.PROCESSING -> TitanColors.IndigoAccent
        else -> TitanColors.CyanGlow
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseR = this.size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.35f), primaryColor.copy(alpha = 0.08f), Color.Transparent),
                    center = c,
                    radius = baseR * pulse,
                ),
                radius = baseR * pulse,
                center = c,
            )

            // Outer orbital ring with 12 original geometric ticks
            val ringR = baseR * 0.78f
            drawCircle(color = primaryColor.copy(alpha = 0.32f), radius = ringR, center = c, style = Stroke(2.5f))
            for (i in 0 until 12) {
                val rad = ((angle + i * 30f) * PI / 180.0)
                val p1 = Offset(c.x + cos(rad).toFloat() * (ringR - 8f), c.y + sin(rad).toFloat() * (ringR - 8f))
                val p2 = Offset(c.x + cos(rad).toFloat() * (ringR + 8f), c.y + sin(rad).toFloat() * (ringR + 8f))
                drawLine(primaryColor.copy(alpha = 0.65f), p1, p2, strokeWidth = 2.5f)
            }

            // Inner glowing core
            val coreR = baseR * 0.42f * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.9f), primaryColor, TitanColors.IndigoAccent.copy(alpha = 0.85f)),
                    center = c,
                    radius = coreR,
                ),
                radius = coreR,
                center = c,
            )
            drawCircle(color = primaryColor.copy(alpha = 0.65f), radius = baseR * 0.56f, center = c, style = Stroke(2f))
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
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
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
