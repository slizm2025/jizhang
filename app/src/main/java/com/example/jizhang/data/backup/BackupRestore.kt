package com.example.jizhang.data.backup

import android.content.Context
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class RestoreOutcome(
    val savedSnapshot: File,
    val cleanupWarning: String? = null
)

object BackupRestore {
    private val mutex = Mutex()

    suspend fun fromJson(
        context: Context,
        database: AppDatabase,
        content: String,
        userPreferences: UserPreferences? = null
    ): Result<RestoreOutcome> =
        restore(context, database, userPreferences) { content }

    suspend fun fromSnapshot(
        context: Context,
        database: AppDatabase,
        file: File,
        userPreferences: UserPreferences? = null
    ): Result<RestoreOutcome> =
        restore(context, database, userPreferences) { BackupSnapshots.readSnapshot(context, file) }

    private suspend fun restore(
        context: Context,
        database: AppDatabase,
        userPreferences: UserPreferences?,
        readContent: suspend () -> String
    ): Result<RestoreOutcome> = mutex.withLock {
        try {
            val dto = JsonBackup.parseBackup(readContent())
            val beforeRestore = JsonBackup.createBackupJson(database, userPreferences)
            val snapshot = BackupSnapshots.saveSnapshot(context, beforeRestore)

            try {
                JsonBackup.restoreBackup(database, dto)
            } catch (e: CancellationException) {
                // Cancellation can race with a commit. Keep all snapshots in either case.
                throw e
            } catch (e: Exception) {
                withContext(NonCancellable) {
                    try {
                        BackupSnapshots.deleteSnapshot(context, snapshot)
                    } catch (cleanupError: Exception) {
                        e.addSuppressed(cleanupError)
                    }
                }
                throw e
            }

            try {
                userPreferences?.restoreSettings(dto.userProfile, dto.recurringBills, dto.durableItems)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IllegalStateException("流水已恢复，附加数据恢复失败。可在本地快照中回滚：${snapshot.name}", e)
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
            Result.success(RestoreOutcome(snapshot, cleanupWarning))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
