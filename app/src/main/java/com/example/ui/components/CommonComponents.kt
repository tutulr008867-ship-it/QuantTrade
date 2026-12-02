package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalTradingColors

@Composable
fun QuantLogo(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp
) {
    val tc = LocalTradingColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(tc.cardElevated, tc.card)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(tc.cyan.copy(alpha = 0.7f), tc.turquoise.copy(alpha = 0.4f))
                ),
                shape = RoundedCornerShape(16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.65f)) {
            val w = this.size.width
            val h = this.size.height

            // Minimalist geometric Q ring + ascending candle pulse
            drawArc(
                brush = Brush.sweepGradient(listOf(tc.cyan, tc.turquoise, tc.blue, tc.cyan)),
                startAngle = 35f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(w * 0.1f, h * 0.1f),
                size = Size(w * 0.8f, h * 0.8f),
                style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
            )

            // Tail of Q / ascending vector
            drawLine(
                color = tc.cyan,
                start = Offset(w * 0.56f, h * 0.56f),
                end = Offset(w * 0.88f, h * 0.88f),
                strokeWidth = w * 0.11f,
                cap = StrokeCap.Round
            )

            // Center mini candlestick bar
            drawRoundRect(
                color = tc.bullGreen,
                topLeft = Offset(w * 0.43f, h * 0.34f),
                size = Size(w * 0.14f, h * 0.30f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawLine(
                color = tc.bullGreen,
                start = Offset(w * 0.50f, h * 0.24f),
                end = Offset(w * 0.50f, h * 0.72f),
                strokeWidth = w * 0.05f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun LiveStatusPill(
    isLive: Boolean,
    sourceLabel: String,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val badgeColor = if (isLive) tc.bullGreen else tc.amber
    val text = if (isLive) stringResource(R.string.live_mode_badge) else stringResource(R.string.demo_mode_badge)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(badgeColor.copy(alpha = 0.14f))
            .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = if (isLive) pulseAlpha else 0.95f))
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SparklineChart(
    values: List<Double>,
    isBullish: Boolean,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val strokeColor = if (isBullish) tc.bullGreen else tc.bearRed

    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minVal = values.minOrNull() ?: return@Canvas
        val maxVal = values.maxOrNull() ?: return@Canvas
        val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0

        val path = Path()
        val fillPath = Path()
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        values.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = size.height - ((value - minVal) / span).toFloat() * (size.height * 0.85f) - size.height * 0.075f
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.25f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
