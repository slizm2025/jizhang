package com.example.jizhang.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.PostedPayment
import com.example.jizhang.data.recurring.totalsByBill
import com.example.jizhang.data.recurring.withPostedTotals
import com.example.jizhang.data.sync.SyncCrypto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

data class RestoreOutcome(
    val savedSnapshot: File,
    val cleanupWarning: String? = null,
    val restoredHash: String? = null
)

internal class LocalBackupChanged(val current: BackupDto) : IllegalStateException("下载期间本地账本已更改")

class PartialRestoreException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

object BackupRestore {
    private val mutex = Mutex()

    private object ExclusiveAccessContextKey : CoroutineContext.Key<ExclusiveAccessContextElement>
    private class ExclusiveAccessContextElement : AbstractCoroutineContextElement(ExclusiveAccessContextKey)

    /**
     * 跨模块共享的数据快照/恢复互斥锁（支持同协程可重入，跨协程严格互斥），用于隔离：
     * - 全量恢复（Room + DataStore）
     * - 本地导出与快照轮换
     * - 云同步快照采集
     * - 账本/分类/账户/流水/预算/周期账单写入
     */
    suspend fun <T> withExclusiveAccess(block: suspend () -> T): T {
        if (currentCoroutineContext()[ExclusiveAccessContextKey] != null) {
            return block()
        }
        return mutex.withLock {
            withContext(ExclusiveAccessContextElement()) {
                block()
            }
        }
    }

    suspend fun fromJson(
        context: Context,
        database: AppDatabase,
        content: String,
        userPreferences: UserPreferences? = null,
        expectedLocalHash: String? = null
    ): Result<RestoreOutcome> =
        restore(context, database, userPreferences, expectedLocalHash) { JsonBackup.parseBackup(content) }

    suspend fun fromStream(
        context: Context,
        database: AppDatabase,
        openStream: suspend () -> InputStream,
        userPreferences: UserPreferences? = null,
        expectedLocalHash: String? = null
    ): Result<RestoreOutcome> =
        restore(context, database, userPreferences, expectedLocalHash) {
            openStream().use { stream -> JsonBackup.parseBackupStream(stream) }
        }

    suspend fun fromSnapshot(
        context: Context,
        database: AppDatabase,
        file: File,
        userPreferences: UserPreferences? = null
    ): Result<RestoreOutcome> =
        restore(context, database, userPreferences) {
            JsonBackup.parseBackup(BackupSnapshots.readSnapshot(context, file))
        }

    private suspend fun restore(
        context: Context,
        database: AppDatabase,
        userPreferences: UserPreferences?,
        expectedLocalHash: String? = null,
        parseDto: suspend () -> BackupDto
    ): Result<RestoreOutcome> = withExclusiveAccess {
        try {
            val dto = parseDto()
            var savedSnapshot: File? = null
            var restoredHash: String? = null
            var settingsWritten = false
            val skippedSettings = mutableListOf<String>()

            try {
                withContext(NonCancellable) { database.withTransaction {
                    val before = JsonBackup.createBackupDto(database, userPreferences) { skippedSettings.add(it) }
                    if (expectedLocalHash != null && SyncCrypto.canonicalBackupHash(before) != expectedLocalHash) {
                        throw LocalBackupChanged(before)
                    }
                    savedSnapshot = BackupSnapshots.saveSnapshot(context, JsonBackup.encodeDto(before))
                    JsonBackup.restoreBackup(database, dto)
                    if (expectedLocalHash != null) {
                        // Legacy restores can create preset accounts. Capture that committed version before later writes.
                        val baseRestored = JsonBackup.createBackupDto(database)
                        val posted = baseRestored.records.mapNotNull { record ->
                            record.recurringOccurrence
                                ?.takeIf { record.type != RecordType.EXCLUDE }
                                ?.let { PostedPayment(it, record.amountCents, record.type) }
                        }.totalsByBill()
                        val normalizedBills = dto.recurringBills.orEmpty().map {
                            it.withPostedTotals(posted[it.id to it.type])
                        }
                        val restored = baseRestored.copy(
                            userProfile = dto.userProfile ?: UserProfile(),
                            recurringBills = normalizedBills,
                            durableItems = dto.durableItems.orEmpty(),
                            accountModeEnabled = dto.accountModeEnabled ?: false
                        )
                        restoredHash = SyncCrypto.canonicalBackupHash(restored)
                    }
                    // Write settings last: if DataStore fails, Room rolls back the replacement rows.
                    userPreferences?.let { prefs ->
                        prefs.restoreSettings(dto.userProfile, dto.recurringBills, dto.durableItems, dto.accountModeEnabled,
                            database.ledgerDao().getAllActiveLedgers().first().mapTo(HashSet()) { it.id },
                            database.accountDao().getActiveAccounts().first().mapTo(HashSet()) { it.id })
                        settingsWritten = true
                    }
                } }
            } catch (e: CancellationException) {
                // Cancellation can race with a commit. Keep all snapshots in either case.
                throw e
            } catch (e: Exception) {
                if (settingsWritten) throw PartialRestoreException("设置已写入，但数据库提交失败。请从快照恢复：${savedSnapshot?.name}", e)
                withContext(NonCancellable) {
                    try {
                        savedSnapshot?.let { BackupSnapshots.deleteSnapshot(context, it) }
                    } catch (cleanupError: Exception) {
                        e.addSuppressed(cleanupError)
                    }
                }
                throw e
            }

            val snapshot = checkNotNull(savedSnapshot)
            currentCoroutineContext().ensureActive()

            // Cleanup errors must not turn an already committed restore into a failure.
            val cleanupWarning = withContext(NonCancellable) {
                try {
                    BackupSnapshots.pruneSnapshots(context, snapshot)
                    null
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            val warning = listOfNotNull(
                skippedSettings.takeIf { it.isNotEmpty() }?.let { "恢复前的快照已跳过损坏设置：${it.joinToString("、")}" },
                cleanupWarning?.let { "旧快照清理未完成：$it" }
            ).joinToString("；").ifEmpty { null }
            Result.success(RestoreOutcome(snapshot, warning, restoredHash))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
