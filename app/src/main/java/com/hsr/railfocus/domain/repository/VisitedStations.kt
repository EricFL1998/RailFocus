package com.hsr.railfocus.domain.repository

/** 选路只读取去重后的车站 ID，不暴露打卡记录的存储结构或写入操作。 */
fun interface VisitedStations {
    suspend fun getAllVisitedStationIds(): List<String>
}
