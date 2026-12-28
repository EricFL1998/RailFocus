package com.hsr.railfocus.domain.model

import java.text.Normalizer
import kotlin.math.abs

/** 只推断同车小人的动作，保留用户原有的场景名、图标和气泡。 */
object PassengerActivityMapper {
    private val names = buildMap {
        fun aliases(action: PassengerActivity, vararg groups: String) {
            for (words in groups) words.split(' ').forEach { put(it, action) }
        }
        aliases(
            PassengerActivity.CODE,
            "编程 编码 写码 敲代码 写代码 代码 敲码 调试 开发 算法 前端 后端 程序 修bug 写bug 刷力扣",
            "力扣 编程学习 游戏开发 编程练习 学习编程 写程序 刷算法 code coding dev debug",
            "python java kotlin js sql git c++ 💻",
        )
        aliases(
            PassengerActivity.VIDEO,
            "视频 看剧 追剧 追番 补番 刷剧 看番 电影 观影 影院 影视 电视剧 动漫 动画 番剧 看电视 短剧 直播",
            "b站 哔哩哔哩 video movie film bilibili youtube 🎬",
        )
        aliases(
            PassengerActivity.GAME,
            "游戏 打机 手游 端游 网游 电竞 开黑 排位 上分 打牌 掌机 打电动 玩游戏 休闲一局 玩掌机 读档",
            "game games gaming switch 🎮",
        )
        aliases(
            PassengerActivity.LEARN,
            "学习 自习 备考 复习 预习 考研 考公 公考 作业 写作业 读研 刷题 做题 真题 备课 听课 上课 网课",
            "看网课 视频课 线上课 单词 记单词 背词 背书 背诵 英语 听力 数学 高数 雅思 四六级 记忆 研习 复盘",
            "认真学习 learn study exam homework anki 📚",
        )
        aliases(
            PassengerActivity.WORK,
            "工作 办公 开会 会议 视频会议 上班 加班 赶工 方案 汇报 邮件 表格 做表 周报 文档 剪辑 剪视频",
            "修图 做图 远程办公 work office ppt excel word email meeting 💼",
        )
        aliases(
            PassengerActivity.READ,
            "阅读 看书 读书 读报 文献 小说 漫画 读论文 看论文 看小说 读小说 读文献 精读 电子书 读物 读诗",
            "沉浸阅读 read book books reading kindle 📖",
        )
        aliases(
            PassengerActivity.RESEARCH,
            "研究 论文 实验 科研 调研 查资料 课题 钻研 分析 研究文献 查文献 research paper 🔎",
        )
        aliases(
            PassengerActivity.WRITE,
            "写作 写字 练字 写书 写稿 写文 创作 手账 手帐 日记 随笔 文案 笔记 码字 记事 写小说 写论文",
            "写日记 记笔记 做笔记 读书笔记 写手账 write writing note notes diary",
            "journal ✍",
        )
        aliases(
            PassengerActivity.MUSIC,
            "音乐 白噪音 听歌 听书 听播客 播客 听小说 听电台 听音乐 有声书 耳机 music song radio",
            "podcast 🎵 🎧",
        )
        aliases(
            PassengerActivity.DRAW,
            "画画 绘画 画图 画图纸 手绘 绘图 涂鸦 涂色 美术 插画 速写 素描 画稿 画漫画 写生 彩绘 练画 板绘",
            "画幅画 画一画 art draw sketch drawing paint 🎨 🖌",
        )
        aliases(
            PassengerActivity.DRINK,
            "喝水 喝茶 品茶 泡茶 奶茶 饮料 饮品 咖啡 茶歇 茶饮 热饮 喝咖啡 补水 拿铁 tea cafe",
            "café coffee drink ☕ 🍵 🧋",
        )
        aliases(
            PassengerActivity.EAT,
            "吃饭 用餐 干饭 吃东西 早饭 午饭 晚饭 早餐 午餐 晚餐 便当 零食 美食 盒饭 加餐 夜宵 吃点心",
            "eat food meal lunch dinner 🍱 🍜",
        )
        aliases(
            PassengerActivity.PHONE,
            "手机 聊天 微信 刷屏 刷帖 刷微博 微博 小红书 刷动态 看消息 回消息 回信息 发消息 发短信 逛淘宝",
            "刷抖音 购物 刷手机 phone chat text wechat 📱 💬",
        )
        aliases(
            PassengerActivity.NAP,
            "睡觉 睡眠 睡一觉 睡会 午睡 午休 休息 打盹 小睡 补觉 小憩 休憩 闭目 养神 冥想 静坐 放空 发呆",
            "闭目养神 打个盹 眯一会 眯会 nap rest sleep meditation 😴 💤",
        )
    }
    private val byLength = names.entries.filter { it.key.first().isLetterOrDigit() }.sortedByDescending { it.key.length }
    private val emoji = names.filterKeys { !it.first().isLetterOrDigit() }
    private val latinWord = Regex("[a-z0-9+]+")
    private val icons = buildMap {
        fun icons(action: PassengerActivity, keys: String) {
            keys.split(' ').forEach { put(it, action) }
        }
        icons(PassengerActivity.CODE, "code terminal laptop computer")
        icons(PassengerActivity.VIDEO, "movie camera photography")
        icons(PassengerActivity.GAME, "game")
        icons(PassengerActivity.LEARN, "learn math")
        icons(PassengerActivity.WORK, "work")
        icons(PassengerActivity.READ, "read")
        icons(PassengerActivity.RESEARCH, "research mind")
        icons(PassengerActivity.WRITE, "pen")
        icons(PassengerActivity.MUSIC, "music")
        icons(PassengerActivity.DRAW, "art palette")
        icons(PassengerActivity.DRINK, "coffee")
        icons(PassengerActivity.EAT, "food fastfood pizza")
        icons(PassengerActivity.PHONE, "phone smartphone chat shop web")
        icons(PassengerActivity.NAP, "yoga")
    }

