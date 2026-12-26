package com.hsr.railfocus.data.local.dataaccess

import androidx.room.Dao
import androidx.room.Query
import com.hsr.railfocus.data.local.entity.StationEntity

/** 已合并的同站重复主键。只供读取存量数据使用，不参与站名搜索。 */
internal fun currentStationId(id: String): String = when (id) {
    "松江南" -> "上海松江"
    "泰康" -> "杜尔伯特"
    "松山湖北" -> "松山湖"
    "西九龙" -> "香港西九龙"
    "珠三角枢纽机场" -> "佛肇"
    else -> id
}

@Dao
interface StationDataAccess {
    @Query("SELECT * FROM stations ORDER BY tier ASC, name ASC")
    suspend fun getAll(): List<StationEntity>

    @Query(
        """
        SELECT * FROM stations
        WHERE id IN (SELECT from_id FROM edges UNION SELECT to_id FROM edges)
        ORDER BY tier ASC, name ASC
        """
    )
    suspend fun getDepartures(): List<StationEntity>

    @Query("SELECT * FROM stations WHERE id = :id")
    suspend fun getById(id: String): StationEntity?

    @Query("SELECT * FROM stations WHERE name LIKE '%' || :query || '%' OR display_name LIKE '%' || :query || '%'")
    suspend fun search(query: String): List<StationEntity>

    @Query("SELECT * FROM stations WHERE id IN (:ids)")
    suspend fun getStationsByIds(ids: List<String>): List<StationEntity>
}
