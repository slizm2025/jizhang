package com.example.jizhang.util

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags

enum class RecordSortOrder(val label: String, val shortLabel: String) {
    TIME_DESC("按时间最新", "时间最新"),
    AMOUNT_DESC("金额从大到小", "金额降序"),
    AMOUNT_ASC("金额从小到大", "金额升序");

    companion object {
        fun sortRecords(
            records: List<RecordWithCategoryAndTags>,
            order: RecordSortOrder
        ): List<RecordWithCategoryAndTags> {
            return when (order) {
                TIME_DESC -> records.sortedWith(
                    compareByDescending<RecordWithCategoryAndTags> { it.occurredAt }
                        .thenByDescending { it.id }
                )
                AMOUNT_DESC -> records.sortedWith(
                    compareByDescending<RecordWithCategoryAndTags> { it.amountCents }
                        .thenByDescending { it.occurredAt }
                        .thenByDescending { it.id }
                )
                AMOUNT_ASC -> records.sortedWith(
                    compareBy<RecordWithCategoryAndTags> { it.amountCents }
                        .thenByDescending { it.occurredAt }
                        .thenByDescending { it.id }
                )
            }
        }
    }
}
