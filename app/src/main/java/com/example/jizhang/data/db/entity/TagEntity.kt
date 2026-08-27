package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                  // "报销中" / "借出-张三" / "可省"
    val colorArgb: Int,
    val sortOrder: Int = 0,
    val createdAt: Long
)
