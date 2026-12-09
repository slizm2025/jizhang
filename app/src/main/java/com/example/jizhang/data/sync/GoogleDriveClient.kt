package com.example.jizhang.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class GoogleDriveAccountInfo(
    val email: String,
    val displayName: String
)

@Serializable
private data class DriveAboutResponse(
    val user: DriveUserDto? = null
)

@Serializable
private data class DriveUserDto(
    val displayName: String = "",
    val emailAddress: String = ""
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileDto> = emptyList()
)

@Serializable
private data class DriveFileDto(
    val id: String = "",
    val etag: String = "",
    val name: String = "",
    val modifiedTime: String = "",
    val headRevisionId: String = "",
    val version: String = ""
)

@Serializable
private data class DriveCreateMetadata(
    val name: String,
    val mimeType: String? = null,
    val parents: List<String> = emptyList()
)

@Serializable
private data class DriveFolderStatusDto(
    val id: String = "",
    val trashed: Boolean = false
)

/**
 * 轻量级 Google Drive REST API v3 客户端（基于现有 OkHttp，零重型 Google Java SDK 依赖）。
 *
 * - 使用最小权限 scope (`drive.file`) 在用户的「我的云端硬盘」下维护可见目录（如 `/jizhang`）。
 * - 复用同一套 [WebDavTransport] 接口与原子发布语义（先写数据文件，再写 `sync_meta.json`）。
 * - 遇到 401 自动清除内存缓存令牌并静默重试一次。
 */
