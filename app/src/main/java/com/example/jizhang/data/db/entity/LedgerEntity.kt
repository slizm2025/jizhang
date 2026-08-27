package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "ledgers")
data class LedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                  // "日常" / "装修" / "旅行-青海"
    val icon: String,                  // emoji 字符，规避图片资源管理
    val colorArgb: Int,
    val archived: Boolean = false,     // 归档而非删除
    val sortOrder: Int = 0,
    val createdAt: Long
)
