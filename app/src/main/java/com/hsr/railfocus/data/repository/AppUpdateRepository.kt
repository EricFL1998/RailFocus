package com.hsr.railfocus.data.repository

import com.hsr.railfocus.util.appJson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * 自动检查优先使用官方清单，主源不可用或比本机版本旧时回退 GitHub。
 * 手动检查跳过本地缓存并对照两个来源，避免清单同步延迟导致漏报。
 */
@Singleton
class AppUpdateRepository internal constructor(
    private val nanoTime: () -> Long = System::nanoTime,
    private val httpGet: (url: String, accept: String, timeoutMs: Int) -> HttpGetResult,
) {

    @Inject
    constructor() : this(httpGet = ::defaultHttpGet)

    private data class CachedCheck(val version: String, val result: UpdateCheckResult, val checkedAt: Long)

    private val checkMutex = Mutex()
    private var cached: CachedCheck? = null

    suspend fun checkForUpdate(currentVersion: String, manual: Boolean = false): UpdateCheckResult =
        checkMutex.withLock {
            // 首页和设置页可能同时发起自动检查。失败不缓存，以便网络恢复后立即重试。
            cached?.let {
                if (!manual && it.version == currentVersion && nanoTime() - it.checkedAt < CACHE_NANOS) {
                    return@withLock it.result
                }
            }
            val result = withContext(Dispatchers.IO) {
                val official = checkOfficialManifest(currentVersion)
                when {
                    official == null -> checkGitHubRelease(currentVersion)
                    !manual -> official
                    else -> preferNewer(official, checkGitHubRelease(currentVersion, OFFICIAL_TIMEOUT_MS))
                }
            }
            cached = if (result is UpdateCheckResult.Failure) null else CachedCheck(currentVersion, result, nanoTime())
            result
        }

    private fun preferNewer(official: UpdateCheckResult, github: UpdateCheckResult): UpdateCheckResult {
        if (github !is UpdateCheckResult.UpdateAvailable) return official
        if (official !is UpdateCheckResult.UpdateAvailable) return github
        return if (isNewerVersion(github.info.version, official.info.version)) github else official
    }

    /**
     * 查询官方 `latest.json` 清单。
     * 仅在响应合法且通过结构校验时返回权威结果；任何不可用/异常/非法内容均返回 null 以触发回退。
     */
    private fun checkOfficialManifest(currentVersion: String): UpdateCheckResult? {
        val manifest = try {
            val response = httpGet(OFFICIAL_MANIFEST_URL, "application/json", OFFICIAL_TIMEOUT_MS)
            if (response.statusCode != HttpURLConnection.HTTP_OK) return null
            appJson.decodeFromString<OfficialManifestDto>(response.body)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }

        val remoteVersion = manifest.version
        if (remoteVersion.length > 64 || !OFFICIAL_VERSION.matches(remoteVersion) ||
            parseVersion(remoteVersion) == null || isNewerVersion(currentVersion, remoteVersion)
        ) return null

        val downloadUrl = trustedUrl(manifest.downloadUrl, "dl.railfocus.cn", apk = true) ?: return null
        val releaseUrl = trustedUrl(manifest.releaseUrl, "railfocus.cn") ?: OFFICIAL_HOMEPAGE_URL

        return if (!isNewerVersion(remoteVersion, currentVersion)) {
            UpdateCheckResult.UpToDate
        } else {
            UpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    version = remoteVersion,
                    releaseNotes = manifest.releaseNotes.trim(),
                    releaseUrl = releaseUrl,
                    downloadUrl = downloadUrl,
                    versionCode = manifest.versionCode?.takeIf { it > 0 },
                    fileSize = manifest.fileSize?.takeIf { it > 0 },
                    sha256 = manifest.sha256?.takeIf(SHA256::matches)?.lowercase(),
                    forceUpdate = manifest.forceUpdate,
                ),
            )
        }
    }

    private fun checkGitHubRelease(currentVersion: String, timeoutMs: Int = GITHUB_TIMEOUT_MS): UpdateCheckResult {
        return try {
            val response = httpGet(GITHUB_LATEST_RELEASE_URL, "application/vnd.github+json", timeoutMs)
            if (response.statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                return UpdateCheckResult.NoRelease
            }
            if (response.statusCode != HttpURLConnection.HTTP_OK) {
                return UpdateCheckResult.Failure("HTTP ${response.statusCode}")
            }

            val release = appJson.decodeFromString<GitHubReleaseDto>(response.body)
            val remoteVersion = cleanVersion(release.tag_name)
            if (parseVersion(remoteVersion) == null) return UpdateCheckResult.Failure("Invalid release tag")
            if (!isNewerVersion(remoteVersion, currentVersion)) {
                UpdateCheckResult.UpToDate
            } else {
                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        version = remoteVersion,
                        releaseNotes = release.body.trim(),
                        releaseUrl = trustedUrl(release.html_url, "github.com")
                            ?.takeIf { it.startsWith("$GITHUB_RELEASES/tag/") } ?: "$GITHUB_RELEASES/latest",
                        downloadUrl = release.assets
                            .filter { it.name.endsWith(".apk", ignoreCase = true) }
                            .firstNotNullOfOrNull { asset ->
                                trustedUrl(asset.browser_download_url, "github.com", apk = true)
                                    ?.takeIf { it.startsWith("$GITHUB_RELEASES/download/${release.tag_name}/") }
                            },
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateCheckResult.Failure(e.message)
        }
    }

    /**
     * 远程版本是否比当前版本新。按数字段逐段比较（如 1.10 > 1.9）。
     * 任一方无法解析时保守返回 false（不提示更新）。
     */
    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = parseVersion(remote) ?: return false
        val currentParts = parseVersion(current) ?: return false
        val size = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until size) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun cleanVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    private fun trustedUrl(raw: String, host: String, apk: Boolean = false): String? {
        val url = raw.trim()
        val uri = try {
            URI(url)
        } catch (_: java.net.URISyntaxException) {
            return null
        }
        // 校验完整 authority，拒绝伪装子域名、用户信息、非标准端口及缺失主机的地址。
        if (uri.scheme != "https" || !uri.host.equals(host, ignoreCase = true) ||
            !(uri.rawAuthority.equals(host, true) || uri.rawAuthority.equals("$host:443", true)) ||
            uri.fragment != null || uri.normalize() != uri
        ) return null
        if (apk && !uri.rawPath.endsWith(".apk", ignoreCase = true)) return null
        return url
    }

    /**
     * 把 "1.2.3" / "v1.2" / "1.0-beta" 之类的版本号解析为数字段列表。
     * 遇到第一个非数字段（如 -beta）即截断；完全无法解析返回 null。
     */
    private fun parseVersion(version: String): List<Int>? {
        val cleaned = cleanVersion(version)
        if (cleaned.isEmpty()) return null
        val numbers = mutableListOf<Int>()
        for (part in cleaned.split('.', '-', '_')) {
            if (part.isEmpty()) continue
            val digits = part.takeWhile { it.isDigit() }
            if (digits.isEmpty()) break
            numbers.add(digits.toIntOrNull() ?: return null)
        }
        return numbers.ifEmpty { null }
    }

    @Serializable
    private data class OfficialManifestDto(
        val version: String = "",
        val releaseNotes: String = "",
        val downloadUrl: String = "",
        val releaseUrl: String = "",
        val versionCode: Int? = null,
        val fileSize: Long? = null,
        val sha256: String? = null,
        val forceUpdate: Boolean = false,
    )

    @Serializable
    private data class GitHubReleaseDto(
        val tag_name: String = "",
        val body: String = "",
        val html_url: String = "",
        val assets: List<Asset> = emptyList(),
    ) {
        @Serializable
        data class Asset(
            val name: String = "",
            val browser_download_url: String = "",
        )
    }

    internal data class HttpGetResult(
        val statusCode: Int,
        val body: String,
    )

    internal companion object {
        const val OFFICIAL_MANIFEST_URL = "https://dl.railfocus.cn/latest.json"
        const val OFFICIAL_HOMEPAGE_URL = "https://railfocus.cn"
        const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/EricFL1998/RailFocus/releases/latest"

        private const val GITHUB_RELEASES = "https://github.com/EricFL1998/RailFocus/releases"
        private val OFFICIAL_VERSION = Regex("""[0-9]+(?:\.[0-9]+)+""")
        private val SHA256 = Regex("[0-9a-fA-F]{64}")
        private const val CACHE_NANOS = 60_000_000_000L
        private const val OFFICIAL_TIMEOUT_MS = 1_500
        private const val GITHUB_TIMEOUT_MS = 10_000
        private const val MAX_RESPONSE_CHARS = 512 * 1024

        private fun defaultHttpGet(url: String, accept: String, timeoutMs: Int): HttpGetResult {
            val connection = URL(url).openConnection() as HttpURLConnection
            return try {
                connection.apply {
                    requestMethod = "GET"
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    instanceFollowRedirects = false
                    useCaches = false
                    setRequestProperty("Accept", accept)
                    setRequestProperty("User-Agent", "RailFocus-Android")
                }
                val code = connection.responseCode
                val body = if (code == HttpURLConnection.HTTP_OK) {
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val buffer = CharArray(8192)
                        buildString {
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                if (length + count > MAX_RESPONSE_CHARS) throw IOException("Response too large")
                                append(buffer, 0, count)
                            }
                        }
                    }
                } else {
                    ""
                }
                HttpGetResult(statusCode = code, body = body)
            } finally {
                connection.disconnect()
            }
        }
    }
}

/**
 * 最新版本信息。
 */
data class AppUpdateInfo(
    val version: String,
    val releaseNotes: String,
    val releaseUrl: String,
    /** 发布中第一个 APK 资产的直链；没有则为 null，回退到 release 页面。 */
    val downloadUrl: String?,
    // 仅预留安装包元数据，当前仍交由浏览器下载，不强制安装。
    val versionCode: Int? = null,
    val fileSize: Long? = null,
    val sha256: String? = null,
    val forceUpdate: Boolean = false,
)

/**
 * 更新检查结果。
 */
sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    object UpToDate : UpdateCheckResult
    object NoRelease : UpdateCheckResult
    data class Failure(val message: String?) : UpdateCheckResult
}
