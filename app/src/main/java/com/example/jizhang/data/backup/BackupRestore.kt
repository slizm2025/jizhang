package com.example.jizhang.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.sync.SyncCrypto
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

data class RestoreOutcome(
    val savedSnapshot: File,
    val cleanupWarning: String? = null,
    val restoredHash: String? = null
)

internal class LocalBackupChanged(val current: BackupDto) : IllegalStateException("下载期间本地账本已更改")

class PartialRestoreException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

object BackupRestore {
    private val mutex = Mutex()

    /**
     * 跨模块共享的数据快照/恢复互斥锁（叶级锁），用于隔离：
     * - 全量恢复（Room + DataStore）
     * - 本地导出与快照轮换
     * - 云同步快照采集
     * - 周期账单读写与自动入账
     */
    suspend fun <T> withExclusiveAccess(block: suspend () -> T): T = mutex.withLock { block() }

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
    ): Result<RestoreOutcome> = mutex.withLock {
        try {
            val dto = parseDto()
            var savedSnapshot: File? = null
            var restoredHash: String? = null

            try {
                database.withTransaction {
                    val before = JsonBackup.createBackupDto(database, userPreferences)
                    if (expectedLocalHash != null && SyncCrypto.canonicalBackupHash(before) != expectedLocalHash) {
                        throw LocalBackupChanged(before)
                    }
                    savedSnapshot = BackupSnapshots.saveSnapshot(context, JsonBackup.encodeDto(before))
                    JsonBackup.restoreBackup(database, dto)
                    if (expectedLocalHash != null) {
                        // Legacy restores can create preset accounts. Capture that committed version before later writes.
                        val restored = JsonBackup.createBackupDto(database).copy(
                            userProfile = dto.userProfile ?: UserProfile(),
                            recurringBills = dto.recurringBills.orEmpty(),
                            durableItems = dto.durableItems.orEmpty(),
                            accountModeEnabled = dto.accountModeEnabled ?: false
                        )
                        restoredHash = SyncCrypto.canonicalBackupHash(restored)
                    }
                }
            } catch (e: CancellationException) {
                // Cancellation can race with a commit. Keep all snapshots in either case.
                throw e
            } catch (e: Exception) {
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
            try {
                // 数据库事务已提交，附加设置恢复放在 NonCancellable 中防止退出页面造成双存储分裂
                withContext(NonCancellable) {
                    userPreferences?.restoreSettings(
                        dto.userProfile,
                        dto.recurringBills,
                        dto.durableItems,
                        dto.accountModeEnabled
                    )
                }
            } catch (e: Exception) {
                throw PartialRestoreException("流水已恢复，但附加设置恢复失败。可在本地快照中回滚：${snapshot.name}", e)
            }

            // Cleanup errors must not turn an already committed restore into a failure.
            val cleanupWarning = withContext(NonCancellable) {
                try {
                    BackupSnapshots.pruneSnapshots(context, snapshot)
                    null
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            Result.success(RestoreOutcome(snapshot, cleanupWarning, restoredHash))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
