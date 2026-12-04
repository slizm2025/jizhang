package com.example.jizhang.data.sync

import com.example.jizhang.data.backup.BackupDto
import com.example.jizhang.data.db.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavSyncPlannerTest {

    private fun meta(revision: Long, hash: String): RemoteSyncMeta = RemoteSyncMeta(
        revision = revision,
        updatedAt = 1_700_000_000_000L,
        deviceName = "TestPhone",
        contentSha256 = hash
    )

    @Test
    fun decide_coversAllSyncDirectionsAndConflictProtection() {
        // 1. 云端无数据 -> 首次上传
        assertEquals(
            SyncDecision.UPLOAD_INITIAL,
            WebDavSyncPlanner.decide("h1", 5, "", 0L, null)
        )

        // 2. 哈希完全一致 -> 无需传输
        assertEquals(
            SyncDecision.ALREADY_IN_SYNC,
            WebDavSyncPlanner.decide("h1", 5, "", 0L, meta(3L, "h1"))
        )

        // 3. 空白新机首次连接已有云端数据 -> 自动下载
        assertEquals(
            SyncDecision.DOWNLOAD_REMOTE,
            WebDavSyncPlanner.decide("h_empty", 0, "", 0L, meta(3L, "h_cloud"))
        )

        // 4. 从未同步过且本机已有数据、云端也有不同数据 -> 触发冲突，绝不静默覆盖
        assertEquals(
            SyncDecision.CONFLICT,
            WebDavSyncPlanner.decide("h_local", 12, "", 0L, meta(3L, "h_cloud"))
        )

        // 5. 仅本机有新改动 -> 上传本机
        assertEquals(
            SyncDecision.UPLOAD_LOCAL,
            WebDavSyncPlanner.decide("h_local_v2", 13, "h_v1", 3L, meta(3L, "h_v1"))
        )

        // 6. 仅云端有新改动 -> 拉取云端
        assertEquals(
            SyncDecision.DOWNLOAD_REMOTE,
            WebDavSyncPlanner.decide("h_v1", 12, "h_v1", 3L, meta(4L, "h_cloud_v4"))
        )

        // 7. 双端并发改动 -> 冲突交由用户选择
        assertEquals(
            SyncDecision.CONFLICT,
            WebDavSyncPlanner.decide("h_local_v2", 13, "h_v1", 3L, meta(4L, "h_cloud_v4"))
        )
    }

    @Test
    fun syncCrypto_canonicalHashIgnoresExportedAtAndEncryptRoundTrips() {
        val ledgerA = LedgerEntity(id = 1L, name = "日常", icon = "📖", colorArgb = 0xFF266A46.toInt(), sortOrder = 0, archived = false, createdAt = 100L)
        val ledgerB = LedgerEntity(id = 2L, name = "旅行", icon = "✈️", colorArgb = 0xFFC98A32.toInt(), sortOrder = 1, archived = false, createdAt = 200L)

        val dto1 = BackupDto(
            exportedAt = 1000L,
            appVersion = "1.3.2",
            ledgers = listOf(ledgerA, ledgerB),
            categories = emptyList(),
            tags = emptyList(),
            records = emptyList(),
            recordTags = emptyList(),
            budgets = emptyList()
        )
        val dto2 = dto1.copy(
            exportedAt = 999999L,
            appVersion = "1.4.0",
            ledgers = listOf(ledgerB, ledgerA)
        )

        assertEquals(SyncCrypto.canonicalBackupHash(dto1), SyncCrypto.canonicalBackupHash(dto2))

        val dto3 = dto1.copy(ledgers = listOf(ledgerA))
        assertNotEquals(SyncCrypto.canonicalBackupHash(dto1), SyncCrypto.canonicalBackupHash(dto3))

        // GZIP + AES-256-GCM 往返测试
        val sampleJson = "{\"hello\":\"茶园记账 WebDAV 端到端加密\",\"amount\":12850}"
        val compressed = SyncCrypto.gzipCompress(sampleJson)
        assertEquals(sampleJson, SyncCrypto.gzipDecompress(compressed))

        val encrypted = SyncCrypto.encryptJson(sampleJson, "my-secret-pass")
        assertEquals(sampleJson, SyncCrypto.decryptJson(encrypted, "my-secret-pass"))

        val wrongPassResult = runCatching { SyncCrypto.decryptJson(encrypted, "wrong-pass") }
        assertTrue(wrongPassResult.isFailure)
    }

    @Test
    fun webDavClient_isolatesMultiUserDirectoriesCleanly() {
        val client = OkHttpWebDavClient()
        val userA = WebDavConfig(
            serverUrl = "https://dav.jianguoyun.com/dav",
            username = "a@example.com",
            password = "pwd",
            remoteDir = "/jizhang/userA/"
        )
        val userB = userA.copy(remoteDir = "jizhang/userB")

        assertEquals(
            "https://dav.jianguoyun.com/dav/jizhang/userA/sync_meta.json",
            client.buildFileUrl(userA, "sync_meta.json")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/jizhang/userB/sync_meta.json",
            client.buildFileUrl(userB, "sync_meta.json")
        )
        assertEquals("坚果云", userA.providerDisplayName())
        assertEquals("/jizhang/userA", userA.displayRemotePath())
    }
}
