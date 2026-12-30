package com.hsr.railfocus.data.local

import android.content.Context
import com.hsr.railfocus.util.appJson
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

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
data class PendingFactsRebuild(
    val datasetId: String,
    val revision: Long,
    val items: Map<String, CloudFactRecord>,
)

@Serializable
data class CloudFactsOverlay(
    val revision: Long = 0L,
    val etag: String = "",
    val lastSyncAtMs: Long = 0L,
    val items: Map<String, CloudFactRecord> = emptyMap(),
    val datasetId: String = "",
    val hasMore: Boolean = false,
    val pendingRebuild: PendingFactsRebuild? = null,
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
        try {
            tmp.outputStream().use { output ->
                output.write(json.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            // 版本、条目和 ETag 必须一起替换。写入失败时保留上一次完整缓存。
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        Unit
    }

    companion object {
        const val FILE_NAME = "cloud_facts_overlay.json"

        fun readOverlaySync(context: Context): CloudFactsOverlay {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return CloudFactsOverlay()
            return try {
                appJson.decodeFromString<CloudFactsOverlay>(file.readText(Charsets.UTF_8))
            } catch (_: SerializationException) {
                // 缓存损坏，从零重建；真实的文件读写错误由调用方处理。
                CloudFactsOverlay()
            }
        }
    }
}
