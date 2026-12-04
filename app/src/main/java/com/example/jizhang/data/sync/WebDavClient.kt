package com.example.jizhang.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

interface WebDavTransport {
    suspend fun deleteFile(config: WebDavConfig, fileName: String): Result<Unit>
    suspend fun testConnection(config: WebDavConfig): Result<String>
    suspend fun ensureDirectory(config: WebDavConfig): Result<Unit>
    suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?>
    suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String): Result<Unit>
}

class OkHttpWebDavClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : WebDavTransport {

    companion object {
        private val EMPTY_XML = "<?xml version=\"1.0\" encoding=\"utf-8\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>"
            .toRequestBody("application/xml; charset=utf-8".toMediaType())
    }

    override suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val baseUrl = config.normalizedServerUrl()
            val auth = Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

            // 优先使用 WebDAV 标准 PROPFIND (Depth: 0)，兼容坚果云 / Nextcloud / Alist / Nginx
            val propfindReq = Request.Builder()
                .url(baseUrl)
                .header("Authorization", auth)
                .header("Depth", "0")
                .method("PROPFIND", EMPTY_XML)
                .build()

            client.newCall(propfindReq).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> return@runCatching "连接成功 (${config.providerDisplayName()})"
                    401 -> throw IOException("认证失败（401），请检查账号或应用专用密码")
                    403 -> throw IOException("无权访问（403），请检查账号权限或 WebDAV 目录权限")
                    404 -> throw IOException("服务地址不存在（404），请检查 WebDAV 地址是否完整")
                    405 -> {
                        // 少数轻量化 WebDAV 根路径不支持 PROPFIND，回退 OPTIONS 探测
                        val optReq = Request.Builder()
                            .url(baseUrl)
                            .header("Authorization", auth)
                            .method("OPTIONS", null)
                            .build()
                        client.newCall(optReq).execute().use { optResp ->
                            if (optResp.code in 200..299) {
                                return@runCatching "连接成功 (${config.providerDisplayName()})"
                            }
                            throw IOException("服务器返回 HTTP ${optResp.code}")
                        }
                    }
                    else -> throw IOException("服务器返回 HTTP ${resp.code} ${resp.message}")
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun ensureDirectory(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val segments = config.normalizedRemoteDirSegments()
            if (segments.isEmpty()) return@runCatching

            val auth = Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)
            var currentUrl = config.normalizedServerUrl()

            for (segment in segments) {
                currentUrl += "${encodeSegment(segment)}/"
                val mkcolReq = Request.Builder()
                    .url(currentUrl)
                    .header("Authorization", auth)
                    .method("MKCOL", ByteArray(0).toRequestBody(null))
                    .build()

                client.newCall(mkcolReq).execute().use { resp ->
                    when (resp.code) {
                        // 201 创建成功；405/301/302/409 通常表示目录已存在
                        201, 200, 204, 301, 302, 405 -> Unit
                        409 -> {
                            // 409 在部分服务端也可能是已存在或父目录未建，额外用 HEAD/PROPFIND 确认是否已存在
                            val checkReq = Request.Builder()
                                .url(currentUrl)
                                .header("Authorization", auth)
                                .header("Depth", "0")
                                .method("PROPFIND", EMPTY_XML)
                                .build()
                            client.newCall(checkReq).execute().use { checkResp ->
                                if (checkResp.code !in 200..299) {
                                    throw IOException("无法创建远端目录「${config.displayRemotePath()}」(HTTP 409)")
                                }
                            }
                        }
                        401 -> throw IOException("WebDAV 认证失败（401），请检查应用密码")
                        403 -> throw IOException("无权创建目录「$segment」（403）")
                        else -> throw IOException("创建目录失败（HTTP ${resp.code}）")
                    }
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val url = buildFileUrl(config, fileName)
            val auth = Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

            val req = Request.Builder()
                .url(url)
                .header("Authorization", auth)
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> resp.body?.bytes() ?: ByteArray(0)
                    404 -> null
                    401 -> throw IOException("WebDAV 认证失败（401），请检查账号或应用密码")
                    403 -> throw IOException("无权读取云端文件（403）")
                    else -> throw IOException("拉取云端文件失败（HTTP ${resp.code}）")
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun putFile(
        config: WebDavConfig,
        fileName: String,
        content: ByteArray,
        contentType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val url = buildFileUrl(config, fileName)
            val auth = Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

            val req = Request.Builder()
                .url(url)
                .header("Authorization", auth)
                .put(content.toRequestBody(contentType.toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> Unit
                    401 -> throw IOException("WebDAV 认证失败（401），请检查账号或应用密码")
                    403 -> throw IOException("无权写入云端文件（403）")
                    507 -> throw IOException("云端网盘空间不足（507）")
                    else -> throw IOException("上传云端文件失败（HTTP ${resp.code}）")
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun deleteFile(config: WebDavConfig, fileName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val req = Request.Builder().url(buildFileUrl(config, fileName))
                .header("Authorization", Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8))
                .delete().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) throw IOException("清理旧备份失败（HTTP ${resp.code}）")
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    internal fun buildFileUrl(config: WebDavConfig, fileName: String): String {
        val base = config.normalizedServerUrl()
        val segs = config.normalizedRemoteDirSegments().joinToString("/") { encodeSegment(it) }
        val encodedFile = encodeSegment(fileName)
        return if (segs.isEmpty()) {
            "$base$encodedFile"
        } else {
            "$base$segs/$encodedFile"
        }
    }

    private fun encodeSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    private fun validateConfig(config: WebDavConfig) {
        val url = config.normalizedServerUrl()
        require(url.startsWith("https://", ignoreCase = true)) {
            "WebDAV 地址需以 https:// 开头（禁止明文 HTTP 传输凭据与账本数据）"
        }
        require(config.username.isNotBlank()) { "请填写 WebDAV 账号" }
        require(config.password.isNotBlank()) { "请填写 WebDAV 密码 / 应用密码" }
    }
}
