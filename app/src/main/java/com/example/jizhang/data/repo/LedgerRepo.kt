package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.LedgerDao
import com.example.jizhang.data.db.entity.LedgerEntity
import kotlinx.coroutines.flow.Flow

class LedgerRepo(
    private val ledgerDao: LedgerDao,
    private val database: AppDatabase? = null
) {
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

    /**
     * 在事务内原子检查「至少保留一个未归档账本」，防止快速连点将全部账本归档。
     * 返回 true 表示状态已更新，false 表示因仅剩最后一个活跃账本而被拒绝。
     */
    suspend fun archiveLedgerGuarded(id: Long, archived: Boolean): Boolean {
        val op: suspend () -> Boolean = {
            val existing = ledgerDao.getLedgerById(id)
            if (existing == null || (archived && !existing.archived && ledgerDao.countActive() <= 1)) {
                false
            } else {
                ledgerDao.update(existing.copy(archived = archived))
                true
            }
        }
        val db = database
        return if (db != null) db.withTransaction { op() } else op()
    }
}
