package com.hsr.railfocus.ui.annual

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AnnualSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

internal enum class AnnualExport { ShareImage, SaveImage, ShareText }

// 分享只使用海报上的汇总数字，车站、座位、专注类型和手账留在应用内。
internal fun annualShareText(summary: AnnualSummary, appName: String): String = with(summary) {
    buildString {
        appendLine("$appName · $year 年度总结")
        if (!hasJourneys) {
            append("今年的第一趟专注列车，等我出发。")
            return@buildString
        }
        appendLine("这一年，我完成了 $totalJourneys 趟旅程，专注了 ${annualDuration(totalDurationMin)}。")
        append("列车驶过 ${annualDistance(totalDistanceKm)}")
        if (visitedCitiesCount > 0) append("，途经 $visitedCitiesCount 座城市")
        append("。")
        if (activeDaysCount > 1) {
            append("\n有 $activeDaysCount 天，我坐上了专注列车")
            if (longestStreakDays > 1) append("，最长连续 $longestStreakDays 天")
            append("。")
        }
    }
}

internal suspend fun exportAnnual(
    context: Context,
    action: AnnualExport,
    summary: AnnualSummary,
    capture: suspend () -> ImageBitmap,
): Boolean = try {
    withContext(Dispatchers.Main.immediate) {
        val appName = context.getString(R.string.app_name)
        val title = "${summary.year} $appName 年度总结"
        when (action) {
            AnnualExport.ShareText -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, annualShareText(summary, appName))
                }
                context.startActivity(Intent.createChooser(intent, "分享年度总结"))
            }
            AnnualExport.ShareImage -> {
                val bitmap = capture().asAndroidBitmap()
                val uri = withContext(Dispatchers.IO) { context.cachePoster(bitmap, summary.year) }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_TITLE, title)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(title, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "分享年度海报"))
            }
            AnnualExport.SaveImage -> {
                val bitmap = capture().asAndroidBitmap()
                withContext(Dispatchers.IO) { context.savePoster(bitmap, summary.year) }
            }
        }
        true
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    currentCoroutineContext().ensureActive()
    false
}

private fun Bitmap.writePng(output: OutputStream) {
    check(compress(Bitmap.CompressFormat.PNG, 100, output))
}

private suspend fun Context.cachePoster(bitmap: Bitmap, year: Int): Uri {
    // 接收方可能延后读取图片，连续分享时不能覆盖上一次的文件。
    val dir = File(cacheDir, "shares/annual").apply { mkdirs() }
    val expiresBefore = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    dir.listFiles()?.forEach { file ->
        if (file.lastModified() < expiresBefore) file.delete()
    }
    val file = File.createTempFile("RailFocus_${year}_", ".png", dir)
    try {
        file.outputStream().use { bitmap.writePng(it) }
        currentCoroutineContext().ensureActive()
        return FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}

private suspend fun Context.savePoster(bitmap: Bitmap, year: Int) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "RailFocus_${year}_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RailFocus")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = contentResolver
    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    var published = false
    try {
        checkNotNull(resolver.openOutputStream(uri)).use { bitmap.writePng(it) }
        currentCoroutineContext().ensureActive()
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1)
        published = true
    } finally {
        if (!published) runCatching { resolver.delete(uri, null, null) }
    }
}
