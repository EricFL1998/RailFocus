package com.hsr.railfocus.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 天气与归属地缓存（按地理网格存储）。
 *
 * 同一网格共用实况及来源。服务端回退的过期数据不参与 30 分钟新鲜缓存。
 */
@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    /** 网格键，格式 "34.7,113.6" */
    @PrimaryKey
    val gridKey: String,
    /** 服务端归属地 ID，查询失败时为空串 */
    val locationKey: String,
    /** 区/县名，如“中原” */
    val areaName: String,
    /** 地级市名，如“郑州” */
    val cityName: String,
    /** 省名，如“河南” */
    val provinceName: String,
    /** 中国气象局天气现象代码（0~58） */
    val weatherCode: Int,
    /** 当前气温（摄氏度） */
    val temperatureC: Double,
    /** 归属地反查成功时间（毫秒）；0 表示尚未成功反查 */
    @ColumnInfo(defaultValue = "0")
    val geoFetchedAt: Long,
    /** 天气获取成功时间（毫秒） */
    val weatherFetchedAt: Long,
    @ColumnInfo(defaultValue = "0")
    val observedAt: Long,
    @ColumnInfo(defaultValue = "1")
    val stale: Boolean,
    @ColumnInfo(defaultValue = "''")
    val source: String,
    @ColumnInfo(defaultValue = "'[]'")
    val attributionsJson: String,
)
