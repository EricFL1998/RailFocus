package com.hsr.railfocus.data.local.dataaccess

import androidx.room.Dao
import androidx.room.Query
import com.hsr.railfocus.data.local.entity.EdgeGeometryEntity

@Dao
interface EdgeGeometryDataAccess {
    /**
     * 批量查询给定车站集合内部所有物理区间的真实铁路折线。
     * 主键 (from_id, to_id) 索引覆盖，单条路线按需查询耗时通常 < 1ms。
     */
    @Query("SELECT * FROM edge_geometries WHERE from_id IN (:stationIds) AND to_id IN (:stationIds)")
    suspend fun getGeometriesForStations(stationIds: List<String>): List<EdgeGeometryEntity>
}
