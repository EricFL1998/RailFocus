package com.hsr.railfocus.data.repository

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateRepositoryTest {

    private val repository = AppUpdateRepository()

    @Test
    fun remoteNewerPatchVersion_isNewer() {
        assertTrue(repository.isNewerVersion("1.1", "1.0"))
    }

    @Test
    fun remoteNewerMultiSegment_isNewer() {
        assertTrue(repository.isNewerVersion("1.0.1", "1.0"))
        assertTrue(repository.isNewerVersion("2.0", "1.9"))
        assertTrue(repository.isNewerVersion("1.10", "1.9"))
    }

    @Test
    fun leadingVPrefix_isIgnored() {
        assertTrue(repository.isNewerVersion("v1.1", "1.0"))
        assertTrue(repository.isNewerVersion("1.1", "v1.0"))
    }

    @Test
    fun sameVersion_isNotNewer() {
        assertFalse(repository.isNewerVersion("1.0", "1.0"))
        assertFalse(repository.isNewerVersion("1.0", "1.0.0"))
        assertFalse(repository.isNewerVersion("v1.0", "1.0"))
    }

    @Test
    fun remoteOlderVersion_isNotNewer() {
        assertFalse(repository.isNewerVersion("0.9", "1.0"))
        assertFalse(repository.isNewerVersion("1.0", "1.0.1"))
    }

    @Test
    fun unparseableVersion_isNotNewer() {
        assertFalse(repository.isNewerVersion("", "1.0"))
        assertFalse(repository.isNewerVersion("abc", "1.0"))
        assertFalse(repository.isNewerVersion("1.1", ""))
        assertFalse(repository.isNewerVersion("1.1", "abc"))
    }

    @Test
    fun prereleaseSuffix_isParsedAsBaseVersion() {
        // "1.1-beta" 解析为 1.1，仍应比 1.0 新；"1.0-beta" 不比 1.0 新
        assertTrue(repository.isNewerVersion("1.1-beta", "1.0"))
        assertFalse(repository.isNewerVersion("1.0-beta", "1.0"))
    }

    @Test
    fun officialManifestNewer_returnsOfficialWithoutCallingGitHub() = runTest {
        val calledUrls = mutableListOf<String>()
        val repo = AppUpdateRepository { url, _, _ ->
            calledUrls += url
            AppUpdateRepository.HttpGetResult(
                statusCode = 200,
                body = """
                    {
                      "version": "3.2",
                      "releaseNotes": "新增同车旅客与知识热更新",
                      "downloadUrl": "https://dl.railfocus.cn/RailFocus-3.2.apk"
                    }
                """.trimIndent(),
            )
        }

        val result = repo.checkForUpdate("3.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("3.2", info.version)
        assertEquals("https://dl.railfocus.cn/RailFocus-3.2.apk", info.downloadUrl)
        assertEquals(AppUpdateRepository.OFFICIAL_HOMEPAGE_URL, info.releaseUrl)
        assertEquals(listOf(AppUpdateRepository.OFFICIAL_MANIFEST_URL), calledUrls)
    }

    @Test
    fun officialManifestUpToDate_returnsUpToDateWithoutCallingGitHub() = runTest {
        val calledUrls = mutableListOf<String>()
        val repo = AppUpdateRepository { url, _, _ ->
            calledUrls += url
            AppUpdateRepository.HttpGetResult(
                statusCode = 200,
                body = """{"version":"3.0","downloadUrl":"https://dl.railfocus.cn/RailFocus-3.0.apk"}""",
            )
        }

        val result = repo.checkForUpdate("3.0")
        assertEquals(UpdateCheckResult.UpToDate, result)
        assertEquals(listOf(AppUpdateRepository.OFFICIAL_MANIFEST_URL), calledUrls)
    }

    @Test
    fun officialManifest404_fallsBackToGitHub() = runTest {
        val calledUrls = mutableListOf<String>()
        val repo = AppUpdateRepository { url, _, _ ->
            calledUrls += url
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) {
                AppUpdateRepository.HttpGetResult(statusCode = 404, body = "")
            } else {
                AppUpdateRepository.HttpGetResult(
                    statusCode = 200,
                    body = """
                        {
                          "tag_name": "3.1",
                          "body": "GitHub 发布说明",
                          "html_url": "https://github.com/EricFL1998/RailFocus/releases/tag/3.1",
                          "assets": [{"name": "RailFocus-3.1.apk", "browser_download_url": "$releases/download/3.1/RailFocus-3.1.apk"}]
                        }
                    """.trimIndent(),
                )
            }
        }

        val result = repo.checkForUpdate("3.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("3.1", info.version)
        assertEquals("$releases/download/3.1/RailFocus-3.1.apk", info.downloadUrl)
        assertEquals(
            listOf(
                AppUpdateRepository.OFFICIAL_MANIFEST_URL,
                AppUpdateRepository.GITHUB_LATEST_RELEASE_URL,
            ),
            calledUrls,
        )
    }

    @Test
    fun officialManifestHtmlBlockPage_fallsBackToGitHub() = runTest {
        val repo = AppUpdateRepository { url, _, _ ->
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) {
                // 模拟域名未备案或公共 Wi-Fi 登录页返回 200 HTML
                AppUpdateRepository.HttpGetResult(
                    statusCode = 200,
                    body = "<html><body>网站未备案阻断提示</body></html>",
                )
            } else {
                AppUpdateRepository.HttpGetResult(
                    statusCode = 200,
                    body = """{"tag_name":"3.0","body":"","html_url":"https://github.com/r"}""",
                )
            }
        }

        assertEquals(UpdateCheckResult.UpToDate, repo.checkForUpdate("3.0"))
    }

    @Test
    fun officialManifestNonHttpsDownloadUrl_rejectedAndFallsBackToGitHub() = runTest {
        val repo = AppUpdateRepository { url, _, _ ->
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) {
                AppUpdateRepository.HttpGetResult(
                    statusCode = 200,
                    body = """{"version":"9.9","downloadUrl":"http://dl.railfocus.cn/RailFocus-9.9.apk"}""",
                )
            } else {
                AppUpdateRepository.HttpGetResult(statusCode = 404, body = "")
            }
        }

        assertEquals(UpdateCheckResult.NoRelease, repo.checkForUpdate("3.0"))
    }

    @Test
    fun officialManifestNetworkError_fallsBackToGitHub() = runTest {
        val repo = AppUpdateRepository { url, _, _ ->
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) {
                throw IOException("UnknownHostException: dl.railfocus.cn")
            } else {
                AppUpdateRepository.HttpGetResult(
                    statusCode = 200,
                    body = """{"tag_name":"3.1","body":"ok","html_url":"https://github.com/r"}""",
                )
            }
        }

        val result = repo.checkForUpdate("3.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        assertEquals("3.1", (result as UpdateCheckResult.UpdateAvailable).info.version)
    }

    private val releases = "https://github.com/EricFL1998/RailFocus/releases"

    private fun manifest(version: String, url: String = "https://dl.railfocus.cn/RailFocus-$version.apk") =
        AppUpdateRepository.HttpGetResult(200, """{"version":"$version","downloadUrl":"$url"}""")

    private fun github(version: String) =
        AppUpdateRepository.HttpGetResult(200, """{"tag_name":"$version","html_url":"$releases/tag/$version"}""")

    private fun sources(official: AppUpdateRepository.HttpGetResult, github: AppUpdateRepository.HttpGetResult) =
        AppUpdateRepository { url, _, _ ->
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) official else github
        }

    @Test
    fun malformedOfficialVersionsCannotOverrideGitHub() = runTest {
        for (version in listOf("3..3", ".3.3", "3.", "v3.3", "3.3-beta", "3.3x", "3.99999999999")) {
            val repo = sources(manifest(version), github("v3.2"))
            assertEquals(version, UpdateCheckResult.UpToDate, repo.checkForUpdate("3.2"))
        }
    }

    @Test
    fun invalidDownloadUrlsFallBackToGitHub() = runTest {
        for (url in listOf(
            "https:///missing.apk", "https://dl.railfocus.cn@other.org/a.apk",
            "https://user@dl.railfocus.cn/a.apk", "https://dl.railfocus.cn.other.org/a.apk",
            "https://dl.railfocus.cn:8080/a.apk", "https://dl.railfocus.cn/bad url.apk",
            "https://dl.railfocus.cn/", "https://dl.railfocus.cn/a.html#fake.apk",
            "https://github.com/another/repo/releases/download/3.3/a.apk",
        )) {
            val repo = sources(manifest("3.3", url), github("3.2"))
            assertEquals(url, UpdateCheckResult.UpToDate, repo.checkForUpdate("3.2"))
        }
    }

    @Test
    fun optionalMetadataIsPreservedAndUntrustedPageIsReplaced() = runTest {
        val url = "https://dl.railfocus.cn:443/RailFocus-3.3.apk?token=abc"
        val digest = "AB".repeat(32)
        val response = AppUpdateRepository.HttpGetResult(200, """
            {"version":"3.3","downloadUrl":"$url","releaseUrl":"https://railfocus.cn.example.org",
             "versionCode":18,"fileSize":72000000,"sha256":"$digest","forceUpdate":true,"future":123}
        """.trimIndent())
        val result = sources(response, github("3.2")).checkForUpdate("3.2") as UpdateCheckResult.UpdateAvailable
        assertEquals(url, result.info.downloadUrl)
        assertEquals(AppUpdateRepository.OFFICIAL_HOMEPAGE_URL, result.info.releaseUrl)
        assertEquals(18, result.info.versionCode)
        assertEquals(72_000_000L, result.info.fileSize)
        assertEquals(digest.lowercase(), result.info.sha256)
        assertTrue(result.info.forceUpdate)
    }

    @Test
    fun githubLinksAreRestrictedToThisRelease() = runTest {
        val safe = "$releases/download/3.3/RailFocus-3.3.apk"
        val response = AppUpdateRepository.HttpGetResult(200, """
            {"tag_name":"3.3","html_url":"https://other.org","assets":[
              {"name":"a.apk","browser_download_url":"https://other.org/a.apk"},
              {"name":"b.apk","browser_download_url":"$releases/download/3.1/b.apk"},
              {"name":"RailFocus-3.3.apk","browser_download_url":"$safe"}]}
        """.trimIndent())
        val result = sources(manifest("3.1"), response).checkForUpdate("3.2") as UpdateCheckResult.UpdateAvailable
        assertEquals("$releases/latest", result.info.releaseUrl)
        assertEquals(safe, result.info.downloadUrl)
    }

    @Test
    fun manualCheckBypassesAutomaticCacheAndFindsNewerGitHubRelease() = runTest {
        val repo = sources(manifest("3.2"), github("3.3"))
        assertEquals(UpdateCheckResult.UpToDate, repo.checkForUpdate("3.2"))
        val result = repo.checkForUpdate("3.2", manual = true) as UpdateCheckResult.UpdateAvailable
        assertEquals("3.3", result.info.version)
        assertEquals(result, repo.checkForUpdate("3.2"))
    }

    @Test
    fun manualCheckKeepsOfficialApkOnTieOrGitHubFailure() = runTest {
        for (response in listOf(github("3.3"), github("3.1"), AppUpdateRepository.HttpGetResult(503, ""))) {
            val result = sources(manifest("3.3"), response).checkForUpdate("3.2", manual = true)
            val info = (result as UpdateCheckResult.UpdateAvailable).info
            assertEquals("https://dl.railfocus.cn/RailFocus-3.3.apk", info.downloadUrl)
        }
    }

    @Test
    fun concurrentAutomaticChecksShareShortCachePerInstalledVersion() = runTest {
        var now = 0L
        val timeouts = mutableListOf<Int>()
        val repo = AppUpdateRepository(nanoTime = { now }) { url, _, timeout ->
            timeouts += timeout
            if (url == AppUpdateRepository.OFFICIAL_MANIFEST_URL) throw IOException()
            github("3.3")
        }
        val checks = List(4) { async { repo.checkForUpdate("3.2") } }.awaitAll()
        assertTrue(checks.all { it is UpdateCheckResult.UpdateAvailable })
        assertEquals(listOf(1500, 10000), timeouts)
        now += 60_000_000_000L
        repo.checkForUpdate("3.2")
        assertEquals(4, timeouts.size)
        assertEquals(UpdateCheckResult.UpToDate, repo.checkForUpdate("3.3"))
        assertEquals(6, timeouts.size)
    }

    @Test
    fun failedChecksDoNotBlockImmediateRetry() = runTest {
        var online = false
        val repo = AppUpdateRepository { _, _, _ ->
            if (!online) throw IOException()
            manifest("3.3")
        }
        assertTrue(repo.checkForUpdate("3.2") is UpdateCheckResult.Failure)
        online = true
        assertTrue(repo.checkForUpdate("3.2") is UpdateCheckResult.UpdateAvailable)
    }
}
