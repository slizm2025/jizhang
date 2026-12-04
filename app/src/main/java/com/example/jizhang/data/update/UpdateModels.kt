package com.example.jizhang.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AppReleaseInfo(
    val versionCode: Int = 0,
    val versionName: String,
    val releaseNotes: String = "",
    val apkUrl: String,
    val fileName: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val publishedAt: String = "",
    val mandatory: Boolean = false
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
internal data class GitHubAssetDto(
    val name: String = "",
    val digest: String? = null,
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

/**
 * GitHub Releases 更新地址解析与镜像加速前缀工具（纯逻辑，便于单元测试）。
 */
object UpdateUrlResolver {
    const val GITHUB_OWNER = "slizm2025"
    const val GITHUB_REPO = "jizhang"

    const val LATEST_MANIFEST_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest/download/latest.json"

    const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    /**
     * 规范化用户输入的加速镜像前缀（例如 https://gh.example.com 或 https://gh.example.com/）。
     * 仅接受 http/https，不合法或为空时返回空字符串。
     */
    fun normalizeMirrorPrefix(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return ""
        }
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    /**
     * 为 GitHub 下载地址叠加可选镜像前缀；若镜像为空或已包含该前缀则直接返回原地址。
     */
    fun applyMirror(targetUrl: String, rawMirrorPrefix: String): String {
        val prefix = normalizeMirrorPrefix(rawMirrorPrefix)
        if (prefix.isEmpty()) return targetUrl
        if (targetUrl.startsWith(prefix, ignoreCase = true)) return targetUrl
        return "$prefix$targetUrl"
    }

    /**
     * 返回候选请求顺序：配置了加速前缀时优先走加速前缀，失败自动回退直连 GitHub。
     */
    fun buildCandidateUrls(targetUrl: String, rawMirrorPrefix: String): List<String> {
        val mirrored = applyMirror(targetUrl, rawMirrorPrefix)
        return if (mirrored == targetUrl) {
            listOf(targetUrl)
        } else {
            listOf(mirrored, targetUrl)
        }
    }
}

/**
 * 更新清单解析与版本号比对工具（优先解析 latest.json，自动兼容回退解析 GitHub Releases API）。
 */
object ReleaseManifestParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val buildCodeRegex = Regex("""-b(\d+)\.apk$""", RegexOption.IGNORE_CASE)

    fun parseLatestManifest(rawJson: String): AppReleaseInfo? {
        val parsed = runCatching { json.decodeFromString<AppReleaseInfo>(rawJson) }.getOrNull()
            ?: return null
        if (parsed.apkUrl.isBlank() || parsed.versionName.isBlank()) return null
        return parsed.copy(
            versionName = normalizeVersionName(parsed.versionName),
            fileName = parsed.fileName.ifBlank { extractFileName(parsed.apkUrl) }
        )
    }

    fun parseGitHubReleaseApi(rawJson: String): AppReleaseInfo? {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(rawJson) }.getOrNull()
            ?: return null
        val apkAsset = dto.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        } ?: return null

        val versionName = normalizeVersionName(dto.tagName.ifBlank { dto.name })
        if (versionName.isBlank()) return null
        val inferredCode = buildCodeRegex.find(apkAsset.name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        return AppReleaseInfo(
            versionCode = inferredCode,
            versionName = versionName,
            releaseNotes = dto.body.trim(),
            apkUrl = apkAsset.browserDownloadUrl,
            fileName = apkAsset.name,
            sha256 = apkAsset.digest?.takeIf { it.startsWith("sha256:") }?.substringAfter(':').orEmpty(),
            sizeBytes = apkAsset.size,
            publishedAt = dto.publishedAt,
            mandatory = false
        )
    }

    /**
     * 判断远端版本是否高于当前安装版本：
     * 1. 若远端提供有效 versionCode (> 0)，优先以 versionCode 严格判断；
     * 2. 否则按语义化版本号 (x.y.z) 逐段比较。
     */
    fun isNewerVersion(
        remote: AppReleaseInfo,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (remote.versionCode > 0) {
            if (remote.versionCode != currentVersionCode) {
                return remote.versionCode > currentVersionCode
            }
            return compareSemVer(remote.versionName, currentVersionName) > 0
        }
        return compareSemVer(remote.versionName, currentVersionName) > 0
    }

    fun normalizeVersionName(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    fun compareSemVer(remote: String, current: String): Int {
        val rParts = parseVersionParts(remote)
        val cParts = parseVersionParts(current)
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv.compareTo(cv)
        }
        return 0
    }

    private fun parseVersionParts(version: String): List<Int> {
        val clean = normalizeVersionName(version).substringBefore("-")
        return clean.split(".").map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    private fun extractFileName(url: String): String {
        val clean = url.substringBefore("?").substringAfterLast("/")
        return if (clean.endsWith(".apk", ignoreCase = true)) clean else "jizhang-update.apk"
    }
}
