package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.data.repository.RouteSceneryRepository
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.PolylineCodec
import javax.inject.Inject
import kotlin.math.roundToInt

class GetWindowSceneryUseCase @Inject constructor(
    private val repository: RouteSceneryRepository,
) {
    suspend operator fun invoke(from: Station, to: Station?): List<WindowLandscape> {
        if (to != null) {
            val samples = repository.leg(from.id, to.id)
            if (samples.isNotEmpty()) return samples
        }
        // 旧版跨站路径或尚未生成下一站的漫游，不虚构隧道。
        val fallback = when {
            from.isMajor && (to == null || from.city.isNotBlank() && from.city == to.city) -> WindowLandscape.CITY
            from.lng in 73.0..103.0 && from.lat >= 36 -> WindowLandscape.DESERT
            from.lat in 28.0..33.0 && from.lng in 116.0..122.5 -> WindowLandscape.WATERSIDE
            from.lat >= 34 && from.lng >= 114 -> WindowLandscape.FIELDS
            else -> WindowLandscape.MOUNTAINS
        }
        if (to == null) return listOf(fallback)
        // 无折线时按两站直线距离估算采样数，避免长区间全程只滚动 250 米。
        val km = PolylineCodec.haversineKm(GeoPoint(from.lat, from.lng), GeoPoint(to.lat, to.lng))
        val count = if (km.isFinite()) (km * 4).roundToInt().coerceIn(1, 10_000) else 1
        return List(count) { fallback }
    }
}
