package com.example.jizhang.ui.category

import kotlin.math.abs

/**
 * 局部坐标系下可拖动子项的边界框（用于 2D 流式布局与纵向列表的精准命中与防抖换位）。
 */
data class DragItemRect(
    val id: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float, pad: Float = 0f): Boolean {
        return x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad
    }
}

object SubCategoryDragHelper {

    /**
     * 长按起点命中检测：优先精确命中包含触点的子项，其次在容差范围内选择边界最近的子项。
     */
    fun hitTestItemId(
        x: Float,
        y: Float,
        rects: Collection<DragItemRect>,
        paddingPx: Float = 6f
    ): Long? {
        rects.firstOrNull { it.contains(x, y, pad = 0f) }?.let { return it.id }
        return rects
            .filter { it.contains(x, y, pad = paddingPx) }
            .minByOrNull { r ->
                val dx = when {
                    x < r.left -> r.left - x
                    x > r.right -> x - r.right
                    else -> 0f
                }
                val dy = when {
                    y < r.top -> r.top - y
                    y > r.bottom -> y - r.bottom
                    else -> 0f
                }
                dx * dx + dy * dy
            }
            ?.id
    }

    /**
     * 计算 2D FlowRow 拖动时的目标插入索引。
     * 防抖原则：
     * - 同行向右移需越过目标项中心点，同行向左移需越过目标项中心点，避免宽窄芯片互换时来回抖动；
     * - 跨行时优先命中该行内包含 pointerX 的芯片，若拖至该行末尾空白区则落在该行末尾位置。
     */
    fun findFlowDropTargetIndex(
        pointerX: Float,
        pointerY: Float,
        orderedIds: List<Long>,
        draggingId: Long,
        rectMap: Map<Long, DragItemRect>
    ): Int {
        val currentIndex = orderedIds.indexOf(draggingId)
        if (currentIndex == -1 || orderedIds.size <= 1) return currentIndex

        val currentRect = rectMap[draggingId]
        // 若指针仍落在当前占位框内，直接保持不动
        if (currentRect != null && currentRect.contains(pointerX, pointerY, pad = 2f)) {
            return currentIndex
        }

        // 先尝试直接命中其他芯片的边界
        for ((index, id) in orderedIds.withIndex()) {
            if (id == draggingId) continue
            val rect = rectMap[id] ?: continue
            if (rect.contains(pointerX, pointerY, pad = 4f)) {
                val sameRow = currentRect != null &&
                    abs(rect.centerY - currentRect.centerY) < (minOf(rect.height, currentRect.height) * 0.65f)
                if (sameRow) {
                    if (index > currentIndex && pointerX >= rect.centerX) return index
                    if (index < currentIndex && pointerX <= rect.centerX) return index
                    return currentIndex
                }
                return index
            }
        }

        // 未直接压在某个芯片上时（例如拖到某行末尾空白处或行间距）：找纵向最接近的行
        val laidOut = orderedIds.mapIndexedNotNull { idx, id ->
            rectMap[id]?.let { idx to it }
        }
        if (laidOut.isEmpty()) return currentIndex

        val minVerticalDist = laidOut.minOf { (_, r) ->
            when {
                pointerY < r.top -> r.top - pointerY
                pointerY > r.bottom -> pointerY - r.bottom
                else -> 0f
            }
        }
        // 指针离所有行太远时不强行跳动
        if (minVerticalDist > 120f) return currentIndex

        val rowTolerance = (currentRect?.height ?: 40f) * 0.6f
        val rowItems = laidOut.filter { (_, r) ->
            val vDist = when {
                pointerY < r.top -> r.top - pointerY
                pointerY > r.bottom -> pointerY - r.bottom
                else -> 0f
            }
            vDist <= minVerticalDist + rowTolerance * 0.45f
        }
        if (rowItems.isEmpty()) return currentIndex

        val lastInRow = rowItems.maxByOrNull { it.second.right }!!
        val firstInRow = rowItems.minByOrNull { it.second.left }!!

        return when {
            pointerX >= lastInRow.second.centerX -> lastInRow.first
            pointerX <= firstInRow.second.centerX -> firstInRow.first
            else -> {
                val nearest = rowItems.minByOrNull { abs(it.second.centerX - pointerX) }!!
                val targetIdx = nearest.first
                if (targetIdx == currentIndex) {
                    currentIndex
                } else {
                    val targetRect = nearest.second
                    val sameRow = currentRect != null &&
                        abs(targetRect.centerY - currentRect.centerY) < rowTolerance
                    if (sameRow) {
                        if (targetIdx > currentIndex && pointerX >= targetRect.centerX) targetIdx
                        else if (targetIdx < currentIndex && pointerX <= targetRect.centerX) targetIdx
                        else currentIndex
                    } else {
                        targetIdx
                    }
                }
            }
        }
    }

    /**
     * 纵向列表拖动时的目标索引计算。
     */
    fun findVerticalDropTargetIndex(
        pointerY: Float,
        orderedIds: List<Long>,
        draggingId: Long,
        rectMap: Map<Long, DragItemRect>
    ): Int {
        val currentIndex = orderedIds.indexOf(draggingId)
        if (currentIndex == -1 || orderedIds.size <= 1) return currentIndex

        val laidOut = orderedIds.mapIndexedNotNull { idx, id ->
            rectMap[id]?.let { idx to it }
        }
        if (laidOut.isEmpty()) return currentIndex

        if (pointerY <= laidOut.first().second.centerY) return 0
        if (pointerY >= laidOut.last().second.centerY) return orderedIds.lastIndex

        for ((index, rect) in laidOut) {
            if (index == currentIndex) continue
            if (pointerY in rect.top..rect.bottom) {
                return if (index > currentIndex && pointerY >= rect.centerY) {
                    index
                } else if (index < currentIndex && pointerY <= rect.centerY) {
                    index
                } else {
                    currentIndex
                }
            }
        }
        return currentIndex
    }

    fun <T> moveItem(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
            return list
        }
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }
}
