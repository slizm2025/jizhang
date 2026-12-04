package com.example.jizhang.ui.category

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubCategoryDragHelperTest {

    private val twoRowRects = mapOf(
        // 第一行：窄芯片 1 (0..80), 宽芯片 2 (88..238), 芯片 3 (246..326)
        1L to DragItemRect(1L, 0f, 0f, 80f, 40f),
        2L to DragItemRect(2L, 88f, 0f, 238f, 40f),
        3L to DragItemRect(3L, 246f, 0f, 326f, 40f),
        // 第二行：芯片 4 (0..100), 芯片 5 (108..208)
        4L to DragItemRect(4L, 0f, 48f, 100f, 88f),
        5L to DragItemRect(5L, 108f, 48f, 208f, 88f)
    )

    @Test
    fun hitTestItemId_findsChipIncludingSmallTouchPadding() {
        assertEquals(1L, SubCategoryDragHelper.hitTestItemId(40f, 20f, twoRowRects.values))
        assertEquals(2L, SubCategoryDragHelper.hitTestItemId(85f, 20f, twoRowRects.values, paddingPx = 6f))
        assertNull(SubCategoryDragHelper.hitTestItemId(350f, 200f, twoRowRects.values))
    }

    @Test
    fun findFlowDropTargetIndex_preventsNarrowOverWideOscillation() {
        val ids = listOf(1L, 2L, 3L, 4L, 5L)
        // 窄芯片 1 向右拖入宽芯片 2 左半边（未过中心 163）时，不提前换位，防止抖动
        assertEquals(
            0,
            SubCategoryDragHelper.findFlowDropTargetIndex(115f, 20f, ids, draggingId = 1L, rectMap = twoRowRects)
        )
        // 越过宽芯片 2 中心点 (163) 后，稳妥换至索引 1
        assertEquals(
            1,
            SubCategoryDragHelper.findFlowDropTargetIndex(170f, 20f, ids, draggingId = 1L, rectMap = twoRowRects)
        )
    }

    @Test
    fun findFlowDropTargetIndex_supportsCrossRowAndTrailingWhitespaceDrop() {
        val ids = listOf(1L, 2L, 3L, 4L, 5L)
        // 第一行芯片 1 拖到第二行芯片 4 上方
        assertEquals(
            3,
            SubCategoryDragHelper.findFlowDropTargetIndex(45f, 68f, ids, draggingId = 1L, rectMap = twoRowRects)
        )
        // 第一行芯片 1 拖到第二行末尾右侧空白处 -> 放到末尾索引 4
        assertEquals(
            4,
            SubCategoryDragHelper.findFlowDropTargetIndex(290f, 68f, ids, draggingId = 1L, rectMap = twoRowRects)
        )
    }

    @Test
    fun findVerticalDropTargetIndex_tracksRowMidpointsAndEnds() {
        val verticalRects = mapOf(
            10L to DragItemRect(10L, 0f, 0f, 300f, 44f),
            20L to DragItemRect(20L, 0f, 45f, 300f, 89f),
            30L to DragItemRect(30L, 0f, 90f, 300f, 134f)
        )
        val ids = listOf(10L, 20L, 30L)

        // 10 向下拖未过 20 中点 (67) -> 保持 0
        assertEquals(0, SubCategoryDragHelper.findVerticalDropTargetIndex(55f, ids, 10L, verticalRects))
        // 越过 20 中点 -> 换到 1
        assertEquals(1, SubCategoryDragHelper.findVerticalDropTargetIndex(72f, ids, 10L, verticalRects))
        // 拖至底部以下 -> 换到最后一位 2
        assertEquals(2, SubCategoryDragHelper.findVerticalDropTargetIndex(160f, ids, 10L, verticalRects))
        // 30 拖至顶部以上 -> 换到首位 0
        assertEquals(0, SubCategoryDragHelper.findVerticalDropTargetIndex(5f, ids, 30L, verticalRects))
    }

    @Test
    fun moveItem_reordersAccuratelyAndHandlesBounds() {
        assertEquals(listOf("B", "C", "A"), SubCategoryDragHelper.moveItem(listOf("A", "B", "C"), 0, 2))
        assertEquals(listOf("C", "A", "B"), SubCategoryDragHelper.moveItem(listOf("A", "B", "C"), 2, 0))
        assertEquals(listOf("A", "B", "C"), SubCategoryDragHelper.moveItem(listOf("A", "B", "C"), 1, 9))
    }
}
