package com.hsr.railfocus.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PassengerActivityMapperTest {

    @Test
    fun `default focus types map to exact whitelisted activity codes`() {
        val expected = mapOf(
            "code" to PassengerActivity.CODE,
            "learn" to PassengerActivity.LEARN,
            "work" to PassengerActivity.WORK,
            "read" to PassengerActivity.READ,
            "research" to PassengerActivity.RESEARCH,
            "other" to PassengerActivity.OTHER,
        )
        for ((id, activity) in expected) {
            val type = FocusType.DEFAULT_LIST.first { it.id == id }
            assertEquals(activity, PassengerActivityMapper.fromFocusType(type))
        }
    }

    @Test
    fun `custom focus types map safely by icon or keywords without leaking raw text`() {
        val videoByIcon = FocusType("custom_1", "我的自定义名字", "Movie", 0, 0)
        assertEquals(PassengerActivity.VIDEO, PassengerActivityMapper.fromFocusType(videoByIcon))

        val gameByName = FocusType("custom_2", "放松打游戏", "Star", 0, 0)
        assertEquals(PassengerActivity.GAME, PassengerActivityMapper.fromFocusType(gameByName))

        val writeByName = FocusType("custom_3", "写手账日记", "Star", 0, 0)
        assertEquals(PassengerActivity.WRITE, PassengerActivityMapper.fromFocusType(writeByName))

        val privateCustom = FocusType("custom_4", "给老板准备秘密年终报告XYZ", "Star", 0, 0)
        assertEquals(PassengerActivity.OTHER, PassengerActivityMapper.fromFocusType(privateCustom))
    }

    @Test
    fun `null focus type maps to other`() {
        assertEquals(PassengerActivity.OTHER, PassengerActivityMapper.fromFocusType(null))
    }
}