class GoogleDriveClient(
    private val tokenProvider: GoogleDriveTokenProvider,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build(),
    private val apiBaseUrl: String = "https://www.googleapis.com/drive/v3",
    private val uploadBaseUrl: String = "https://www.googleapis.com/upload/drive/v3"
) : WebDavTransport {

    companion object {
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val folderIdCache = ConcurrentHashMap<String, String>()

    fun clearCache() {
        folderIdCache.clear()
    }

    /**
     * 使用指定 Access Token 查询当前 Google 账号信息（邮箱与昵称）。
     */
    suspend fun fetchAccountInfo(accessToken: String): Result<GoogleDriveAccountInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$apiBaseUrl/about".toHttpUrl().newBuilder()
                .addQueryParameter("fields", "user(displayName,emailAddress)")
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (resp.code !in 200..299) {
                    throw buildHttpException(resp.code, bodyStr, "获取 Google 云盘账号信息失败")
                }
                val parsed = json.decodeFromString<DriveAboutResponse>(bodyStr)
                GoogleDriveAccountInfo(
                    email = parsed.user?.emailAddress?.trim().orEmpty(),
                    displayName = parsed.user?.displayName?.trim().orEmpty()
                )
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val info = fetchAccountInfo(token).getOrThrow()
            val label = info.email.ifBlank { info.displayName.ifBlank { "Google 云盘" } }
            "连接成功 (Google 云盘 · $label)"
        }
    }

    override suspend fun ensureDirectory(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            // Resolve the path once per sync; a cached folder may now have a same-name sibling.
            folderIdCache.remove(cacheKey(config))
            resolveFolderId(config, token, createIfMissing = true)
            Unit
        }
    }

    override suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?> =
        getFileWithVersion(config, fileName).map { it?.bytes }

    override suspend fun getFileWithVersion(
        config: WebDavConfig,
        fileName: String
    ): Result<RemoteFileContent?> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val folderId = resolveFolderId(config, token, createIfMissing = false) ?: return@withFreshToken null
            val files = findAllFilesInFolder(token, folderId, fileName)
            val file = files.firstOrNull() ?: return@withFreshToken null

            val downloadUrl = "$apiBaseUrl/files/${file.id}".toHttpUrl().newBuilder()
                .addQueryParameter("alt", "media")
                .build()
            val req = Request.Builder()
                .url(downloadUrl)
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> {
                        val bytes = resp.body?.bytes() ?: ByteArray(0)
                        RemoteFileContent(bytes = bytes, etag = versionTagForListing(files))
                    }
                    404 -> {
                        folderIdCache.remove(cacheKey(config))
                        null
                    }
                    else -> throw buildHttpException(resp.code, resp.body?.string().orEmpty(), "拉取 Google 云盘文件失败")
                }
            }
        }
    }

    override suspend fun putFile(
        config: WebDavConfig,
        fileName: String,
        content: ByteArray,
        contentType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val folderId = resolveFolderId(config, token, createIfMissing = true)
                ?: throw IOException("无法定位 Google 云盘目录 ${config.displayRemotePath()}")
            val existingFiles = findAllFilesInFolder(token, folderId, fileName)

            if (existingFiles.isNotEmpty()) {
                updateExistingFile(token, existingFiles.first().id, content, contentType)
                // 清理历史并发写入产生的同名副本，防止后续条件发布陷入永久冲突循环
                existingFiles.drop(1).forEach { dup ->
                    deleteFileById(token, dup.id)
                }
            } else {
                createNewFile(token, folderId, fileName, content, contentType)
            }
        }
    }

    override suspend fun putFileConditional(
        config: WebDavConfig,
        fileName: String,
        content: ByteArray,
        contentType: String,
        expectedEtag: String?,
        createOnly: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val folderId = resolveFolderId(config, token, createIfMissing = true)
                ?: throw IOException("无法定位 Google 云盘目录 ${config.displayRemotePath()}")
            val existingFiles = findAllFilesInFolder(token, folderId, fileName)
            if (createOnly) {
                if (existingFiles.isNotEmpty()) {
                    throw RemotePreconditionFailedException("Google 云盘已存在其他设备创建的同步元数据")
                }
                createNewFile(token, folderId, fileName, content, contentType)
            } else if (!expectedEtag.isNullOrBlank()) {
                if (existingFiles.isEmpty()) {
                    throw RemotePreconditionFailedException("Google 云盘同步元数据已被删除")
                }
                if (existingFiles.size > 1) {
                    throw RemotePreconditionFailedException("Google 云盘检测到并发同名同步元数据")
                }
                val current = existingFiles.first()
                if (buildVersionTag(current) != expectedEtag) {
                    throw RemotePreconditionFailedException("Google 云盘同步元数据已被其他设备更新")
                }
                // v2 exposes the resource ETag and revision together; never use a list revision as an HTTP ETag.
                val url = "${apiBaseUrl.removeSuffix("/v3")}/v2/files/${current.id}".toHttpUrl().newBuilder()
                    .addQueryParameter("fields", "id,headRevisionId,version,etag").build()
                val request = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
                val resource = client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw buildHttpException(response.code, body, "读取 Google 云盘版本失败")
                    json.decodeFromString<DriveFileDto>(body)
                }
                if (buildVersionTag(resource) != expectedEtag || resource.etag.isBlank()) {
                    throw RemotePreconditionFailedException("无法确认 Google 云盘同步版本，请重新同步")
                }
                updateExistingFile(token, current.id, content, contentType, resource.etag)
            } else {
                if (existingFiles.isNotEmpty()) {
                    updateExistingFile(token, existingFiles.first().id, content, contentType)
                    existingFiles.drop(1).forEach { dup ->
                        deleteFileById(token, dup.id)
                    }
                } else {
                    createNewFile(token, folderId, fileName, content, contentType)
                }
            }
        }
    }

    override suspend fun deleteFile(config: WebDavConfig, fileName: String): Result<Unit> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val folder = resolveFolderId(config, token, createIfMissing = false) ?: return@withFreshToken
            val ids = findAllFileIdsInFolder(token, folder, fileName)
            for (id in ids) {
                deleteFileById(token, id)
            }
        }
    }

    override suspend fun cleanupDuplicateFiles(config: WebDavConfig, fileName: String, expectedEtag: String?): Result<Unit> = withContext(Dispatchers.IO) {
        withFreshToken(config) { token ->
            val folder = resolveFolderId(config, token, createIfMissing = false) ?: return@withFreshToken
            val files = findAllFilesInFolder(token, folder, fileName)
            if (files.size > 1) {
                check(versionTagForListing(files) == expectedEtag) { "云端副本已变化，未清理，请重新同步" }
                files.drop(1).forEach { dup ->
                    deleteFileById(token, dup.id)
                }
            }
        }
    }

    private fun deleteFileById(token: String, id: String) {
        val req = Request.Builder()
            .url("$apiBaseUrl/files/$id")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw buildHttpException(resp.code, resp.body?.string().orEmpty(), "清理旧备份失败")
            }
        }
    }

    private suspend fun <T> withFreshToken(
        config: WebDavConfig,
        block: suspend (token: String) -> T
    ): Result<T> {
        val firstToken = tokenProvider.getAccessToken(config).getOrElse { return Result.failure(it) }
        return try {
            Result.success(block(firstToken))
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnauthorizedDriveException) {
            // 令牌过期：清除缓存后静默刷新并重试一次
            tokenProvider.invalidateCachedToken()
            val refreshed = tokenProvider.getAccessToken(config).getOrElse { return Result.failure(it) }
            runCatching { block(refreshed) }.onFailure { if (it is CancellationException) throw it }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveFolderId(
        config: WebDavConfig,
        token: String,
        createIfMissing: Boolean
    ): String? {
        val segments = config.normalizedRemoteDirSegments()
        if (segments.isEmpty()) return "root"

        val key = cacheKey(config)
        val cached = folderIdCache[key]
        if (!cached.isNullOrBlank()) {
            // 确认缓存目录仍存在且未被删除
            if (isFolderActive(token, cached)) {
                return cached
            }
            folderIdCache.remove(key)
        }

        var parentId = "root"
        for (segment in segments) {
            val found = findFolderId(token, parentId, segment)
            parentId = when {
                found != null -> found
                createIfMissing -> {
                    createFolder(token, parentId, segment)
                    findFolderId(token, parentId, segment) ?: throw IOException("新建的云盘目录尚不可见，请稍后重试")
                }
                else -> return null
            }
        }
        folderIdCache[key] = parentId
        return parentId
    }

    private fun isFolderActive(token: String, folderId: String): Boolean {
        val url = "$apiBaseUrl/files/$folderId".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "id,trashed")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException("Google 授权已过期")
            if (resp.code !in 200..299) return false
            val body = resp.body?.string().orEmpty()
            val status = runCatching { json.decodeFromString<DriveFolderStatusDto>(body) }.getOrNull()
            return status != null && !status.trashed
        }
    }

    private fun findFolderId(token: String, parentId: String, folderName: String): String? {
        val query = "name='${escapeDriveQuery(folderName)}' and '$parentId' in parents and mimeType='$FOLDER_MIME_TYPE' and trashed=false"
        val folders = queryFiles(token, query)
        if (folders.size > 1) throw IOException("Google 云盘有多个名为「$folderName」的目录。请保留目标目录名称，将其他目录改名后重试。")
        return folders.singleOrNull()?.id
    }

    private fun findFileIdInFolder(token: String, folderId: String, fileName: String): String? {
        return findAllFileIdsInFolder(token, folderId, fileName).firstOrNull()
    }

    private fun findAllFileIdsInFolder(token: String, folderId: String, fileName: String): List<String> {
        return findAllFilesInFolder(token, folderId, fileName).map { it.id }
    }

    private fun findAllFilesInFolder(token: String, folderId: String, fileName: String): List<DriveFileDto> {
        val query = "name='${escapeDriveQuery(fileName)}' and '$folderId' in parents and mimeType!='$FOLDER_MIME_TYPE' and trashed=false"
        return queryFiles(token, query)
    }

    private fun buildVersionTag(file: DriveFileDto): String {
        val rev = file.headRevisionId.ifBlank { file.version.ifBlank { file.modifiedTime } }
        return if (rev.isNotBlank()) "${file.id}:$rev" else file.id
    }

    private fun versionTagForListing(files: List<DriveFileDto>): String = files.joinToString(",", transform = ::buildVersionTag)

    private fun queryFiles(token: String, query: String): List<DriveFileDto> {
        val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name,modifiedTime,headRevisionId,version)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "20")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (resp.code !in 200..299) {
                throw buildHttpException(resp.code, bodyStr, "检索 Google 云盘文件失败")
            }
            val parsed = json.decodeFromString<DriveFileListResponse>(bodyStr)
            return parsed.files.filter { it.id.isNotBlank() }
        }
    }

    private fun createFolder(token: String, parentId: String, folderName: String): String {
        val metaJson = json.encodeToString(
            DriveCreateMetadata(
                name = folderName,
                mimeType = FOLDER_MIME_TYPE,
                parents = listOf(parentId)
            )
        )
        val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "id,name")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .post(metaJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (resp.code !in 200..299) {
                throw buildHttpException(resp.code, bodyStr, "创建 Google 云盘目录「$folderName」失败")
            }
            val created = json.decodeFromString<DriveFileDto>(bodyStr)
            if (created.id.isBlank()) throw IOException("创建目录未返回有效 ID")
            return created.id
        }
    }

    private fun updateExistingFile(
        token: String,
        fileId: String,
        content: ByteArray,
        contentType: String,
        ifMatch: String? = null
    ) {
        val base = if (ifMatch == null) uploadBaseUrl else "${uploadBaseUrl.removeSuffix("/v3")}/v2"
        val url = "$base/files/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "media")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .apply { if (ifMatch != null) header("If-Match", ifMatch) }
            .method(if (ifMatch == null) "PATCH" else "PUT", content.toRequestBody(contentType.toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (ifMatch != null && resp.code == 412) throw RemotePreconditionFailedException("Google 云盘同步元数据已被其他设备更新")
            if (resp.code !in 200..299) {
                throw buildHttpException(resp.code, bodyStr, "更新 Google 云盘文件失败")
            }
        }
    }

    private fun createNewFile(
        token: String,
        folderId: String,
        fileName: String,
        content: ByteArray,
        contentType: String
    ) {
        val boundary = "jizhang_drive_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = json.encodeToString(
            DriveCreateMetadata(
                name = fileName,
                parents = listOf(folderId)
            )
        )
        val bodyBytes = buildMultipartRelatedBody(
            boundary = boundary,
            metadataJson = metadataJson,
            contentType = contentType,
            content = content
        )
        val url = "$uploadBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .post(bodyBytes.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (resp.code !in 200..299) {
                throw buildHttpException(resp.code, bodyStr, "上传文件至 Google 云盘失败")
            }
        }
    }

    internal fun buildMultipartRelatedBody(
        boundary: String,
        metadataJson: String,
        contentType: String,
        content: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
        out.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
        out.write(metadataJson.toByteArray(Charsets.UTF_8))
        out.write("\r\n--$boundary\r\n".toByteArray(Charsets.UTF_8))
        out.write("Content-Type: $contentType\r\n\r\n".toByteArray(Charsets.UTF_8))
        out.write(content)
        out.write("\r\n--$boundary--".toByteArray(Charsets.UTF_8))
        return out.toByteArray()
    }

    internal fun escapeDriveQuery(raw: String): String {
        return raw.replace("\\", "\\\\").replace("'", "\\'")
    }

    private fun cacheKey(config: WebDavConfig): String {
        return "${config.googleAccountEmail.trim().lowercase()}|${config.displayRemotePath()}"
    }

    private fun buildHttpException(code: Int, body: String, fallbackPrefix: String): IOException {
        return when (code) {
            401 -> UnauthorizedDriveException("Google 授权已过期（401），请重新连接 Google 账号")
            403 -> {
                val lower = body.lowercase()
                when {
                    lower.contains("accessnotconfigured") || lower.contains("has not been used in project") ->
                        IOException("请在 Google Cloud 控制台启用 Google Drive API（403）")
                    lower.contains("storagequotaexceeded") ->
                        IOException("Google 云盘存储空间不足（403）")
                    else -> IOException("无权访问 Google 云盘（403），请确认已授予 Drive 权限")
                }
            }
            404 -> IOException("Google 云盘目标文件或目录不存在（404）")
            429 -> IOException("Google 云盘请求过于频繁（429），请稍后重试")
            else -> IOException("$fallbackPrefix（HTTP $code）")
        }
    }

    private class UnauthorizedDriveException(message: String) : IOException(message)
}

