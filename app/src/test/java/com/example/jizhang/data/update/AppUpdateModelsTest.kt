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
}
