package com.hsr.railfocus.data.repository

import android.content.Context
import com.hsr.railfocus.domain.model.WindowLandscape
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RouteSceneryRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    // 车厢首次展开时才读取，保留压缩的区间表。双向线路共用一行。
    private val routes by lazy {
        try {
            context.assets.open("window_scenery.tsv").bufferedReader().useLines { lines ->
                buildMap {
                    for (line in lines) {
                        val columns = line.split('\t')
                        if (columns.size == 3) put(columns[0] to columns[1], columns[2])
                    }
                }
            }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    suspend fun leg(fromId: String, toId: String): List<WindowLandscape> = withContext(Dispatchers.IO) {
        routes[fromId to toId]?.let { decodeScenery(it) }
            ?: routes[toId to fromId]?.let { decodeScenery(it).asReversed() }
            ?: emptyList()
    }
}

// scripts/build_window_scenery.py 按折线弧长等分，C12F30 表示连续 12 份城市、30 份田野。
internal fun decodeScenery(encoded: String): List<WindowLandscape> = buildList {
    var i = 0
    while (i < encoded.length) {
        val landscape = when (encoded[i++]) {
            'C' -> WindowLandscape.CITY
            'F' -> WindowLandscape.FIELDS
            'W' -> WindowLandscape.WATERSIDE
            'M' -> WindowLandscape.MOUNTAINS
            'S' -> WindowLandscape.COAST
            'D' -> WindowLandscape.DESERT
            'T' -> WindowLandscape.TUNNEL
            else -> return emptyList()
        }
        val start = i
        while (i < encoded.length && encoded[i].isDigit()) i++
        val count = encoded.substring(start, i).toIntOrNull() ?: return emptyList()
        if (count <= 0 || count > 10_000 - size) return emptyList()
        repeat(count) { add(landscape) }
    }
}
