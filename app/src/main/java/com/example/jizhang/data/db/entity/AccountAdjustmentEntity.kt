package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "account_adjustments",
    indices = [
        Index("accountId", "occurredAt")
    ]
)
data class AccountAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val deltaCents: Long,
    val occurredAt: Long,
    val note: String = "",
    val createdAt: Long
)
