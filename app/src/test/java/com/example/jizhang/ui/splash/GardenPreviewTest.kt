package com.example.jizhang.ui.splash

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.jizhang.ui.theme.JiZhangTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w405dp-h900dp-xhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GardenPreviewTest {
    @Test fun render() {
        for ((i, ratio) in listOf(.67f, .92f, 0f, 1f, null).withIndex()) {
            val dark = i % 2 == 1
            val host = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val activity = host.get()
            val inc = ratio ?: 0f
            val exp = if (ratio == null) 0f else 1f - inc
            activity.setContent {
                JiZhangTheme(darkTheme = dark) {
                    GardenEntrance(FluidSplashUiState("2026年12月", (inc*10000).toLong(), (exp*10000).toLong(), inc, exp, "流水不腐，收支自得其衡"), {})
                }
            }
            val root = activity.window.decorView
            val w = 810
            val h = 1800
            repeat(3) {
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0,0,w,h)
                shadowOf(Looper.getMainLooper()).idleFor(50, java.util.concurrent.TimeUnit.MILLISECONDS)
            }
            val bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            // Sample open water beyond the boat, across several rows of the broken reflection.
            val rows = (920..958 step 2)
            val fractions = rows.map { y ->
                (0 until w).count { x ->
                    val pixel = bitmap.getPixel(x, y)
                    android.graphics.Color.green(pixel) > android.graphics.Color.red(pixel)
                }.toFloat() / w
            }
            if (ratio != null) check(kotlin.math.abs(fractions.average() - inc) < .045) {
                "Expected $inc jade, observed " + fractions.average()
            }
            host.pause().stop().destroy()
        }
    }
}
