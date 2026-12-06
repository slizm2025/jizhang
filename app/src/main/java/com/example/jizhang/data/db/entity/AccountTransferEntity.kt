package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "account_transfers",
    indices = [
        Index("fromAccountId"),
        Index("toAccountId"),
        Index("occurredAt")
    ]
)
data class AccountTransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountCents: Long,
    val feeCents: Long = 0L,
    val occurredAt: Long,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long
)
