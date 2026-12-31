package com.rajiya.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rajiya.ai.R
import com.rajiya.ai.ui.theme.BlueGlow
import com.rajiya.ai.ui.theme.CyanGlow
import kotlin.math.sin

@Composable
fun AiOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    micLevel: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening || isSpeaking) 550 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val ringAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isThinking) 1200 else 6000, easing = LinearEasing)
        ),
        label = "ring"
    )

    val coreColor = when {
        isListening -> CyanGlow
        isSpeaking -> Color(0xFF4FFFC8)
        isThinking -> BlueGlow
        else -> CyanGlow
    }

    Box(modifier = modifier.size(164.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(164.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseR = size.minDimension / 2.6f
            val dynamicScale = pulse + (micLevel * 0.14f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor.copy(alpha = 0.35f), Color.Transparent),
                    center = center,
                    radius = baseR * 1.65f * dynamicScale
                ),
                radius = baseR * 1.65f * dynamicScale,
                center = center
            )

            drawArc(
                color = coreColor.copy(alpha = 0.8f),
                startAngle = ringAngle,
                sweepAngle = 110f,
                useCenter = false,
                style = Stroke(width = 4f)
            )
            drawArc(
                color = BlueGlow.copy(alpha = 0.6f),
                startAngle = ringAngle + 180f,
                sweepAngle = 80f,
                useCenter = false,
                style = Stroke(width = 3f)
            )
        }
        Image(
            painter = painterResource(id = R.drawable.rajiya_avatar),
            contentDescription = "RAJIYA AI",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(118.dp)
                .graphicsLayer {
                    val sc = if (isSpeaking || isListening) pulse + micLevel * 0.08f else 1f
                    scaleX = sc
                    scaleY = sc
                }
                .clip(CircleShape)
        )
    }
}

@Composable
fun VoiceWaveform(
    active: Boolean,
    micLevel: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "phase"
    )

    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(9) { idx ->
            val h = if (active) {
                val s = ((sin(phase + idx * 0.7f) + 1f) / 2f)
                (8f + s * 14f + micLevel * 10f).coerceAtMost(28f)
            } else {
                6f
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) CyanGlow else CyanGlow.copy(alpha = 0.35f))
            )
        }
    }
}
