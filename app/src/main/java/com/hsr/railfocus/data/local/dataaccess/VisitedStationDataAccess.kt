package com.hsr.railfocus.data.local.dataaccess

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.hsr.railfocus.data.local.entity.VisitedStationRecordEntity
import com.hsr.railfocus.domain.repository.VisitedStations

@Dao
interface VisitedStationDataAccess : VisitedStations {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: VisitedStationRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<VisitedStationRecordEntity>)

    @Query("SELECT DISTINCT stationId FROM visited_station_records")
    override suspend fun getAllVisitedStationIds(): List<String>

    @Query("SELECT * FROM visited_station_records ORDER BY visitedAt ASC, id ASC")
    suspend fun getAllRecords(): List<VisitedStationRecordEntity>

    @Query("DELETE FROM visited_station_records")
    suspend fun deleteAll()
}
