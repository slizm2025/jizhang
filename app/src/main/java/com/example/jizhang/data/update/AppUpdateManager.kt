package com.example.jizhang.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * 负责 GitHub Releases 更新检查、带进度 APK 流式下载、SHA-256 完整性校验与系统安装器唤起。
 */
object AppUpdateManager {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 6
    private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024 // 2 MB 清单响应上限
    private const val MAX_APK_BYTES = 200L * 1024 * 1024 // 200 MB APK 下载上限
    private const val UPDATES_SUBDIR = "updates"
    private const val USER_AGENT = "JiZhang-Android-Updater"

    suspend fun checkForUpdate(
        currentVersionCode: Int,
        currentVersionName: String,
        mirrorPrefix: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var lastError: String? = null

        // 1. 优先直连 GitHub 官方源拉取 latest.json，直连不可达时再回退用户配置的 HTTPS 镜像
        val manifestUrls = UpdateUrlResolver.buildManifestCandidateUrls(mirrorPrefix)
        for (url in manifestUrls) {
            try {
                val body = fetchTextWithRedirects(url, acceptHeader = "application/json")
                val info = ReleaseManifestParser.parseLatestManifest(body)
                if (info != null) {
                    return@withContext evaluateRelease(info, currentVersionCode, currentVersionName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
        }

        // 2. 回退尝试 GitHub Releases API（兼容尚未附带 latest.json 的手动 Release）
        try {
            val apiBody = fetchTextWithRedirects(
                urlStr = UpdateUrlResolver.GITHUB_LATEST_RELEASE_API,
                acceptHeader = "application/vnd.github+json"
            )
            val info = ReleaseManifestParser.parseGitHubReleaseApi(apiBody)
            if (info != null) {
                return@withContext evaluateRelease(info, currentVersionCode, currentVersionName)
            }
            return@withContext UpdateCheckResult.UpToDate
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpNotFoundException) {
            return@withContext UpdateCheckResult.UpToDate
        } catch (e: Exception) {
            val detail = e.message ?: lastError ?: "网络连接失败"
            return@withContext UpdateCheckResult.Error(detail)
        }
    }

    internal fun evaluateRelease(
        remote: AppReleaseInfo,
        currentVersionCode: Int,
        currentVersionName: String
    ): UpdateCheckResult {
        if (!ReleaseManifestParser.isNewerVersion(remote, currentVersionCode, currentVersionName)) {
            return UpdateCheckResult.UpToDate
        }
        val normalizedSha = ReleaseManifestParser.normalizeSha256(remote.sha256)
        if (!ReleaseManifestParser.isValidSha256(normalizedSha)) {
            return UpdateCheckResult.Error("此版本缺少有效的 SHA-256 校验值，暂不允许自动更新")
        }
        if (!UpdateUrlResolver.isTrustedApkUrl(remote.apkUrl)) {
            return UpdateCheckResult.Error("安装包下载地址不在受信任的官方发布源中")
        }
        return UpdateCheckResult.UpdateAvailable(remote.copy(sha256 = normalizedSha))
    }

    internal fun sanitizeApkFileName(rawName: String, versionName: String): String {
        val fallback = "jizhang-v${versionName.replace(Regex("""[^a-zA-Z0-9._-]"""), "_").ifBlank { "update" }}.apk"
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("""[^a-zA-Z0-9._-]"""), "_").trimStart('.')
        if (cleaned.isEmpty() || cleaned == "." || cleaned == ".." || cleaned.contains("..")) {
            return fallback
        }
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    /**
     * 流式下载 APK 至应用专属缓存目录 `cacheDir/updates/`，同步计算 SHA-256 并做完整性校验。
     */
    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        mirrorPrefix: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val expectedSha = ReleaseManifestParser.normalizeSha256(release.sha256)
        require(ReleaseManifestParser.isValidSha256(expectedSha)) { "此版本缺少有效的 SHA-256 校验值，无法验证安装包" }
        require(UpdateUrlResolver.isTrustedApkUrl(release.apkUrl)) { "安装包下载地址不受信任" }
        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        val canonicalDir = updatesDir.canonicalFile
        // 清理旧的缓存安装包
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                file.delete()
            }
        }

        val safeName = sanitizeApkFileName(release.fileName, release.versionName)
        val targetFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")
        require(targetFile.canonicalFile.parentFile == canonicalDir && partFile.canonicalFile.parentFile == canonicalDir) {
            "安装包缓存路径无效"
        }

        val candidates = UpdateUrlResolver.buildCandidateUrls(release.apkUrl, mirrorPrefix)
        var lastException: Exception? = null

        for (candidateUrl in candidates) {
            try {
                if (partFile.exists()) partFile.delete()
                val actualSha256 = streamDownload(
                    urlStr = candidateUrl,
                    destFile = partFile,
                    expectedTotalBytes = release.sizeBytes,
                    onProgress = onProgress
                )

                // SHA-256 校验（防半截包或劫持）
                if (!actualSha256.equals(expectedSha, ignoreCase = true)) {
                    partFile.delete()
                    throw IOException("安装包校验失败（SHA-256 不一致），请重试下载")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                return@withContext targetFile
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                lastException = e
                coroutineContext.ensureActive()
            }
        }

        throw lastException ?: IOException("下载安装包失败")
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun fetchTextWithRedirects(urlStr: String, acceptHeader: String): String {
        val conn = openConnectionFollowingRedirects(urlStr, acceptHeader)
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                throw HttpNotFoundException("HTTP 404")
            }
            if (code !in 200..299) {
                throw IOException("服务器响应异常（HTTP $code）")
            }
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_MANIFEST_BYTES) {
                        throw IOException("更新清单响应体积异常")
                    }
                    out.write(buf, 0, read)
                }
                return out.toString(Charsets.UTF_8.name())
            }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun streamDownload(
        urlStr: String,
        destFile: File,
        expectedTotalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): String {
        val conn = openConnectionFollowingRedirects(urlStr, acceptHeader = "*/*")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("下载失败（HTTP $code）")
            }
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: expectedTotalBytes
            if (contentLength > MAX_APK_BYTES) {
                throw IOException("安装包体积超过安全上限")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastEmitBytes = 0L

            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > MAX_APK_BYTES) {
                            throw IOException("安装包下载体积超过安全上限")
                        }
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        if (downloaded - lastEmitBytes >= 128 * 1024L || (contentLength > 0 && downloaded >= contentLength)) {
                            lastEmitBytes = downloaded
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, if (contentLength > 0) contentLength else downloaded)
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            conn.disconnect()
        }
    }

    internal fun validateHttpsUrl(urlStr: String) {
        val uri = runCatching { URI(urlStr) }.getOrNull()
            ?: throw IOException("无效的更新地址")
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            throw IOException("仅允许通过 HTTPS 访问更新资源")
        }
    }

    private fun openConnectionFollowingRedirects(urlStr: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = urlStr
        repeat(MAX_REDIRECTS) {
            validateHttpsUrl(currentUrl)
            val conn = (URL(currentUrl).openConnection() as? HttpURLConnection
                ?: throw IOException("不支持的协议")).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", acceptHeader)
            }
            val code = try {
                conn.responseCode
            } catch (e: Exception) {
                conn.disconnect()
                throw e
            }
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("重定向缺少目标地址")
                }
                val resolved = URL(URL(currentUrl), location).toString()
                validateHttpsUrl(resolved)
                currentUrl = resolved
            } else {
                return conn
            }
        }
        throw IOException("重定向次数过多")
    }

    private class HttpNotFoundException(message: String) : IOException(message)
}
