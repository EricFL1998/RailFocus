package com.hsr.railfocus.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object JournalImageManager {

    suspend fun saveImageFromUri(context: Context, journeyId: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "journals/$journeyId").apply { mkdirs() }

            // 若传入的是已落盘在本旅程目录中的文件（二次编辑手账），直接复用原路径，避免反复重压缩与孤儿文件堆积
            if (uri.scheme == "file") {
                val existingPath = uri.path
                if (existingPath != null) {
                    val existingFile = File(existingPath)
                    if (existingFile.exists() && existingFile.canonicalPath.startsWith(dir.canonicalPath)) {
                        return@withContext existingFile.absolutePath
                    }
                }
            }

            val fileName = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
            val targetFile = File(dir, fileName)

            val boundsOnly = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val openedBounds = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOnly)
                true
            } ?: return@withContext null
            if (!openedBounds) return@withContext null

            val maxDim = 1600
            var inSampleSize = 1
            val w = boundsOnly.outWidth
            val h = boundsOnly.outHeight
            if (w > maxDim || h > maxDim) {
                val halfW = w / 2
                val halfH = h / 2
                // 使用 || 确保宽图/长图的最长边都能被正确降采样，避免 4000x1500 原图直接解码进内存
                while ((halfW / inSampleSize) >= maxDim || (halfH / inSampleSize) >= maxDim) {
                    inSampleSize *= 2
                }
            }

            val rotationDegrees = readExifRotationDegrees(context, uri)

            val savedPath = context.contentResolver.openInputStream(uri)?.use { stream2 ->
                val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                val decoded = BitmapFactory.decodeStream(stream2, null, decodeOptions) ?: return@use null
                val finalBitmap = if (rotationDegrees != 0f) {
                    val matrix = Matrix().apply { postRotate(rotationDegrees) }
                    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    if (rotated !== decoded) decoded.recycle()
                    rotated
                } else {
                    decoded
                }
                try {
                    FileOutputStream(targetFile).use { out ->
                        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    targetFile.absolutePath
                } finally {
                    finalBitmap.recycle()
                }
            }
            savedPath
        } catch (_: Exception) {
            null
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    fun deleteJournalImages(context: Context, journeyId: String) {
        try {
            val dir = File(context.filesDir, "journals/$journeyId")
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        } catch (_: Exception) {}
    }
}
