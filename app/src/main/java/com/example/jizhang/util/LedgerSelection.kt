package com.example.jizhang.util

import com.example.jizhang.data.db.entity.LedgerEntity

object LedgerSelection {
    fun forOverview(savedId: Long?, ledgers: List<LedgerEntity>): Long? = when {
        savedId == null -> null
        ledgers.any { it.id == savedId && !it.archived } -> savedId
        else -> ledgers.firstOrNull { !it.archived }?.id
    }

    fun forNewRecord(savedId: Long?, ledgers: List<LedgerEntity>): Long =
        forOverview(savedId, ledgers) ?: ledgers.firstOrNull { !it.archived }?.id ?: 0L
}
