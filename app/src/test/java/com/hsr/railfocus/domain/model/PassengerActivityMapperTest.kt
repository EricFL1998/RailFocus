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

    private fun match(name: String, icon: String = "Star", id: String = "custom") =
        PassengerActivityMapper.fromFocusType(FocusType(id, name, icon, 0, 0))

    @Test
    fun specificNamesWinOverInheritedIconsAndAmbiguousShortWords() {
        val examples = mapOf(
            "刷 · 题" to PassengerActivity.LEARN,
            "游戏开发" to PassengerActivity.CODE,
            "视频会议" to PassengerActivity.WORK,
            "写小说" to PassengerActivity.WRITE,
            "写作业" to PassengerActivity.LEARN,
            "读三体" to PassengerActivity.READ,
            "🎮画画" to PassengerActivity.DRAW,
            "读论文" to PassengerActivity.READ,
            "画漫画" to PassengerActivity.DRAW,
            "听小说" to PassengerActivity.MUSIC,
            "午间小憩" to PassengerActivity.NAP,
            "吃便当" to PassengerActivity.EAT,
            "☕️" to PassengerActivity.DRINK,
            "回消息" to PassengerActivity.PHONE,
            "ＤＲＡＷ" to PassengerActivity.DRAW,
            "ｂ站" to PassengerActivity.VIDEO,
            "打\u200B游戏" to PassengerActivity.GAME,
        )
        examples.forEach { (name, expected) ->
            assertEquals(name, expected, match(name, icon = "Computer", id = "code"))
        }
    }

    @Test
    fun weakMatchesDoNotOverrideUnrelatedScenes() {
        assertEquals(PassengerActivity.LEARN, match("STUD"))
        assertEquals(PassengerActivity.CODE, match("cdoe"))
        assertEquals(PassengerActivity.GAME, match("gmae"))
        assertEquals(PassengerActivity.MUSIC, match("muisc"))
        assertEquals(PassengerActivity.DRAW, match("sketck"))
        assertEquals(PassengerActivity.NAP, match("闭木养神"))
        listOf("device", "workout", "thread", "notebook", "warm", "core", "涂", "空白", "🚄").forEach {
            assertEquals(it, PassengerActivity.OTHER, match(it))
        }
        assertEquals(PassengerActivity.EAT, match("专属", "Pizza"))
        assertEquals(PassengerActivity.DRAW, match("专属", "Palette"))
        assertEquals(PassengerActivity.DRINK, match("专属", "Coffee"))
        assertEquals(PassengerActivity.PHONE, match("专属", "Chat"))
        assertEquals(PassengerActivity.NAP, match("专属", "Yoga"))
        assertEquals(PassengerActivity.READ, match("专属", id = "read"))
    }

    @Test
    fun allMotionCodesRoundTripAndStayOnTheWhitelist() {
        for (activity in PassengerActivity.entries) {
            assertEquals(activity, PassengerActivity.fromCode(activity.code.uppercase()))
        }
        assertEquals(PassengerActivity.OTHER, PassengerActivity.fromCode("吃便当"))
    }
}
