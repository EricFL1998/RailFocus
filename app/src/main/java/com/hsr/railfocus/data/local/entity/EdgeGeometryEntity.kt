package com.hsr.railfocus.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * 铁路区间真实物理折线实体 - 对应预置数据库中的 edge_geometries 表。
 *
 * 与邻接边表 edges 分离存放：冷启动建图只读轻量级的 edges，
 * 仅在路线预览、专注运行和总旅程展示时按需批量读取 Google Encoded Polyline。
 */
@Entity(
    tableName = "edge_geometries",
    primaryKeys = ["from_id", "to_id"],
)
data class EdgeGeometryEntity(
    @ColumnInfo(name = "from_id")
    val fromStationId: String,

    @ColumnInfo(name = "to_id")
    val toStationId: String,

    @ColumnInfo(name = "polyline")
    val polyline: String,
)
