package com.example.jizhang.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.jizhang.ui.theme.LocalTeaColors
import kotlin.math.sin
import kotlin.random.Random

/** Layered ink washes, fading to paper underneath the figures. */
@Composable
internal fun TeaLandscape(modifier: Modifier) {
    val dark = LocalTeaColors.current.isDark
    val paper = MaterialTheme.colorScheme.surface
    val mist = if (dark) Color(0xFF213D40) else Color(0xFFE3F2EF)
    val ink = if (dark) Color(0xFF7AC1B5) else Color(0xFF24655E)
    val sun = if (dark) Color(0xFFFFE9B4) else Color(0xFFE8A157)
    Box(modifier.drawWithCache {
        val w = size.width
        val h = minOf(size.height, 194.dp.toPx())
        val random = Random(41)
        val sky = Brush.horizontalGradient(listOf(paper, mist))
        val veil = Brush.horizontalGradient(0f to paper, 0.41f to paper, 0.80f to Color.Transparent)
        val fog = Brush.verticalGradient(0f to paper, 0.31f to Color.Transparent,
            0.59f to Color.Transparent, 0.82f to paper, endY = h)
        val light = Offset(w * 0.775f, h * 0.40f)
        val radius = minOf(w * 0.055f, h * 0.092f)
        val ridges = listOf(
            floatArrayOf(.52f, .49f, .37f, .42f, .47f, .39f, .33f, .42f, .35f),
            floatArrayOf(.64f, .54f, .50f, .44f, .53f, .49f, .46f, .40f, .45f),
            floatArrayOf(.67f, .61f, .55f, .59f, .62f, .56f, .55f, .50f, .44f),
            floatArrayOf(.74f, .70f, .68f, .65f, .66f, .64f, .60f, .58f, .52f)
        ).mapIndexed { layer, peaks ->
            val path = Path()
            path.moveTo(w * 0.3f, h)
            for (i in 0..360) {
                val t = i / 360f
                val u = t * peaks.lastIndex
                val index = u.toInt().coerceAtMost(peaks.lastIndex - 1)
                val k = u - index
                val base = peaks[index] + (peaks[index + 1] - peaks[index]) * k * k * (3 - 2 * k)
                val ripple = sin(81 * t + layer) * .009f + sin(197 * t) * .004f + random.nextFloat() * .006f
                val x = w * (.3f + .7f * t)
                val y = h * (base + ripple)
                if (layer >= 2 && t > .44f && random.nextFloat() < .22f) {
                    path.lineTo(x - 1.dp.toPx(), y)
                    path.lineTo(x, y - (1 + random.nextFloat() * 4).dp.toPx())
                }
                path.lineTo(x, y)
            }
            path.lineTo(w, h)
            path.close()
            val pigment = lerp(mist, ink, .27f + layer * .2f)
            path to Brush.verticalGradient(listOf(pigment, mist), h * (.34f + layer * .063f), h * (.55f + layer * .072f))
        }
        onDrawBehind {
            drawRect(sky)
            drawCircle(sun, radius, light)
            ridges.forEach { (path, wash) -> drawPath(path, wash) }
            drawRect(veil)
            drawRect(fog)
        }
    })
}
