package com.example.jizhang.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateModelsTest {

    @Test
    fun mirrorPrefixNormalizationAndCandidates() {
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("   "))
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("ftp://invalid.example.com"))
        assertEquals("https://gh.example.com/", UpdateUrlResolver.normalizeMirrorPrefix("https://gh.example.com"))
        assertEquals("https://gh.example.com/", UpdateUrlResolver.normalizeMirrorPrefix("https://gh.example.com/"))

        val target = UpdateUrlResolver.LATEST_MANIFEST_URL
        assertEquals(listOf(target), UpdateUrlResolver.buildCandidateUrls(target, ""))
        assertEquals(
            listOf("https://gh.example.com/$target", target),
            UpdateUrlResolver.buildCandidateUrls(target, "https://gh.example.com")
        )
    }

    @Test
    fun parseLatestManifestAndCompareVersions() {
        val raw = """
            {
              "versionCode": 5,
              "versionName": "v1.3.0",
              "releaseNotes": "- 新增自动更新\n- 一级分类拖拽排序",
              "apkUrl": "https://github.com/slizm2025/jizhang/releases/download/v1.3.0/jizhang-v1.3.0-b5.apk",
              "sha256": "abc123",
              "sizeBytes": 62000000
            }
        """.trimIndent()

        val info = ReleaseManifestParser.parseLatestManifest(raw)
        assertNotNull(info)
        assertEquals(5, info!!.versionCode)
        assertEquals("1.3.0", info.versionName)
        assertEquals("jizhang-v1.3.0-b5.apk", info.fileName)

        assertTrue(ReleaseManifestParser.isNewerVersion(info, currentVersionCode = 4, currentVersionName = "1.2.0"))
        assertFalse(ReleaseManifestParser.isNewerVersion(info, currentVersionCode = 5, currentVersionName = "1.3.0"))
        assertFalse(ReleaseManifestParser.isNewerVersion(info, currentVersionCode = 6, currentVersionName = "1.4.0"))
    }

    @Test
    fun parseGitHubReleaseApiFallback() {
        val apiJson = """
            {
              "tag_name": "v1.2.5",
              "body": "修复若干问题",
              "published_at": "2026-12-04T04:00:00Z",
              "assets": [
                {
                  "name": "latest.json",
                  "size": 320,
                  "browser_download_url": "https://github.com/slizm2025/jizhang/releases/download/v1.2.5/latest.json"
                },
                {
                  "name": "jizhang-v1.2.5-b7.apk",
                  "size": 60123456,
                  "browser_download_url": "https://github.com/slizm2025/jizhang/releases/download/v1.2.5/jizhang-v1.2.5-b7.apk"
                }
              ]
            }
        """.trimIndent()

        val info = ReleaseManifestParser.parseGitHubReleaseApi(apiJson)
        assertNotNull(info)
        assertEquals("1.2.5", info!!.versionName)
        assertEquals(7, info.versionCode)
        assertEquals("jizhang-v1.2.5-b7.apk", info.fileName)
        assertEquals(60123456L, info.sizeBytes)
    }

    @Test
    fun semVerFallbackWhenVersionCodeMissing() {
        val remote = AppReleaseInfo(
            versionCode = 0,
            versionName = "1.2.1",
            apkUrl = "https://github.com/slizm2025/jizhang/releases/download/v1.2.1/app.apk"
        )
        assertTrue(ReleaseManifestParser.isNewerVersion(remote, currentVersionCode = 4, currentVersionName = "1.2.0"))
        assertFalse(ReleaseManifestParser.isNewerVersion(remote, currentVersionCode = 4, currentVersionName = "1.2.1"))
        assertFalse(ReleaseManifestParser.isNewerVersion(remote, currentVersionCode = 4, currentVersionName = "1.3.0"))

        assertNull(ReleaseManifestParser.parseLatestManifest("""{"versionName":"1.0.0"}"""))
    }

    @Test
    fun mirrorAndManifestEnforceHttpsTrustedOriginAndEarlySha256() {
        // 拒绝明文 http://、空 host、空白与 query
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("http://mirror.example.com"))
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("https://"))
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("https://mirror.example.com/?q=1"))
        assertEquals("", UpdateUrlResolver.normalizeMirrorPrefix("https://mirror.example.com/a b"))

        // 清单优先直连 GitHub 官方源，再回退镜像
        val manifestCandidates = UpdateUrlResolver.buildManifestCandidateUrls("https://gh.example.com")
        assertEquals(UpdateUrlResolver.LATEST_MANIFEST_URL, manifestCandidates.first())
        assertEquals("https://gh.example.com/${UpdateUrlResolver.LATEST_MANIFEST_URL}", manifestCandidates.last())

        // 拒绝非官方域名的 apkUrl
        val forgedManifest = """
            {
              "versionCode": 99,
              "versionName": "9.9.9",
              "apkUrl": "https://evil.example.com/malware.apk",
              "sha256": "${"a".repeat(64)}",
              "mandatory": true
            }
        """.trimIndent()
        assertNull(ReleaseManifestParser.parseLatestManifest(forgedManifest))

        // evaluateRelease 应在提示用户前校验 64 位 SHA-256
        val validUrl = "https://github.com/slizm2025/jizhang/releases/download/v2.0.0/jizhang-v2.0.0-b99.apk"
        val missingSha = AppReleaseInfo(versionCode = 99, versionName = "2.0.0", apkUrl = validUrl, sha256 = "abc123")
        assertTrue(AppUpdateManager.evaluateRelease(missingSha, 16, "1.6.2") is UpdateCheckResult.Error)

        val prefixedSha = AppReleaseInfo(versionCode = 99, versionName = "2.0.0", apkUrl = validUrl, sha256 = "SHA256:${"a".repeat(64)}")
        val okRes = AppUpdateManager.evaluateRelease(prefixedSha, 16, "1.6.2")
        assertTrue(okRes is UpdateCheckResult.UpdateAvailable)
        assertEquals("a".repeat(64), (okRes as UpdateCheckResult.UpdateAvailable).release.sha256)

        // 文件名清洗防御路径穿越
        assertEquals("jizhang-v2.0.0.apk", AppUpdateManager.sanitizeApkFileName("..", "2.0.0"))
        assertEquals("jizhang-v2.0.0.apk", AppUpdateManager.sanitizeApkFileName(".", "2.0.0"))
        assertEquals("evil.apk", AppUpdateManager.sanitizeApkFileName("../../evil.apk", "2.0.0"))
        assertEquals("app.apk", AppUpdateManager.sanitizeApkFileName("app", "2.0.0"))

        // 重定向目标强制 HTTPS
        assertTrue(runCatching { AppUpdateManager.validateHttpsUrl("http://github.com/a.apk") }.isFailure)
        assertTrue(runCatching { AppUpdateManager.validateHttpsUrl("file:///etc/passwd") }.isFailure)
        assertTrue(runCatching { AppUpdateManager.validateHttpsUrl(validUrl) }.isSuccess)
    }
}
