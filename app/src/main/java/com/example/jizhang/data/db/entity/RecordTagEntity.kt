package com.example.jizhang.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "record_tags",
    primaryKeys = ["recordId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(RecordEntity::class, ["id"], ["recordId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TagEntity::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class RecordTagEntity(
    val recordId: Long,
    val tagId: Long
)
