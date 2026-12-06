package com.example.jizhang.data.backup

import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.preset.PresetAccounts
import com.example.jizhang.data.preset.PresetCategories
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.RecurringBill
import kotlinx.serialization.Serializable

@Serializable
data class BackupDto(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val appVersion: String = "1.0.0",
    val ledgers: List<LedgerEntity>,
    val categories: List<CategoryEntity>,
    val tags: List<TagEntity>,
    val records: List<RecordEntity>,
    val recordTags: List<RecordTagEntity>,
    val budgets: List<BudgetEntity>,
    val userProfile: UserProfile? = null,
    val recurringBills: List<RecurringBill>? = null,
    val durableItems: List<DurableItem>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val accountModeEnabled: Boolean? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val accounts: List<AccountEntity>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val accountTransfers: List<AccountTransferEntity>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val accountAdjustments: List<AccountAdjustmentEntity>? = null
)

internal fun BackupDto.hasUserData(): Boolean {
    if (records.isNotEmpty() || budgets.isNotEmpty() || !recurringBills.isNullOrEmpty() ||
        !durableItems.isNullOrEmpty() || (userProfile != null && userProfile != UserProfile()) ||
        accountModeEnabled == true || !accountTransfers.isNullOrEmpty() ||
        !accountAdjustments.isNullOrEmpty()
    ) return true

    if (!accounts.isNullOrEmpty()) {
        val normalizedAccounts = accounts.sortedBy { it.sortOrder }.map { it.copy(id = 0, createdAt = 0) }
        val defaultAccounts = PresetAccounts.getDefaultAccounts(0L).map { it.copy(id = 0, createdAt = 0) }
        if (normalizedAccounts != defaultAccounts) return true
    }

    if (ledgers.isEmpty() && tags.isEmpty() && categories.isEmpty()) return false
    if (ledgers.sortedBy { it.sortOrder }.map { it.copy(id = 0, createdAt = 0) } !=
        PresetCategories.getDefaultLedgers().map { it.copy(createdAt = 0) }) return true
    if (tags.sortedBy { it.sortOrder }.map { it.copy(id = 0, createdAt = 0) } !=
        PresetCategories.getDefaultTags().map { it.copy(createdAt = 0) }) return true

    val presets = PresetCategories.presetExpenseCategories + PresetCategories.presetIncomeCategories
    if (categories.size != presets.sumOf { 1 + it.subCategories.size }) return true
    return presets.any { preset ->
        val parent = categories.singleOrNull { it.parentId == null && it.type == preset.type && it.name == preset.name }
            ?: return@any true
        if (!parent.isPreset || parent.hidden || parent.sortOrder != preset.sortOrder || parent.icon != preset.icon ||
            parent.colorArgb != preset.colorArgb) return@any true
        val children = categories.filter { it.parentId == parent.id }
        children.size != preset.subCategories.size || preset.subCategories.withIndex().any { (order, sub) ->
            children.none { it.name == sub.name && it.icon == sub.icon && it.isPreset && !it.hidden &&
                it.type == preset.type && it.colorArgb == preset.colorArgb && it.sortOrder == order }
        }
    }
}
