package com.example.jizhang.data.backup

import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.durable.DurableItem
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
    val durableItems: List<DurableItem>? = null
)
