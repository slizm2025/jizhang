package com.example.jizhang.data.backup

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.jizhang.data.datastore.UserPreferences
import kotlinx.coroutines.flow.first
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BackupRestoreTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    @Volatile private var onDelete: (() -> Unit)? = null
    private val original = RecordEntity(
        id = 42, ledgerId = 3, categoryId = 11, amountCents = Long.MAX_VALUE,
        type = 0, occurredAt = 123456789, note = "original", imagePath = "receipts/old.jpg",
        createdAt = 100, updatedAt = 100
    )

    @Before fun setUp() = runBlocking {
        context = RuntimeEnvironment.getApplication()
        BackupSnapshots.getSnapshotDir(context).deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (sqlQuery.startsWith("DELETE FROM record_tags", ignoreCase = true)) {
                        onDelete?.invoke()
                    }
                }
            }, Executor { it.run() })
            .build()
        database.ledgerDao().insert(LedgerEntity(3, "archived", "", 0, archived = true, createdAt = 1))
        database.categoryDao().insert(CategoryEntity(11, null, "hidden", "", 0, 0, hidden = true))
        database.tagDao().insert(TagEntity(5, "legacy", 0, createdAt = 1))
        database.recordDao().insert(original)
        database.recordTagDao().insertAll(listOf(RecordTagEntity(42, 5)))
        Unit
    }

    @After fun tearDown() {
        onDelete = null
        database.close()
    }

    private fun oldSnapshots(content: String = "historical data"): List<File> {
        val dir = BackupSnapshots.getSnapshotDir(context).apply { mkdirs() }
        return (1..3).map { index ->
            File(dir, "snapshot-20261016-120$index.json").apply {
                writeText(content)
                setLastModified(index * 1000L)
            }
        }
    }

    private suspend fun assertOriginalData() {
        assertEquals(original, database.recordDao().getRecordById(42))
        assertEquals(listOf(5L), database.tagDao().getTagsForRecordSync(42).map { it.id })
    }

    @Test fun restoreRejectsExhaustedIdsAndRepairsExhaustedSequence() = runBlocking {
        val dto = JsonBackup.createBackupDto(database)
        val bad = dto.copy(records = listOf(original.copy(id = Long.MAX_VALUE)), recordTags = emptyList())
        assertTrue(JsonBackup.restoreFromJson(database, JsonBackup.encodeDto(bad)).isFailure)
        database.recordDao().insert(original.copy(id = Long.MAX_VALUE))
        JsonBackup.restoreFromJson(database, JsonBackup.encodeDto(dto)).getOrThrow()
        assertEquals(43L, database.recordDao().insert(original.copy(id = 0)))
    }

    @Test fun repeatedMalformedImportsNeverEvictHistory() = runBlocking {
        val old = oldSnapshots()
        repeat(3) {
            assertTrue(BackupRestore.fromJson(context, database, "not-json").isFailure)
        }
        assertEquals(old.map { it.name }.toSet(), BackupSnapshots.listSnapshots(context).map { it.fileName }.toSet())
        old.forEach { assertEquals("historical data", it.readText()) }
        assertOriginalData()
    }

    @Test fun invalidFinancialRowsAreRejectedBeforeTakingASnapshot() = runBlocking {
        val dto = JsonBackup.createBackupDto(database)
        val payment = original.copy(recurringOccurrence = "bill:1")
        val invalidRows = listOf(
            listOf(original, original.copy(amountCents = 100)),
            listOf(payment, payment.copy(id = original.id + 1)),
            listOf(original.copy(amountCents = -1)),
            listOf(original.copy(type = 99))
        )
        for (rows in invalidRows) {
            val result = BackupRestore.fromJson(context, database, Json.encodeToString(dto.copy(records = rows)))
            assertTrue(result.isFailure)
            assertOriginalData()
            assertTrue(BackupSnapshots.listSnapshots(context).isEmpty())
        }
    }

    @Test fun legacyExcludeCategoryBackupIsAcceptedByStringAndCloudValidation() = runBlocking {
        val base = JsonBackup.createBackupDto(database)
        val legacy = base.copy(
            categories = base.categories.map { it.copy(type = RecordType.EXCLUDE) },
            records = base.records.map { it.copy(type = RecordType.EXCLUDE) }
        )
        val encoded = JsonBackup.encodeDto(legacy)

        JsonBackup.validateBackupIntegrity(legacy)
        assertEquals(RecordType.EXCLUDE, JsonBackup.parseBackup(encoded).categories.single().type)
        assertEquals(
            RecordType.EXCLUDE,
            JsonBackup.parseBackupStream(encoded.byteInputStream()).categories.single().type
        )
        JsonBackup.restoreFromJson(database, encoded).getOrThrow()
        val exported = JsonBackup.parseBackup(JsonBackup.createBackupJson(database))
        assertEquals(legacy.categories, exported.categories)
        assertEquals(legacy.records, exported.records)
        assertEquals(legacy.ledgers, exported.ledgers)
        assertEquals(legacy.tags, exported.tags)
        assertEquals(legacy.recordTags, exported.recordTags)
    }

    @Test fun invalidAndInconsistentCategoryTypesRemainRejected() = runBlocking {
        val base = JsonBackup.createBackupDto(database)
        val category = base.categories.single()
        val invalidType = base.copy(
            categories = listOf(category.copy(type = RecordType.EXCLUDE + 1)),
            records = emptyList(),
            recordTags = emptyList()
        )
        assertTrue(runCatching { JsonBackup.validateBackupIntegrity(invalidType) }.isFailure)
        assertTrue(runCatching { JsonBackup.parseBackup(JsonBackup.encodeDto(invalidType)) }.isFailure)

        val inconsistentHierarchy = base.copy(
            categories = listOf(
                category.copy(type = RecordType.EXCLUDE),
                category.copy(id = 12, parentId = category.id, type = RecordType.EXPENSE)
            ),
            records = emptyList(),
            recordTags = emptyList()
        )
        assertTrue(runCatching { JsonBackup.validateBackupIntegrity(inconsistentHierarchy) }.isFailure)
        assertTrue(
            runCatching {
                JsonBackup.parseBackupStream(JsonBackup.encodeDto(inconsistentHierarchy).byteInputStream())
            }.isFailure
        )
    }

    @Test fun unsupportedBackupVersionDoesNotCreateOrDeleteSnapshots() = runBlocking {
        val old = oldSnapshots()
        val dto = JsonBackup.parseBackup(JsonBackup.createBackupJson(database)).copy(schemaVersion = 2)
        val result = BackupRestore.fromJson(context, database, Json.encodeToString(dto))
        assertTrue(result.isFailure)
        assertEquals(3, BackupSnapshots.listSnapshots(context).size)
        old.forEach { assertTrue(it.exists()) }
        assertOriginalData()
    }

    @Test fun constraintFailureRollsBackAndPreservesAllHistory() = runBlocking {
        val old = oldSnapshots()
        val dto = JsonBackup.parseBackup(JsonBackup.createBackupJson(database))
            .copy(recordTags = listOf(RecordTagEntity(42, 999)))
        repeat(3) {
            assertTrue(BackupRestore.fromJson(context, database, Json.encodeToString(dto)).isFailure)
        }
        assertEquals(3, BackupSnapshots.listSnapshots(context).size)
        old.forEach { assertTrue(it.exists()) }
        assertOriginalData()
    }

    @Test fun corruptedLocalSnapshotDoesNotEvictAnySnapshot() = runBlocking {
        val old = oldSnapshots("invalid-json")
        val result = BackupRestore.fromSnapshot(context, database, old.first())
        assertTrue(result.isFailure)
        assertEquals(3, BackupSnapshots.listSnapshots(context).size)
        old.forEach { assertTrue(it.exists()) }
        assertOriginalData()
    }

    @Test fun oldestSnapshotCanRestoreAndItsUndoSnapshotKeepsAllLegacyFields() = runBlocking {
        val targetJson = JsonBackup.createBackupJson(database)
        val old = oldSnapshots(targetJson)
        val beforeRestore = original.copy(note = "current data")
        database.recordDao().update(beforeRestore)

        val outcome = BackupRestore.fromSnapshot(context, database, old.first()).getOrThrow()
        assertOriginalData()
        assertEquals(3, BackupSnapshots.listSnapshots(context).size)
        assertFalse(old.first().exists())
        assertTrue(outcome.savedSnapshot.exists())
        val undo = JsonBackup.parseBackup(outcome.savedSnapshot.readText())
        assertEquals(beforeRestore, undo.records.single())
        assertEquals(listOf(RecordTagEntity(42, 5)), undo.recordTags)
    }

    @Test fun snapshotWriteFailureNeverTouchesDatabase() = runBlocking {
        BackupSnapshots.getSnapshotDir(context).writeText("not a directory")
        try {
            val json = JsonBackup.createBackupJson(database)
            assertTrue(BackupRestore.fromJson(context, database, json).isFailure)
            assertOriginalData()
        } finally {
            BackupSnapshots.getSnapshotDir(context).delete()
        }
    }

    @Test fun cleanupFailureDoesNotReportCommittedRestoreAsFailure() = runBlocking {
        val old = oldSnapshots()
        val dto = JsonBackup.parseBackup(JsonBackup.createBackupJson(database))
            .copy(records = listOf(original.copy(note = "replacement")))
        onDelete = {
            BackupSnapshots.getSnapshotDir(context).listFiles()!!
                .filter { candidate -> old.none { it.name == candidate.name } }
                .forEach { assertTrue(it.delete()) }
        }

        val outcome = BackupRestore.fromJson(context, database, Json.encodeToString(dto)).getOrThrow()
        assertTrue(outcome.cleanupWarning != null)
        assertEquals(original.copy(note = "replacement"), database.recordDao().getRecordById(42))
        old.forEach { assertTrue(it.exists()) }
    }

    @Test fun cancellationDuringRestoreKeepsHistoryAndBeforeRestoreSnapshot() = runBlocking {
        val old = oldSnapshots()
        val prefs = UserPreferences(context)
        prefs.restoreSettings(null, null, null, accountModeEnabled = false)
        val dto = JsonBackup.parseBackup(JsonBackup.createBackupJson(database))
            .copy(records = listOf(original.copy(note = "replacement")), accountModeEnabled = true)
        val job = launch(start = CoroutineStart.LAZY) {
            BackupRestore.fromJson(context, database, Json.encodeToString(dto), prefs)
        }
        onDelete = { job.cancel() }
        job.start()
        withTimeout(10000) { job.join() }

        assertTrue(job.isCancelled)
        old.forEach { assertTrue(it.exists()) }
        val saved = BackupSnapshots.listSnapshots(context).single { item -> old.none { it.name == item.fileName } }
        assertEquals(original, JsonBackup.parseBackup(saved.file.readText()).records.single())
        // Cancellation may be observed just after commit; either complete state must be recoverable.
        val actual = database.recordDao().getRecordById(42)
        assertTrue(actual == original || actual == original.copy(note = "replacement"))
        assertEquals(actual != original, prefs.accountModeEnabled.first())
        assertEquals(listOf(5L), database.tagDao().getTagsForRecordSync(42).map { it.id })
    }
}
