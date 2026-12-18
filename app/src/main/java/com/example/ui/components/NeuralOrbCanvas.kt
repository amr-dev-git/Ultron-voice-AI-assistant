package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.UltronAmber
import com.example.ui.theme.UltronCrimson
import com.example.ui.theme.UltronCyan
import com.example.ui.theme.UltronEmerald
import com.example.ui.theme.UltronRoseGlow

enum class OrbVisualState {
    IDLE,
    LISTENING,
    THINKING_LOCAL,
    THINKING_CLOUD,
    EXECUTING_TOOL,
    SPEAKING,
    ERROR
}

@Composable
fun NeuralOrbCanvas(
    state: OrbVisualState,
    size: Dp = 156.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ultron_orb")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    OrbVisualState.LISTENING, OrbVisualState.SPEAKING -> 4500
                    OrbVisualState.THINKING_CLOUD, OrbVisualState.THINKING_LOCAL -> 3200
                    else -> 12000
                },
                easing = LinearEasing
            )
        ),
        label = "orb_rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    OrbVisualState.SPEAKING, OrbVisualState.LISTENING -> 620
                    OrbVisualState.THINKING_CLOUD -> 900
                    else -> 2100
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val accent = when (state) {
        OrbVisualState.IDLE -> UltronCrimson
        OrbVisualState.LISTENING -> UltronRoseGlow
        OrbVisualState.THINKING_LOCAL -> UltronEmerald
        OrbVisualState.THINKING_CLOUD -> UltronCyan
        OrbVisualState.EXECUTING_TOOL -> UltronAmber
        OrbVisualState.SPEAKING -> UltronRoseGlow
        OrbVisualState.ERROR -> UltronCrimson
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("neural_orb_button")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = minOf(this.size.width, this.size.height) / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.34f),
                        accent.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * pulse.coerceAtMost(1f)
                ),
                radius = maxR,
                center = center
            )

            rotate(degrees = rotation, pivot = center) {
                drawArc(
                    color = accent.copy(alpha = 0.85f),
                    startAngle = 0f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - maxR * 0.88f, center.y - maxR * 0.88f),
                    size = androidx.compose.ui.geometry.Size(maxR * 1.76f, maxR * 1.76f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent.copy(alpha = 0.45f),
                    startAngle = 180f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(center.x - maxR * 0.88f, center.y - maxR * 0.88f),
                    size = androidx.compose.ui.geometry.Size(maxR * 1.76f, maxR * 1.76f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            rotate(degrees = -rotation * 0.7f, pivot = center) {
                drawCircle(
                    color = accent.copy(alpha = 0.25f),
                    radius = maxR * 0.74f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        Image(
            painter = painterResource(id = R.drawable.ic_ultron_core_1797199823774),
            contentDescription = "Tap Neural Core to speak",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.62f)
                .clip(CircleShape)
        )
    }
}
