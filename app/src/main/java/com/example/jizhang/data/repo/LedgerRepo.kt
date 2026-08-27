package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.LedgerDao
import com.example.jizhang.data.db.entity.LedgerEntity
import kotlinx.coroutines.flow.Flow

class LedgerRepo(private val ledgerDao: LedgerDao) {
    val activeLedgers: Flow<List<LedgerEntity>> = ledgerDao.getAllActiveLedgers()
    val allLedgers: Flow<List<LedgerEntity>> = ledgerDao.getAllLedgers()

    suspend fun getLedgerById(id: Long): LedgerEntity? = ledgerDao.getLedgerById(id)

    suspend fun getFirstActiveLedger(): LedgerEntity? = ledgerDao.getFirstActiveLedger()

    suspend fun createLedger(name: String, icon: String, colorArgb: Int): Long {
        val ledger = LedgerEntity(
            name = name,
            icon = icon,
            colorArgb = colorArgb,
            archived = false,
            sortOrder = 0,
            createdAt = System.currentTimeMillis()
        )
        return ledgerDao.insert(ledger)
    }

    suspend fun updateLedger(ledger: LedgerEntity) {
        ledgerDao.update(ledger)
    }

    suspend fun archiveLedger(id: Long, archived: Boolean) {
        val existing = ledgerDao.getLedgerById(id) ?: return
        ledgerDao.update(existing.copy(archived = archived))
    }

}
