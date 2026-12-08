package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.backup.BackupRestore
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
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "账本名称不能为空" }
        return BackupRestore.withExclusiveAccess {
            val op: suspend () -> Long = {
                val nextOrder = ledgerDao.maxSortOrder() + 1
                val ledger = LedgerEntity(
                    name = trimmed,
                    icon = icon,
                    colorArgb = colorArgb,
                    archived = false,
                    sortOrder = nextOrder,
                    createdAt = System.currentTimeMillis()
                )
                ledgerDao.insert(ledger)
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun updateLedger(ledger: LedgerEntity) {
        val trimmed = ledger.name.trim()
        require(trimmed.isNotEmpty()) { "账本名称不能为空" }
        BackupRestore.withExclusiveAccess {
            val op: suspend () -> Unit = {
                val existing = ledgerDao.getLedgerById(ledger.id)
                    ?: throw IllegalArgumentException("账本不存在")
                if (ledger.archived && !existing.archived && ledgerDao.countActive() <= 1) {
                    throw IllegalStateException("至少需要保留一个未归档账本")
                }
                ledgerDao.update(ledger.copy(name = trimmed))
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun archiveLedger(id: Long, archived: Boolean): Boolean =
        archiveLedgerGuarded(id, archived)

    /**
     * 在事务内原子检查「至少保留一个未归档账本」，防止快速连点将全部账本归档。
     * 返回 true 表示状态已更新，false 表示因仅剩最后一个活跃账本而被拒绝。
     */
    suspend fun archiveLedgerGuarded(id: Long, archived: Boolean): Boolean {
        return BackupRestore.withExclusiveAccess {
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
            if (db != null) db.withTransaction { op() } else op()
        }
    }
}
