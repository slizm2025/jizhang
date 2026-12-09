package com.example.jizhang.data.sync

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class GoogleDriveClientTest {

    private class FakeTokenProvider(
        private val tokens: ArrayDeque<String> = ArrayDeque(listOf("token-1", "token-2"))
    ) : GoogleDriveTokenProvider {
        var currentToken: String = tokens.first()
        var invalidateCount = 0

        override suspend fun getAccessToken(config: WebDavConfig): Result<String> {
            return Result.success(currentToken)
        }

        override fun updateCachedToken(accessToken: String?, accountEmail: String) {
            if (!accessToken.isNullOrBlank()) currentToken = accessToken
        }

        override fun invalidateCachedToken() {
            invalidateCount++
            if (tokens.size > 1) {
                tokens.removeFirst()
                currentToken = tokens.first()
            }
        }
    }

    private fun buildClient(
        tokenProvider: GoogleDriveTokenProvider,
        handler: (okhttp3.Request, String) -> Response
    ): GoogleDriveClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val bodyBytes = req.body?.let { body ->
                val buf = Buffer()
                body.writeTo(buf)
                buf.readUtf8()
            }.orEmpty()
            handler(req, bodyBytes)
        }
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .build()
        return GoogleDriveClient(
            tokenProvider = tokenProvider,
            client = okHttp
        )
    }

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String): Response {
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    private fun bytesResponse(req: okhttp3.Request, code: Int, bytes: ByteArray): Response {
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(bytes.toResponseBody("application/octet-stream".toMediaType()))
            .build()
    }

    private val googleConfig = WebDavConfig(
        provider = CloudSyncProvider.GOOGLE_DRIVE,
        remoteDir = "jizhang/family",
        googleAccountEmail = "alice@gmail.com",
        googleAuthorized = true
    )

    @Test
    fun testConnection_returnsEmailFromAboutEndpoint() = runTest {
        val tokenProvider = FakeTokenProvider()
        val client = buildClient(tokenProvider) { req, _ ->
            assertEquals("Bearer token-1", req.header("Authorization"))
            assertTrue(req.url.encodedPath.endsWith("/drive/v3/about"))
            jsonResponse(req, 200, """{"user":{"displayName":"Alice","emailAddress":"alice@gmail.com"}}""")
        }

        val res = client.testConnection(googleConfig)
        assertTrue(res.isSuccess)
        assertEquals("连接成功 (Google 云盘 · alice@gmail.com)", res.getOrNull())
    }

    @Test
    fun duplicateFoldersStopSyncWithoutWritingToEitherCopy() = runTest {
        val client = buildClient(FakeTokenProvider()) { req, _ ->
            assertEquals("GET", req.method)
            jsonResponse(req, 200, """{"files":[{"id":"first"},{"id":"second"}]}""")
        }
        assertTrue(client.ensureDirectory(googleConfig).exceptionOrNull()?.message.orEmpty().contains("改名"))
    }

    @Test
    fun ensureDirectory_createsNestedFoldersAndPutUpdateDownloadWorks() = runTest {
        val tokenProvider = FakeTokenProvider()
        val createdFolders = mutableListOf<String>()
        val storedFiles = mutableMapOf<String, ByteArray>()
        var fileIdSeq = 1
        var patchCalls = 0
        var multipartCalls = 0

        val client = buildClient(tokenProvider) { req, bodyStr ->
            val path = req.url.encodedPath
            when {
                // 查询文件/目录列表
                req.method == "GET" && path == "/drive/v3/files" -> {
                    val q = req.url.queryParameter("q").orEmpty()
                    when {
                        q.contains("name='jizhang'") && createdFolders.contains("jizhang") ->
                            jsonResponse(req, 200, """{"files":[{"id":"folder-jizhang","name":"jizhang"}]}""")
                        q.contains("name='family'") && createdFolders.contains("family") ->
                            jsonResponse(req, 200, """{"files":[{"id":"folder-family","name":"family"}]}""")
                        q.contains("name='sync_meta.json'") && storedFiles.containsKey("file-meta") ->
                            jsonResponse(req, 200, """{"files":[{"id":"file-meta","name":"sync_meta.json"}]}""")
                        else ->
                            jsonResponse(req, 200, """{"files":[]}""")
                    }
                }
                // 目录存活探测
                req.method == "GET" && path == "/drive/v3/files/folder-family" -> {
                    jsonResponse(req, 200, """{"id":"folder-family","trashed":false}""")
                }
                // 创建目录
                req.method == "POST" && path == "/drive/v3/files" -> {
                    val name = when {
                        bodyStr.contains("\"jizhang\"") -> "jizhang"
                        bodyStr.contains("\"family\"") -> "family"
                        else -> "unknown"
                    }
                    createdFolders.add(name)
                    jsonResponse(req, 200, """{"id":"folder-$name","name":"$name"}""")
                }
                // 首次 multipart 上传文件
                req.method == "POST" && path == "/upload/drive/v3/files" -> {
                    multipartCalls++
                    assertEquals("multipart", req.url.queryParameter("uploadType"))
                    assertTrue(bodyStr.contains("\"sync_meta.json\""))
                    assertTrue(bodyStr.contains("\"folder-family\""))
                    storedFiles["file-meta"] = """{"revision":1}""".toByteArray()
                    jsonResponse(req, 200, """{"id":"file-meta"}""")
                }
                // 覆盖更新已有文件 (PATCH)
                req.method == "PATCH" && path == "/upload/drive/v3/files/file-meta" -> {
                    patchCalls++
                    assertEquals("media", req.url.queryParameter("uploadType"))
                    storedFiles["file-meta"] = bodyStr.toByteArray()
                    jsonResponse(req, 200, """{"id":"file-meta"}""")
                }
                // 下载文件内容
                req.method == "GET" && path == "/drive/v3/files/file-meta" && req.url.queryParameter("alt") == "media" -> {
                    bytesResponse(req, 200, storedFiles["file-meta"] ?: ByteArray(0))
                }
                else -> error("Unexpected request: ${req.method} ${req.url}")
            }
        }

        // 目录未建时 getFile 应返回 null
        assertNull(client.getFile(googleConfig, "sync_meta.json").getOrThrow())

        // 首次上传 -> 建两级目录 + multipart POST
        client.putFile(googleConfig, "sync_meta.json", """{"revision":1}""".toByteArray(), "application/json; charset=utf-8").getOrThrow()
        assertEquals(listOf("jizhang", "family"), createdFolders)
        assertEquals(1, multipartCalls)
        assertEquals(0, patchCalls)

        // 第二次上传同名文件 -> 原地 PATCH 更新，不产生重复文件
        val rev2 = """{"revision":2}""".toByteArray()
        client.putFile(googleConfig, "sync_meta.json", rev2, "application/json; charset=utf-8").getOrThrow()
        assertEquals(1, multipartCalls)
        assertEquals(1, patchCalls)

        // 下载应拿到最新版本字节
        val downloaded = client.getFile(googleConfig, "sync_meta.json").getOrThrow()
        assertArrayEquals(rev2, downloaded)
    }

    @Test
    fun unauthorized401_refreshesTokenAndRetriesOnce() = runTest {
        val tokenProvider = FakeTokenProvider(ArrayDeque(listOf("expired-token", "fresh-token")))
        val attempts = AtomicInteger(0)

        val client = buildClient(tokenProvider) { req, _ ->
            val attempt = attempts.incrementAndGet()
            if (attempt == 1) {
                assertEquals("Bearer expired-token", req.header("Authorization"))
                jsonResponse(req, 401, """{"error":{"code":401}}""")
            } else {
                assertEquals("Bearer fresh-token", req.header("Authorization"))
                jsonResponse(req, 200, """{"user":{"emailAddress":"bob@gmail.com"}}""")
            }
        }

        val res = client.testConnection(googleConfig)
        assertTrue(res.isSuccess)
        assertEquals(1, tokenProvider.invalidateCount)
        assertEquals(2, attempts.get())
        assertEquals("连接成功 (Google 云盘 · bob@gmail.com)", res.getOrNull())
    }

    @Test
    fun forbidden403_accessNotConfiguredShowsFriendlyHint() = runTest {
        val tokenProvider = FakeTokenProvider()
        val client = buildClient(tokenProvider) { req, _ ->
            jsonResponse(req, 403, """{"error":{"message":"Google Drive API has not been used in project 123 before or it is disabled."}}""")
        }

        val res = client.testConnection(googleConfig)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("启用 Google Drive API") == true)
    }

    @Test
    fun configPropertiesAndRoutingTransport_distinguishProviders() = runTest {
        val googleCfg = WebDavConfig(
            provider = CloudSyncProvider.GOOGLE_DRIVE,
            remoteDir = "jizhang",
            googleAccountEmail = "a@gmail.com",
            googleAuthorized = true
        )
        val unauthGoogleCfg = googleCfg.copy(googleAuthorized = false)
        val webdavCfg = WebDavConfig(
            provider = CloudSyncProvider.WEBDAV,
            serverUrl = "https://dav.jianguoyun.com/dav/",
            username = "u",
            password = "p",
            remoteDir = "jizhang"
        )

        assertTrue(googleCfg.isConfigured)
        assertFalse(unauthGoogleCfg.isConfigured)
        assertEquals("Google 云盘", googleCfg.providerDisplayName())
        assertNotEquals(googleCfg.locationFingerprint(), webdavCfg.locationFingerprint())
        assertNotEquals(
            googleCfg.locationFingerprint(),
            googleCfg.copy(googleAccountEmail = "b@gmail.com").locationFingerprint()
        )

        var webdavHit = false
        var googleHit = false
        val router = RoutingCloudSyncTransport(
            webDavTransport = object : WebDavTransport {
                override suspend fun testConnection(config: WebDavConfig): Result<String> {
                    webdavHit = true
                    return Result.success("webdav")
                }
                override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
                override suspend fun deleteFile(config: WebDavConfig, fileName: String) = Result.success(Unit)
                override suspend fun getFile(config: WebDavConfig, fileName: String) = Result.success(null)
                override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) = Result.success(Unit)
            },
            googleDriveTransport = object : WebDavTransport {
                override suspend fun testConnection(config: WebDavConfig): Result<String> {
                    googleHit = true
                    return Result.success("gdrive")
                }
                override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
                override suspend fun deleteFile(config: WebDavConfig, fileName: String) = Result.success(Unit)
                override suspend fun getFile(config: WebDavConfig, fileName: String) = Result.success(null)
                override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) = Result.success(Unit)
            }
        )

        assertEquals("gdrive", router.testConnection(googleCfg).getOrNull())
        assertTrue(googleHit)
        assertFalse(webdavHit)

        assertEquals("webdav", router.testConnection(webdavCfg).getOrNull())
        assertTrue(webdavHit)
    }

    @Test
    fun switchingGoogleAccounts_isolatesFolderCachePerAccount() = runTest {
        val tokenProvider = object : GoogleDriveTokenProvider {
            override suspend fun getAccessToken(config: WebDavConfig): Result<String> {
                return Result.success("token-${config.googleAccountEmail}")
            }
            override fun updateCachedToken(accessToken: String?, accountEmail: String) {}
            override fun invalidateCachedToken() {}
        }

        val queriedTokens = mutableListOf<String>()
        val client = buildClient(tokenProvider) { req, _ ->
            val auth = req.header("Authorization").orEmpty()
            val path = req.url.encodedPath
            when {
                req.method == "GET" && path == "/drive/v3/files" -> {
                    queriedTokens.add(auth)
                    val folderId = if (auth.contains("alice")) "folder-alice" else "folder-bob"
                    jsonResponse(req, 200, """{"files":[{"id":"$folderId","name":"jizhang"}]}""")
                }
                req.method == "GET" && path.startsWith("/drive/v3/files/folder-") -> {
                    jsonResponse(req, 200, """{"id":"${path.substringAfterLast('/')}","trashed":false}""")
                }
                else -> error("Unexpected request: ${req.method} ${req.url}")
            }
        }

        val aliceCfg = WebDavConfig(
            provider = CloudSyncProvider.GOOGLE_DRIVE,
            remoteDir = "jizhang",
            googleAccountEmail = "alice@gmail.com",
            googleAuthorized = true
        )
        val bobCfg = aliceCfg.copy(googleAccountEmail = "bob@gmail.com")

        client.ensureDirectory(aliceCfg).getOrThrow()
        client.ensureDirectory(bobCfg).getOrThrow()

        assertTrue(queriedTokens.contains("Bearer token-alice@gmail.com"))
        assertTrue(queriedTokens.contains("Bearer token-bob@gmail.com"))
    }

    @Test
    fun putFile_deduplicatesConcurrentMetaFilesToBreakConflictLoop() = runTest {
        val tokenProvider = FakeTokenProvider()
        val metaFiles = mutableListOf("meta-1" to "rev1", "meta-2" to "rev1")
        val deletedIds = mutableListOf<String>()
        var updatedId: String? = null
        var serverTag = "rev2"

        val client = buildClient(tokenProvider) { req, _ ->
            val path = req.url.encodedPath
            when {
                req.method == "GET" && path == "/drive/v3/files" -> {
                    val q = req.url.queryParameter("q").orEmpty()
                    when {
                        q.contains("name='jizhang'") ->
                            jsonResponse(req, 200, """{"files":[{"id":"folder-jizhang","name":"jizhang"}]}""")
                        q.contains("name='sync_meta.json'") -> {
                            val entries = metaFiles.joinToString(",") { (id, rev) ->
                                """{"id":"$id","name":"sync_meta.json","headRevisionId":"$rev"}"""
                            }
                            jsonResponse(req, 200, """{"files":[$entries]}""")
                        }
                        else -> jsonResponse(req, 200, """{"files":[]}""")
                    }
                }
                req.method == "GET" && path == "/drive/v3/files/folder-jizhang" ->
                    jsonResponse(req, 200, """{"id":"folder-jizhang","trashed":false}""")
                req.method == "GET" && path == "/drive/v2/files/meta-1" ->
                    jsonResponse(req, 200, """{"id":"meta-1","headRevisionId":"rev2","etag":"\"rev2\""}""")
                req.method == "PUT" && path == "/upload/drive/v2/files/meta-1" -> {
                    assertEquals("\"rev2\"", req.header("If-Match"))
                    if (req.header("If-Match") != "\"$serverTag\"") jsonResponse(req, 412, "{}")
                    else jsonResponse(req, 200, "{}").also { serverTag = "rev3" }
                }
                req.method == "PATCH" && path.startsWith("/upload/drive/v3/files/") -> {
                    val id = path.substringAfterLast('/')
                    updatedId = id
                    val idx = metaFiles.indexOfFirst { it.first == id }
                    if (idx >= 0) metaFiles[idx] = id to "rev2"
                    jsonResponse(req, 200, """{"id":"$id"}""")
                }
                req.method == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                    val id = path.substringAfterLast('/')
                    deletedIds.add(id)
                    metaFiles.removeAll { it.first == id }
                    jsonResponse(req, 204, "")
                }
                else -> error("Unexpected request: ${req.method} ${req.url}")
            }
        }

        val cfg = WebDavConfig(
            provider = CloudSyncProvider.GOOGLE_DRIVE,
            remoteDir = "jizhang",
            googleAccountEmail = "alice@gmail.com",
            googleAuthorized = true
        )

        // 存在 2 份同名 sync_meta.json 时，条件写入必须报并发冲突
        val conditionalFail = client.putFileConditional(
            config = cfg,
            fileName = "sync_meta.json",
            content = """{"revision":2}""".toByteArray(),
            contentType = "application/json",
            expectedEtag = "meta-1:rev1",
            createOnly = false
        )
        assertTrue(conditionalFail.exceptionOrNull() is RemotePreconditionFailedException)

        // 强制覆盖 putFile 更新主文件并删除冗余副本
        client.putFile(cfg, "sync_meta.json", """{"revision":2}""".toByteArray(), "application/json").getOrThrow()
        assertEquals("meta-1", updatedId)
        assertEquals(listOf("meta-2"), deletedIds)
        assertEquals(1, metaFiles.size)

        // 清理后后续条件写入恢复正常，不再陷入冲突死循环
        val conditionalOk = client.putFileConditional(
            config = cfg,
            fileName = "sync_meta.json",
            content = """{"revision":3}""".toByteArray(),
            contentType = "application/json",
            expectedEtag = "meta-1:rev2",
            createOnly = false
        )
        assertTrue(conditionalOk.isSuccess)
        val stale = client.putFileConditional(cfg, "sync_meta.json", byteArrayOf(), "application/json", "meta-1:rev2", false)
        assertTrue(stale.exceptionOrNull() is RemotePreconditionFailedException)
        assertEquals("rev3", serverTag)
    }

    @Test
    fun cleanupDuplicateFiles_removesRedundantCopiesAndFolderCheckHandlesFormattedJson() = runTest {
        val tokenProvider = FakeTokenProvider()
        val metaFiles = mutableListOf("meta-latest" to "rev2", "meta-stale-1" to "rev1", "meta-stale-2" to "rev1")
        val deletedIds = mutableListOf<String>()

        val client = buildClient(tokenProvider) { req, _ ->
            val path = req.url.encodedPath
            when {
                req.method == "GET" && path == "/drive/v3/files" -> {
                    val q = req.url.queryParameter("q").orEmpty()
                    when {
                        q.contains("name='jizhang'") ->
                            jsonResponse(req, 200, """{"files":[{"id":"folder-jizhang","name":"jizhang"}]}""")
                        q.contains("name='sync_meta.json'") -> {
                            val entries = metaFiles.joinToString(",") { (id, rev) ->
                                """{"id":"$id","name":"sync_meta.json","headRevisionId":"$rev"}"""
                            }
                            jsonResponse(req, 200, """{"files":[$entries]}""")
                        }
                        else -> jsonResponse(req, 200, """{"files":[]}""")
                    }
                }
                req.method == "GET" && path == "/drive/v3/files/folder-jizhang" ->
                    // 带空格的 JSON 格式必须由 JSON 解析正确识别 trashed=false
                    jsonResponse(req, 200, """{ "id" : "folder-jizhang", "trashed" : false }""")
                req.method == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                    val id = path.substringAfterLast('/')
                    deletedIds.add(id)
                    metaFiles.removeAll { it.first == id }
                    jsonResponse(req, 204, "")
                }
                else -> error("Unexpected request: ${req.method} ${req.url}")
            }
        }

        val cfg = WebDavConfig(
            provider = CloudSyncProvider.GOOGLE_DRIVE,
            remoteDir = "jizhang",
            googleAccountEmail = "alice@gmail.com",
            googleAuthorized = true
        )

        client.ensureDirectory(cfg).getOrThrow()
        val listing = "meta-latest:rev2,meta-stale-1:rev1,meta-stale-2:rev1"
        metaFiles[1] = "meta-stale-1" to "rev3"
        assertTrue(client.cleanupDuplicateFiles(cfg, "sync_meta.json", listing).isFailure)
        assertTrue(deletedIds.isEmpty())
        metaFiles[1] = "meta-stale-1" to "rev1"
        client.cleanupDuplicateFiles(cfg, "sync_meta.json", listing).getOrThrow()

        assertEquals(listOf("meta-stale-1", "meta-stale-2"), deletedIds)
        assertEquals(listOf("meta-latest" to "rev2"), metaFiles)
    }
}
