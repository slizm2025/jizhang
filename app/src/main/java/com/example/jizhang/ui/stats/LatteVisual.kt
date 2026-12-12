package com.example.jizhang.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.theme.LocalTeaColors

@Composable
internal fun LatteVisual(fraction: Float, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalTeaColors.current.isDark
    val progress by animateFloatAsState(fraction.coerceIn(0f, 1f),
        tween(if (LocalReducedMotion.current) 0 else 380), label = "latteShare")
    val porcelain = if (dark) Color(0xFFB6D2CA) else Color(0xFFE3EDE6)
    val cream = Color(0xFFFFF4D9)
    Canvas(modifier) {
        val unit = size.minDimension / 112f
        if (unit <= 0f) return@Canvas
        withTransform({
            translate(center.x, center.y)
            scale(unit, unit, Offset.Zero)
        }) {
            drawCircle(accent.copy(alpha = .13f), 52f, Offset.Zero, style = Stroke(4f))
            if (progress > 0f) {
                drawArc(accent, -90f, 360f * progress, false, Offset(-52f, -52f), Size(104f, 104f),
                    style = Stroke(4f, cap = if (progress in 0.025f..0.975f) StrokeCap.Round else StrokeCap.Butt))
            }
            drawCircle(Brush.linearGradient(listOf(Color.White, porcelain), Offset(-30f,-46f), Offset(34f,42f)), 46f, Offset.Zero)
            drawCircle(Color(0x24283D37), 36f, Offset(1f, 3f))
            drawPath(Path().apply {
                moveTo(30f, 5f)
                cubicTo(52f, 11f, 39f, 32f, 24f, 19f)
            }, Color.White, style = Stroke(6f))
            drawCircle(Color.White, 35f, Offset.Zero)
            drawCircle(Color(0xFFD6C5AC), 31.5f, Offset.Zero)
            if (fraction <= 0f) {
                drawCircle(porcelain, 30f, Offset.Zero)
                return@withTransform
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFD99D5B), Color(0xFFA55C2F), Color(0xFFE9B273)),
                Offset.Zero, 31f), 31f, Offset.Zero)
            // Paired foam leaves along the pour, tapering into a small heart.
            for (side in listOf(-1f, 1f)) {
                for (i in 0..3) {
                    val y = 18f - i * 5.5f
                    val x = side * (22f - i * 3f)
                    drawPath(Path().apply {
                        moveTo(0f, y)
                        cubicTo(x * .65f, y - 1f, x, y - 8f, x, y - 16f)
                        cubicTo(x * .65f, y - 7f, x * .4f, y - 10f, 0f, y)
                    }, cream)
                }
            }
            drawPath(Path().apply {
                moveTo(0f, -4f)
                cubicTo(-18f, -16f, -6f, -24f, 0f, -17f)
                cubicTo(6f, -24f, 18f, -16f, 0f, -4f)
            }, cream)
            drawLine(cream, Offset(0f,-7f), Offset(0f,22f), 1.5f, StrokeCap.Round)
        }
    }
}
