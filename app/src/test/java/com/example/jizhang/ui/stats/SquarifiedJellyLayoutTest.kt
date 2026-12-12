package com.example.jizhang.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SquarifiedJellyLayoutTest {

    @Test
    fun emptyInputReturnsEmptyLayout() {
        assertTrue(computeRandomizedJellyLayout(emptyList(), 240f, 180f, seed = 0).isEmpty())
    }

    @Test
    fun eachCategoryGetsExactlyOneBlockWithExactAreaShareAndNoOverlap() {
        val items = listOf(
            JellyItemInput(1L, "AI", "🤖", 0xFF34875B.toInt(), 4500L, 45.0),
            JellyItemInput(2L, "vps", "🖥️", 0xFFC98A32.toInt(), 3000L, 30.0),
            JellyItemInput(3L, "交通", "🚇", 0xFF4285F4.toInt(), 1400L, 14.0),
            JellyItemInput(4L, "餐饮", "🍜", 0xFFE57358.toInt(), 1100L, 11.0)
        )
        val w = 240f
        val h = 190f
        val layout = computeRandomizedJellyLayout(items, w, h, seed = 7)
        // 每个类别严格对应 1 颗果冻
        assertEquals(4, layout.size)
        assertEquals(setOf(1L, 2L, 3L, 4L), layout.map { it.item.categoryId }.toSet())

        val totalArea = w * h
        var areaSum = 0f
        layout.forEach { b ->
            assertTrue(b.left >= -0.01f)
            assertTrue(b.top >= -0.01f)
            assertTrue(b.left + b.width <= w + 0.05f)
            assertTrue(b.top + b.height <= h + 0.05f)
            areaSum += b.width * b.height
        }
        assertEquals(totalArea, areaSum, 2.0f)

        val byId = layout.associateBy { it.item.categoryId }
        assertEquals(0.45f, (byId[1L]!!.width * byId[1L]!!.height) / totalArea, 0.01f)
        assertEquals(0.30f, (byId[2L]!!.width * byId[2L]!!.height) / totalArea, 0.01f)
        assertEquals(0.14f, (byId[3L]!!.width * byId[3L]!!.height) / totalArea, 0.01f)
        assertEquals(0.11f, (byId[4L]!!.width * byId[4L]!!.height) / totalArea, 0.01f)

        // 两两不重叠
        for (i in layout.indices) {
            for (j in i + 1 until layout.size) {
                val a = layout[i]
                val b = layout[j]
                val separated = (a.left + a.width <= b.left + 0.05f) ||
                    (b.left + b.width <= a.left + 0.05f) ||
                    (a.top + a.height <= b.top + 0.05f) ||
                    (b.top + b.height <= a.top + 0.05f)
                assertTrue("Blocks $i and $j overlap: $a vs $b", separated)
            }
        }
    }

    @Test
    fun smallCategoriesKeepTheirActualShareAcrossSeeds() {
        val items = listOf(9900L, 90L, 10L).mapIndexed { i, cents ->
            JellyItemInput(i.toLong(), "item", "", 0, cents, cents / 100.0)
        }
        for (seed in 0..20) {
            val blocks = computeRandomizedJellyLayout(items, 240f, 190f, seed)
            assertEquals(items.size, blocks.size)
            for (block in blocks) {
                val areaShare = block.width * block.height / (240f * 190f)
                assertEquals(block.item.totalCents / 10000f, areaShare, .00001f)
            }
        }
    }

    @Test
    fun sameSeedIsStableAndDifferentSeedsRandomizePositions() {
        val items = listOf(
            JellyItemInput(1L, "AI", "🤖", 0xFF34875B.toInt(), 4500L, 45.0),
            JellyItemInput(2L, "vps", "🖥️", 0xFFC98A32.toInt(), 3000L, 30.0),
            JellyItemInput(3L, "交通", "🚇", 0xFF4285F4.toInt(), 1400L, 14.0),
            JellyItemInput(4L, "餐饮", "🍜", 0xFFE57358.toInt(), 1100L, 11.0)
        )
        val first = computeRandomizedJellyLayout(items, 240f, 190f, seed = 42)
        val repeat = computeRandomizedJellyLayout(items, 240f, 190f, seed = 42)
        assertEquals(first, repeat)

        val different = computeRandomizedJellyLayout(items, 240f, 190f, seed = 99)
        val sigA = first.map { "${it.item.categoryId}:${it.left.toInt()},${it.top.toInt()}" }
        val sigB = different.map { "${it.item.categoryId}:${it.left.toInt()},${it.top.toInt()}" }
        assertNotEquals("Different entry seeds should place blocks in different positions", sigA, sigB)
    }
}
