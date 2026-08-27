package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "categories",
    indices = [Index("parentId")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long?,               // null = 一级分类
    val name: String,
    val icon: String,                  // emoji
    val colorArgb: Int,
    val type: Int,                     // 0=支出 1=收入
    val sortOrder: Int = 0,
    val hidden: Boolean = false,       // 只隐藏不物理删除
    val isPreset: Boolean = false
)
