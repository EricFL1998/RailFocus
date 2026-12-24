package com.hsr.railfocus.data.local

import android.content.Context
import com.hsr.railfocus.util.appJson
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class CloudFactRecord(
    val factKey: String = "",
    val city: String = "",
    val category: String = "",
    val title: String = "",
    val content: String = "",
    val replacesBundled: Boolean = false,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class CloudFactsOverlay(
    val revision: Long = 0L,
    val etag: String = "",
    val lastSyncAtMs: Long = 0L,
    val items: Map<String, CloudFactRecord> = emptyMap(),
)

interface CloudFactsStore {
    suspend fun loadOverlay(): CloudFactsOverlay
    suspend fun saveOverlay(overlay: CloudFactsOverlay)
}

@Singleton
class FileCloudFactsStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CloudFactsStore {

    override suspend fun loadOverlay(): CloudFactsOverlay = withContext(Dispatchers.IO) {
        readOverlaySync(context)
    }

    override suspend fun saveOverlay(overlay: CloudFactsOverlay) = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, FILE_NAME)
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")
        val json = appJson.encodeToString(CloudFactsOverlay.serializer(), overlay)
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        const val FILE_NAME = "cloud_facts_overlay.json"

        fun readOverlaySync(context: Context): CloudFactsOverlay {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return CloudFactsOverlay()
            return runCatching {
                appJson.decodeFromString<CloudFactsOverlay>(file.readText(Charsets.UTF_8))
            }.getOrDefault(CloudFactsOverlay())
        }
    }
}
