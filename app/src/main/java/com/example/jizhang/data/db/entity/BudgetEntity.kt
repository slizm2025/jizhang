package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "budgets",
    indices = [Index(value = ["ledgerId", "categoryId", "yearMonth"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long = 0,            // 0 = 跨全部账本
    val categoryId: Long = 0,          // 0 = 该范围的总预算
    val yearMonth: Int,                // 202608
    val amountCents: Long
)
