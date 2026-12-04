package com.example.jizhang.data.durable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DurableCostCalculatorTest {

    @Test
    fun evaluate_byDayCalculatesOwnedDaysDailyCostAndPayback() {
        val today = LocalDate.of(2026, 12, 4)
        val purchaseDate = today.minusDays(599) // 包含当天共 600 天
        val phone = DurableItem(
            id = "phone-1",
            name = "主力手机",
            purchasePriceCents = 600_000L, // ¥6000
            purchaseEpochDay = purchaseDate.toEpochDay(),
            targetLifespanDays = 1000,
            warrantyEndEpochDay = today.plusDays(15).toEpochDay()
        )

        val metrics = DurableCostCalculator.evaluate(phone, today)
        assertEquals(600L, metrics.ownedDays)
        assertEquals(600_000L, metrics.grossCostCents)
        assertEquals(1_000L, metrics.unitCostCents) // ¥10.00/天
        assertEquals("/天", metrics.unitSuffix)
        assertEquals(0.6f, metrics.paybackProgress ?: 0f, 0.001f)
        assertFalse(metrics.isPaidBack)
        assertEquals(WarrantyState.EXPIRING_SOON, metrics.warrantyState)
        assertEquals(15L, metrics.warrantyDaysRemaining)
    }

    @Test
    fun evaluate_retiredWithResaleAndExtraCostLocksFinalNetCost() {
        val today = LocalDate.of(2026, 12, 4)
        val purchaseDate = LocalDate.of(2024, 1, 1)
        val retiredDate = purchaseDate.plusDays(399) // 服役 400 天
        val laptop = DurableItem(
            id = "laptop-1",
            name = "MacBook",
            purchasePriceCents = 1_000_000L, // ¥10000
            extraCostCents = 100_000L,       // 维修/配件 ¥1000
            purchaseEpochDay = purchaseDate.toEpochDay(),
            status = DurableStatus.RETIRED,
            retiredEpochDay = retiredDate.toEpochDay(),
            resalePriceCents = 500_000L,     // 二手回血 ¥5000
            targetLifespanDays = 365
        )

        val metrics = DurableCostCalculator.evaluate(laptop, today)
        assertEquals(400L, metrics.ownedDays)
        assertEquals(1_100_000L, metrics.grossCostCents)
        assertEquals(600_000L, metrics.netCostCents) // 10000 + 1000 - 5000 = 6000
        assertEquals(1_500L, metrics.unitCostCents)  // 6000 / 400 = ¥15.00/天
        assertTrue(metrics.isPaidBack)
    }

    @Test
    fun evaluate_byUseDividesByUseCountAndPortfolioExcludesFromDailySum() {
        val today = LocalDate.of(2026, 12, 4)
        val camera = DurableItem(
            id = "cam-1",
            name = "微单相机",
            trackingMode = DurableTrackingMode.BY_USE,
            purchasePriceCents = 500_000L,
            purchaseEpochDay = today.minusDays(100).toEpochDay(),
            useCount = 25
        )
        val phone = DurableItem(
            id = "phone-2",
            name = "备用机",
            trackingMode = DurableTrackingMode.BY_DAY,
            purchasePriceCents = 200_000L,
            purchaseEpochDay = today.minusDays(99).toEpochDay() // 100天 -> ¥20/天
        )

        val camMetrics = DurableCostCalculator.evaluate(camera, today)
        assertEquals(20_000L, camMetrics.unitCostCents) // ¥200/次
        assertEquals("/次", camMetrics.unitSuffix)

        val summary = DurableCostCalculator.summarize(listOf(camera, phone), today)
        assertEquals(2, summary.activeCount)
        assertEquals(0, summary.retiredCount)
        assertEquals(700_000L, summary.activeGrossCostCents)
        // 总日均仅汇总按天持有物品，不把按次成本误加进日均
        assertEquals(2_000L, summary.activeTotalDailyCostCents)
    }

    @Test
    fun evaluate_activeItemIgnoresStaleResalePriceAfterReactivation() {
        val today = LocalDate.of(2026, 12, 4)
        val reactivated = DurableItem(
            id = "item-reactivated",
            name = "耳机",
            purchasePriceCents = 100_000L,
            purchaseEpochDay = today.minusDays(99).toEpochDay(),
            status = DurableStatus.ACTIVE,
            resalePriceCents = 40_000L // 即使旧数据残留回血价，服役中也绝不应抵扣或计入回血
        )

        val metrics = DurableCostCalculator.evaluate(reactivated, today)
        assertEquals(100_000L, metrics.netCostCents)
        assertEquals(1_000L, metrics.unitCostCents)

        val summary = DurableCostCalculator.summarize(listOf(reactivated), today)
        assertEquals(0L, summary.totalRecoveredCents)
    }
}
