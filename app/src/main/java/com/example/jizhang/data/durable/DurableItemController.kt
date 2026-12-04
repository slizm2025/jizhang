package com.example.jizhang.data.durable

import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.UUID

/**
 * 耐用品库控制器：与日常流水完全独立持久化（DataStore + JSON 备份 + 云同步），
 * 仅在需要时提供单向快捷复制，绝不污染原收支流水。
 */
class DurableItemController(
    private val userPreferences: UserPreferences
) {
    val items: Flow<List<DurableItem>> = userPreferences.durableItems

    suspend fun upsertItem(item: DurableItem) {
        val current = userPreferences.durableItems.first().toMutableList()
        val now = System.currentTimeMillis()
        val normalized = item.copy(
            name = item.name.trim(),
            note = item.note.trim(),
            purchasePriceCents = item.purchasePriceCents.coerceAtLeast(0L),
            extraCostCents = item.extraCostCents.coerceAtLeast(0L),
            resalePriceCents = item.resalePriceCents.coerceAtLeast(0L),
            useCount = item.useCount.coerceAtLeast(1),
            updatedAt = now
        )
        val idx = current.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) {
            current[idx] = normalized
        } else {
            current.add(0, normalized.copy(createdAt = now))
        }
        userPreferences.saveDurableItems(current)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun deleteItem(id: String) {
        val current = userPreferences.durableItems.first().filterNot { it.id == id }
        userPreferences.saveDurableItems(current)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun incrementUseCount(id: String, delta: Int = 1) {
        val current = userPreferences.durableItems.first().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return
        val item = current[idx]
        current[idx] = item.copy(
            useCount = (item.useCount + delta).coerceAtLeast(1),
            updatedAt = System.currentTimeMillis()
        )
        userPreferences.saveDurableItems(current)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun retireItem(
        id: String,
        retiredEpochDay: Long,
        resalePriceCents: Long
    ) {
        val current = userPreferences.durableItems.first().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return
        val item = current[idx]
        current[idx] = item.copy(
            status = DurableStatus.RETIRED,
            retiredEpochDay = retiredEpochDay.coerceAtLeast(item.purchaseEpochDay),
            resalePriceCents = resalePriceCents.coerceAtLeast(0L),
            updatedAt = System.currentTimeMillis()
        )
        userPreferences.saveDurableItems(current)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun reactivateItem(id: String) {
        val current = userPreferences.durableItems.first().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return
        val item = current[idx]
        current[idx] = item.copy(
            status = DurableStatus.ACTIVE,
            retiredEpochDay = null,
            resalePriceCents = 0L,
            updatedAt = System.currentTimeMillis()
        )
        userPreferences.saveDurableItems(current)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    /**
     * 从某笔支出流水单向复制创建独立耐用品（不修改、不绑定原流水）。
     */
    suspend fun addCopyFromRecord(
        suggestedName: String,
        amountCents: Long,
        occurredAtMillis: Long,
        note: String = "",
        category: DurableCategory = DurableCategory.DIGITAL
    ): DurableItem {
        val purchaseDate = Instant.ofEpochMilli(occurredAtMillis)
            .atZone(DateRange.zoneId)
            .toLocalDate()
        val item = DurableItem(
            id = UUID.randomUUID().toString(),
            name = suggestedName.trim().ifEmpty { "耐用品" },
            category = category,
            trackingMode = DurableTrackingMode.BY_DAY,
            purchasePriceCents = amountCents.coerceAtLeast(0L),
            purchaseEpochDay = purchaseDate.toEpochDay(),
            note = note.trim()
        )
        upsertItem(item)
        return item
    }
}
