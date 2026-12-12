package com.example.jizhang.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.example.jizhang.ui.common.LocalReducedMotion
import kotlin.math.sin
import kotlin.random.Random

internal fun lakeMist(dark: Boolean) = if (dark) Color(0xFF304957) else Color(0xFFF1F7F5)

@Composable
internal fun FluidSplashCanvas(dark: Boolean, incomeShare: Float?, modifier: Modifier, onWaterClick: () -> Unit) {
    val reduced = LocalReducedMotion.current
    var touch by remember { mutableStateOf<Offset?>(null) }
    val wave = remember { Animatable(1f) }
    LaunchedEffect(touch, reduced) {
        if (touch != null && !reduced) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(1050))
            touch = null
        }
    }
    Box(modifier.semantics { onClick("轻触湖面") { onWaterClick(); true } }
        .pointerInput(reduced) { detectTapGestures { touch = it; onWaterClick() } }
        .pointerInput(reduced) {
            if (!reduced) detectHorizontalDragGestures { change, _ -> touch = change.position }
        }
        .drawWithCache {
            val w = size.width
            val h = size.height
            val base = lakeMist(dark)
            val sky = if (dark) Color(0xFF263D54) else Color(0xFFE6F2F5)
            val haze = if (dark) Color(0xFF829DA6) else Color(0xFFFFF2D7)
            val ridge = if (dark) Color(0xFF2C5162) else Color(0xFF55877F)
            val light = if (dark) Color(0xFFFFF2CA) else Color(0xFFFFB37E)
            val wash = Brush.verticalGradient(0f to sky, .47f to haze, .63f to lerp(haze, ridge, .27f), .92f to base)
            val random = Random(185)
            val sun = Offset(.68f * w, .369f * h)
            val radius = minOf(w * .088f, h * .071f)
            val sunlight = Brush.verticalGradient(listOf(lerp(light, Color.White, .52f), light),
                sun.y - radius, sun.y + radius)
            val waterline = .57f * h
            val jade = if (dark) Color(0xFF367C7D) else Color(0xFF81BEB4)
            val amber = if (dark) Color(0xFFC59258) else Color(0xFFF4C284)
            val split = incomeShare?.coerceIn(0f, 1f)
            val ink = if (dark) Color(0xFF1B3542) else Color(0xFF305D5A)
            val layers = listOf(
                listOf(32,36,33,39,35,37,41,43,40,42,41,37,38,32,35),
                listOf(42,38,41,43,40,44,45,45,43,46,44,41,44,40,38),
                listOf(42,43,46,45,48,50,48,51,49,47,49,47,43,46,44),
                listOf(45,48,49,50,53,54,55,54,53,51,52,50,48,47,44)
            ).mapIndexed { layer, heights ->
                val end = if (layer == 3) waterline else (.49f + layer * .03f) * h
                val path = Path().apply {
                    moveTo(0f, end)
                    for (i in 0..620) {
                        val t = i / 620f
                        val u = t * heights.lastIndex
                        val k = u.toInt().coerceAtMost(heights.lastIndex - 1)
                        val a = u - k
                        val y = (heights[k] + (heights[k+1] - heights[k]) * a * a * (3 - 2 * a)) / 100f
                        val edge = sin(94*t + layer)*.003f + sin(221*t)*.0017f + random.nextFloat()*.003f
                        lineTo(t*w, (y + edge)*h)
                        if (layer >= 2 && random.nextFloat() < .22f) lineTo(t*w, (y + edge - random.nextFloat()*.009f)*h)
                    }
                    lineTo(w, end)
                    close()
                }
                val pigment = lerp(haze, ridge, .28f + layer * .21f)
                path to Brush.verticalGradient(listOf(pigment, lerp(haze, ridge, .27f)), end - .105f*h, end)
            }
            // Thin, staggered washes break up the boundary without changing its mean position.
            val water = List(155) { i ->
                val t = i / 155f
                val wobble = (random.nextFloat() - .5f) * .039f + .012f * sin(t * 24)
                val x = if (split == null) w else w * (split + wobble * minOf(1f, split * 22, (1 - split) * 22))
                val y = waterline + t * .43f * h
                val opacity = (.36f + .61f * sin(t * 3.14f) + random.nextFloat() * .08f).coerceAtMost(1f)
                val feather = if (split == null) 0f else w * minOf(.049f, split * .4f, (1f - split) * .4f)
                val pigment = when {
                    split == null -> Brush.horizontalGradient(listOf(ridge, ridge))
                    split == 0f -> Brush.horizontalGradient(listOf(amber, amber))
                    split == 1f -> Brush.horizontalGradient(listOf(jade, jade))
                    else -> Brush.horizontalGradient(listOf(jade, amber), x - feather, x + feather)
                }
                Triple(pigment, y, opacity)
            }
            val ripples = List(380) {
                val t = random.nextFloat()
                val start = Offset(random.nextFloat() * w, waterline + t * .37f * h)
                start to start + Offset((.009f + random.nextFloat() * .08f) * w, 0f)
            }
            val cape = Path().apply {
                moveTo(0f, .497f*h)
                cubicTo(.15f*w,.556f*h,.18f*w,.59f*h,.39f*w,.602f*h)
                quadraticTo(.3f*w,.622f*h,0f,.627f*h)
                close()
            }
            val veil = Brush.verticalGradient(listOf(base.copy(alpha = 0f), base), .74f*h, .99f*h)
            onDrawBehind {
                drawRect(wash)
                drawCircle(sunlight, radius, sun)
                layers.forEach { (path, brush) -> drawPath(path,brush) }
                clipRect(top = waterline) {
                    withTransform({ scale(1f, -.78f, Offset(0f,waterline)) }) {
                        layers.forEach { (path, brush) -> drawPath(path,brush,alpha = .42f) }
                    }
                    water.forEach { (pigment, y, alpha) ->
                        drawRect(pigment, Offset(0f, y), Size(w, .43f*h/155 + 1f), alpha)
                    }
                    ripples.forEachIndexed { i,(a,b) ->
                        val glint = kotlin.math.abs((a.x+b.x)/2 - sun.x) < .075f*w
                        val tint = if (glint) light.copy(alpha = .59f) else if (i%3 == 0) ink.copy(alpha = .10f) else haze.copy(alpha = .25f)
                        drawLine(tint,a,b,h * if (glint) .0028f else .0015f,StrokeCap.Round)
                    }
                }
                drawPath(cape, Brush.verticalGradient(listOf(ridge,ink),.51f*h,.625f*h))
                shorePines(Offset(w*.14f,h*.575f), minOf(w,h)*.15f,ink)
                drawRect(veil)
                if (split != null) {
                    val beam = minOf(w*.145f,h*.11f)
                    val margin = beam * .76f
                    val x = (split * w).coerceIn(margin, w - margin)
                    sailboat(Offset(x,h*.766f),beam,ink,if (dark) Color(0xFFF8D494) else Color(0xFFFFF3D5))
                }
            }
        }) {
        if (!reduced) Canvas(Modifier.fillMaxSize()) {
            val point = touch ?: return@Canvas
            val t = wave.value
            val at = Offset(point.x, point.y.coerceIn(.64f*size.height,.89f*size.height))
            repeat(3) { i ->
                val r = size.width * (.025f + .18f*t - .022f*i)
                if (r > 0f) drawOval(Color.White.copy(alpha = .72f*(1-t)), at - Offset(r,r*.18f),
                    Size(2*r,r*.36f), style = Stroke(size.width*.003f))
            }
        }
    }
}