/**
 * 统一路由层：根据当前配置自动分发至 WebDAV 或 Google 云盘传输客户端。
 */
class RoutingCloudSyncTransport(
    private val webDavTransport: WebDavTransport = OkHttpWebDavClient(),
    private val googleDriveTransport: WebDavTransport
) : WebDavTransport {

    private fun resolve(config: WebDavConfig): WebDavTransport = when (config.provider) {
        CloudSyncProvider.WEBDAV -> webDavTransport
        CloudSyncProvider.GOOGLE_DRIVE -> googleDriveTransport
    }

    override suspend fun testConnection(config: WebDavConfig): Result<String> =
        resolve(config).testConnection(config)

    override suspend fun ensureDirectory(config: WebDavConfig): Result<Unit> =
        resolve(config).ensureDirectory(config)

    override suspend fun deleteFile(config: WebDavConfig, fileName: String): Result<Unit> =
        resolve(config).deleteFile(config, fileName)

    override suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?> =
        resolve(config).getFile(config, fileName)

    override suspend fun getFileWithVersion(config: WebDavConfig, fileName: String): Result<RemoteFileContent?> =
        resolve(config).getFileWithVersion(config, fileName)

    override suspend fun putFile(
        config: WebDavConfig,
        fileName: String,
        content: ByteArray,
        contentType: String
    ): Result<Unit> = resolve(config).putFile(config, fileName, content, contentType)

    override suspend fun putFileConditional(
        config: WebDavConfig,
        fileName: String,
        content: ByteArray,
        contentType: String,
        expectedEtag: String?,
        createOnly: Boolean
    ): Result<Unit> = resolve(config).putFileConditional(config, fileName, content, contentType, expectedEtag, createOnly)

    override suspend fun cleanupDuplicateFiles(config: WebDavConfig, fileName: String, expectedEtag: String?): Result<Unit> =
        resolve(config).cleanupDuplicateFiles(config, fileName, expectedEtag)
}
