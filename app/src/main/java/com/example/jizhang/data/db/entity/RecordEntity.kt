package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "records",
    indices = [
        Index("ledgerId", "occurredAt"),   // 覆盖「某账本某时间段」的主查询
        Index("categoryId"),
        Index("recurringOccurrence", unique = true),
        Index("occurredAt"),               // 覆盖全账本汇总
        Index("accountId", "occurredAt")   // 覆盖按账户明细与筛选查询
    ]
)
data class RecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val categoryId: Long,              // 指向二级分类；无二级时指向一级
    val amountCents: Long,             // ★ 分为单位的正整数，永远 >= 0
    val type: Int,                     // 0=支出 1=收入 2=不计入统计
    val occurredAt: Long,              // epoch millis，交易实际发生时间
    val note: String = "",
    val imagePath: String? = null,     // 应用私有目录相对路径
    val createdAt: Long,
    val updatedAt: Long,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val recurringOccurrence: String? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val recurringAuto: Boolean? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val accountId: Long? = null
)