private fun DrawScope.sailboat(origin: Offset, beam: Float, ink: Color, silk: Color) {
    withTransform({
        translate(origin.x, origin.y)
        scale(beam / 100, beam / 100, Offset.Zero)
    }) {
        for (i in 0..9) {
            val y = 6f + i * 3.2f
            val drift = sin(i * 3.7f) * 6f
            drawLine(if (i < 2) ink.copy(alpha = .35f) else silk.copy(alpha = .40f - i*.035f),
                Offset(drift - 35 + i * 3,y), Offset(drift + 38 - i * 2,y),2f,StrokeCap.Round)
        }
        val hull = Path().apply {
            moveTo(-50f,-11f)
            quadraticTo(-4f,-3f,50f,-14f)
            quadraticTo(44f,-4f,29f,1f)
            lineTo(-34f,1f)
            close()
        }
        drawPath(hull,ink)
        drawLine(ink,Offset(-4f,-92f),Offset(-4f,-5f),2f)
        val sail = Path().apply {
            moveTo(-7f,-87f)
            quadraticTo(-42f,-60f,-39f,-19f)
            lineTo(-7f,-13f)
            close()
            moveTo(-1f,-75f)
            quadraticTo(6f,-41f,33f,-21f)
            lineTo(-1f,-15f)
            close()
        }
        drawPath(sail,silk)
        for (i in 0..3) {
            val y = -65f + i * 14f
            drawLine(ink.copy(alpha = .26f),Offset(-24f-i*4,y-2),Offset(-7f,y),1.2f)
        }
        val flag = Path().apply {
            moveTo(-4f,-92f)
            lineTo(-25f,-88f)
            lineTo(-4f,-84f)
            close()
        }
        drawPath(flag,Color(0xFFB54F35))
    }
}

private fun DrawScope.shorePines(origin: Offset, width: Float, ink: Color) {
    withTransform({
        translate(origin.x, origin.y)
        scale(width / 100, width / 100, Offset.Zero)
    }) {
        val random = Random(27)
        for (i in 0..6) {
            val x = -82f + i * 21f
            val y = -12f + i * 3.6f
            val height = 22f + random.nextFloat()*38f
            drawLine(ink, Offset(x,y+14), Offset(x,y-height), 1.5f)
            for (j in 1..18) {
                val cy = y - height + height*j*.046f
                val half = j*.53f + random.nextFloat()*3.2f
                drawLine(ink, Offset(x-half,cy+2), Offset(x,cy-3), 2.8f, StrokeCap.Round)
                drawLine(ink, Offset(x+half,cy+3), Offset(x,cy-3), 2.8f, StrokeCap.Round)
            }
        }
    }
}
