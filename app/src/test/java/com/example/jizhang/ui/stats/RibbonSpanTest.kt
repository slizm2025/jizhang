package com.example.jizhang.ui.stats

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RibbonSpanTest {
    private val span = RibbonSpan(0f, 100f)
    private val first = SankeyNode("first", "", 1, Color.Black)
    private val second = SankeyNode("second", "", 1, Color.Black)

    @Test fun narrowCurvedRibbonUsesTheDrawnBezier() {
        val ribbons = listOf(SankeySegmentLayout(first, 0f, 1f, 100f, 101f))
        // t = .25 gives x = 28.5625 and top = 15.625, not smoothstep(x / 100).
        assertEquals(first, span.hit(28.5625f, 16f, ribbons, 0f))
    }

    @Test fun exactHitBeatsToleranceAndGapsUseNearestEdge() {
        val ribbons = listOf(SankeySegmentLayout(first, 0f, 5f, 0f, 5f),
            SankeySegmentLayout(second, 7f, 8f, 7f, 8f))
        assertEquals(second, span.hit(50f, 7.2f, ribbons, 3f))
        assertEquals(second, span.hit(50f, 6.6f, ribbons, 3f))
        assertNull(span.hit(50f, 15f, ribbons, 3f))
    }
}
