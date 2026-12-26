package com.hsr.railfocus.data.remote.facts

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.util.appJson
import java.net.HttpURLConnection
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

@Serializable
data class RemoteFactItemDto(
    val factKey: String = "",
    val city: String = "",
    val category: String = "",
    val title: String = "",
    val content: String = "",
    val status: String = "active",
    val replacesBundled: Boolean = false,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class RemoteFactsChangesDto(
    val latestRevision: Long,
    val nextSince: Long,
    val hasMore: Boolean,
    val items: List<RemoteFactItemDto>,
    val datasetId: String = "",
)

sealed interface FactsChangesFetchResult {
    data object NotModified : FactsChangesFetchResult
    data class Updated(
        val response: RemoteFactsChangesDto,
        val etag: String?,
    ) : FactsChangesFetchResult

    data class Failure(val reason: String?) : FactsChangesFetchResult
}

interface FactsSyncApi {
    suspend fun fetchChanges(
        since: Long,
        limit: Int = 500,
        ifNoneMatch: String? = null,
    ): FactsChangesFetchResult
}

@Singleton
class HttpFactsSyncApi @Inject constructor(
    private val http: BackendHttpClient,
) : FactsSyncApi {

    override suspend fun fetchChanges(
        since: Long,
        limit: Int,
        ifNoneMatch: String?,
    ): FactsChangesFetchResult {
        return try {
            val response = http.request(
                method = "GET",
                path = "/v1/facts/changes?since=$since&limit=$limit",
                ifNoneMatch = ifNoneMatch?.takeIf { it.isNotBlank() },
                timeoutMs = TIMEOUT_MS,
            )
            when (response.statusCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> FactsChangesFetchResult.NotModified
                HttpURLConnection.HTTP_OK -> {
                    val dto = appJson.decodeFromString<RemoteFactsChangesDto>(response.body)
                    FactsChangesFetchResult.Updated(dto, response.etag)
                }
                else -> FactsChangesFetchResult.Failure("HTTP ${response.statusCode}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FactsChangesFetchResult.Failure(e.message)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8_000
    }
}
