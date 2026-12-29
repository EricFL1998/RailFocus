package com.hsr.railfocus.data.remote

import com.hsr.railfocus.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import com.hsr.railfocus.util.appJson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rail Focus 自有云端服务（账号、天气、趣味知识增量、同车同步）统一 HTTP 客户端。
 * 复用原生 HttpURLConnection + kotlinx.serialization，零额外重型网络库体积开销。
 */
@Singleton
class BackendHttpClient @Inject constructor() {

    val baseUrl: String
        get() = BuildConfig.SYNC_BASE_URL.trimEnd('/')

    data class HttpResponse(
        val statusCode: Int,
        val body: String,
        val etag: String? = null,
        val retryAfterSeconds: Long? = null,
    )

    @Serializable
    private data class ErrorEnvelope(val error: String = "")

    suspend fun request(
        method: String,
        path: String,
        jsonBody: String? = null,
        bearerToken: String? = null,
        ifNoneMatch: String? = null,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val fullUrl = if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            "$baseUrl$path"
        }
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection)
        try {
            conn.apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "RailFocus-Android/${BuildConfig.VERSION_NAME}")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
                if (!ifNoneMatch.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            if (jsonBody != null) {
                conn.outputStream.use { out ->
                    out.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
            }
            val status = conn.responseCode
            val etag = conn.getHeaderField("ETag")
            val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = if (status == HttpURLConnection.HTTP_NOT_MODIFIED || stream == null) {
                ""
            } else {
                stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            HttpResponse(statusCode = status, body = body, etag = etag, retryAfterSeconds = retryAfter)
        } finally {
            conn.disconnect()
        }
    }

    fun parseErrorCode(body: String, statusCode: Int): String {
        val parsed = runCatching {
            appJson.decodeFromString<ErrorEnvelope>(body).error.trim()
        }.getOrNull()
        if (!parsed.isNullOrEmpty()) return parsed
        return when (statusCode) {
            401 -> "unauthorized"
            429 -> "rate_limited"
            else -> "http_$statusCode"
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000
    }
}
