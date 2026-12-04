package com.example.jizhang.data.durable

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID
import kotlin.math.roundToLong

@Serializable
enum class DurableCategory(val label: String, val defaultIconKey: String) {
    DIGITAL("数码电子", "phone"),
    APPLIANCE("家电家居", "appliance"),
    FASHION("服饰鞋包", "fashion"),
    TRANSPORT("出行装备", "transport"),
    HOBBY("影音外设", "audio"),
    OTHER("其他物品", "box")
}

@Serializable
enum class DurableTrackingMode(val label: String) {
    BY_DAY("按天持有"),
    BY_USE("按次使用")
}

@Serializable
enum class DurableStatus(val label: String) {
    ACTIVE("服役中"),
    RETIRED("已退役")
}

@Serializable
data class DurableItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: DurableCategory = DurableCategory.DIGITAL,
    val iconKey: String = "",
    val trackingMode: DurableTrackingMode = DurableTrackingMode.BY_DAY,
    val purchasePriceCents: Long,
    val extraCostCents: Long = 0L,
    val purchaseEpochDay: Long,
    val warrantyEndEpochDay: Long? = null,
    val targetLifespanDays: Int? = null,
    val targetUnitCostCents: Long? = null,
    val useCount: Int = 1,
    val status: DurableStatus = DurableStatus.ACTIVE,
    val retiredEpochDay: Long? = null,
    val resalePriceCents: Long = 0L,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class WarrantyState {
    NONE,
    IN_WARRANTY,
    EXPIRING_SOON,
    EXPIRED
}

data class DurableItemMetrics(
    val item: DurableItem,
    val ownedDays: Long,
    val grossCostCents: Long,
    val netCostCents: Long,
    val unitCostCents: Long,
    val unitSuffix: String,
    val paybackProgress: Float?,
    val isPaidBack: Boolean,
    val warrantyState: WarrantyState,
    val warrantyDaysRemaining: Long?
)

data class DurablePortfolioSummary(
    val activeCount: Int = 0,
    val retiredCount: Int = 0,
    val activeGrossCostCents: Long = 0L,
    val activeNetCostCents: Long = 0L,
    val activeTotalDailyCostCents: Long = 0L,
    val totalRecoveredCents: Long = 0L,
    val expiringWarrantyCount: Int = 0
)

enum class DurableSortOption(val label: String) {
    UNIT_COST_DESC("日均降序"),
    UNIT_COST_ASC("日均升序"),
    PURCHASE_NEWEST("购入最新"),
    PRICE_DESC("总价最高")
}

/**
 * 纯函数耐用品成本与生命周期计算器（零 Android 依赖，便于 100% 单元测试）。
 */
object DurableCostCalculator {
    private const val WARRANTY_SOON_DAYS = 30L

    fun evaluate(item: DurableItem, today: LocalDate): DurableItemMetrics {
        val todayEpoch = today.toEpochDay()
        val endEpoch = if (item.status == DurableStatus.RETIRED && item.retiredEpochDay != null) {
            item.retiredEpochDay
        } else {
            todayEpoch
        }
        // 包含购入当天，最少按 1 天计算，避免除零
        val ownedDays = (endEpoch - item.purchaseEpochDay + 1L).coerceAtLeast(1L)
        val grossCostCents = (item.purchasePriceCents.coerceAtLeast(0L) + item.extraCostCents.coerceAtLeast(0L))
        val resale = if (item.status == DurableStatus.RETIRED) {
            item.resalePriceCents.coerceAtLeast(0L)
        } else {
            0L
        }
        val netCostCents = (grossCostCents - resale).coerceAtLeast(0L)

        val (unitCostCents, unitSuffix) = when (item.trackingMode) {
            DurableTrackingMode.BY_DAY -> {
                val daily = (netCostCents.toDouble() / ownedDays.toDouble()).roundToLong()
                daily to "/天"
            }
            DurableTrackingMode.BY_USE -> {
                val count = item.useCount.coerceAtLeast(1)
                val perUse = (netCostCents.toDouble() / count.toDouble()).roundToLong()
                perUse to "/次"
            }
        }

        val paybackProgress: Float? = when {
            item.trackingMode == DurableTrackingMode.BY_DAY &&
                item.targetLifespanDays != null &&
                item.targetLifespanDays > 0 -> {
                (ownedDays.toFloat() / item.targetLifespanDays.toFloat()).coerceIn(0f, 1f)
            }
            item.targetUnitCostCents != null && item.targetUnitCostCents > 0L -> {
                if (unitCostCents <= item.targetUnitCostCents) {
                    1f
                } else {
                    (item.targetUnitCostCents.toFloat() / unitCostCents.toFloat()).coerceIn(0f, 1f)
                }
            }
            else -> null
        }

        val isPaidBack = paybackProgress != null && paybackProgress >= 1f

        val (warrantyState, warrantyDaysRemaining) = evaluateWarranty(item, todayEpoch)

        return DurableItemMetrics(
            item = item,
            ownedDays = ownedDays,
            grossCostCents = grossCostCents,
            netCostCents = netCostCents,
            unitCostCents = unitCostCents,
            unitSuffix = unitSuffix,
            paybackProgress = paybackProgress,
            isPaidBack = isPaidBack,
            warrantyState = warrantyState,
            warrantyDaysRemaining = warrantyDaysRemaining
        )
    }

    private fun evaluateWarranty(item: DurableItem, todayEpoch: Long): Pair<WarrantyState, Long?> {
        val endDay = item.warrantyEndEpochDay ?: return WarrantyState.NONE to null
        val diff = endDay - todayEpoch
        return when {
            diff < 0L -> WarrantyState.EXPIRED to diff
            diff <= WARRANTY_SOON_DAYS -> WarrantyState.EXPIRING_SOON to diff
            else -> WarrantyState.IN_WARRANTY to diff
        }
    }

    fun summarize(items: List<DurableItem>, today: LocalDate): DurablePortfolioSummary {
        if (items.isEmpty()) return DurablePortfolioSummary()
        val evaluated = items.map { evaluate(it, today) }
        val active = evaluated.filter { it.item.status == DurableStatus.ACTIVE }
        val retired = evaluated.filter { it.item.status == DurableStatus.RETIRED }

        val activeDailySum = active
            .filter { it.item.trackingMode == DurableTrackingMode.BY_DAY }
            .sumOf { it.unitCostCents }

        val expiringCount = active.count { it.warrantyState == WarrantyState.EXPIRING_SOON }

        return DurablePortfolioSummary(
            activeCount = active.size,
            retiredCount = retired.size,
            activeGrossCostCents = active.sumOf { it.grossCostCents },
            activeNetCostCents = active.sumOf { it.netCostCents },
            activeTotalDailyCostCents = activeDailySum,
            totalRecoveredCents = retired.sumOf { it.item.resalePriceCents.coerceAtLeast(0L) },
            expiringWarrantyCount = expiringCount
        )
    }

    fun sortMetrics(
        list: List<DurableItemMetrics>,
        sortOption: DurableSortOption
    ): List<DurableItemMetrics> = when (sortOption) {
        DurableSortOption.UNIT_COST_DESC -> list.sortedByDescending { it.unitCostCents }
        DurableSortOption.UNIT_COST_ASC -> list.sortedBy { it.unitCostCents }
        DurableSortOption.PURCHASE_NEWEST -> list.sortedByDescending { it.item.purchaseEpochDay }
        DurableSortOption.PRICE_DESC -> list.sortedByDescending { it.netCostCents }
    }
}