    fun fromFocusType(focusType: FocusType?): PassengerActivity {
        if (focusType == null) return PassengerActivity.OTHER
        return match(focusType.displayName, focusType.iconName, focusType.id)
    }

    // 预设也允许改名。只有名称没有给出明确动作时，才沿用图标和原预设。
    fun match(name: String, iconName: String, id: String = ""): PassengerActivity =
        fromName(name) ?: icons[iconName.trim().lowercase()] ?: PassengerActivity.fromCode(id)

    internal fun fromName(raw: String): PassengerActivity? {
        if (raw.isBlank()) return null
        val name = Normalizer.normalize(FocusName.clean(raw), Normalizer.Form.NFKC)
            .lowercase().replace("\uFE0F", "")
        val compact = name.filter { it.isLetterOrDigit() || it == '+' }
        names[compact]?.let { return it }
        val words = latinWord.findAll(name).map { it.value }.toList()
        // 优先完整短语（如“游戏开发”“视频会议”），英文只认完整单词，避免把 workout 判成工作。
        for ((key, action) in byLength) {
            val matches = when {
                key.all { it in 'a'..'z' || it == '+' } -> key in words
                else -> key in compact
            }
            if (matches) return action
        }
        if (compact.startsWith("读") && compact.length > 1) return PassengerActivity.READ
        emoji.entries.firstOrNull { it.key in name }?.let { return it.value }
        // 新场景最多四字。四字英文只容忍相邻字母颠倒，避免把 core 等短词误判成 code。
        if (compact.length < 4 || compact.length > 16) return null
        val latin = compact.all { it in 'a'..'z' }
        return byLength.asSequence()
            .filter { (key) ->
                if (latin) key.first() in 'a'..'z' && (key.length >= 5 || key.length == 4 && compact.length == 4)
                else key.length >= 4 && key.length == compact.length
            }
            .filter { (key) -> oneEditApart(key, compact, swapOnly = latin && key.length == 4) }
            .map { it.value }.distinct().singleOrNull()
    }

    private fun oneEditApart(a: String, b: String, swapOnly: Boolean): Boolean {
        if (abs(a.length - b.length) > 1) return false
        val i = a.commonPrefixWith(b).length
        if (a.length != b.length) {
            val longer = if (a.length > b.length) a else b
            val shorter = if (a.length > b.length) b else a
            return longer.regionMatches(i + 1, shorter, i, shorter.length - i)
        }
        if (i == a.length || !swapOnly && a.regionMatches(i + 1, b, i + 1, a.length - i - 1)) return true
        return i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] &&
            a.regionMatches(i + 2, b, i + 2, a.length - i - 2)
    }
}
