package com.hsr.railfocus.domain.model

/** 专注场景名称和同车气泡共用的单行限制。按 Unicode 码点计数，避免截断代理对。 */
object FocusName {
    const val MAX_LENGTH = 4
    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}]")

    fun clean(text: String): String = text.replace(invisible, "").trim()

    fun length(text: String): Int = clean(text).let { it.codePointCount(0, it.length) }

    fun isValid(text: String): Boolean = length(text) in 1..MAX_LENGTH

    fun forBubble(text: String?): String {
        val name = clean(text.orEmpty())
        if (name.codePointCount(0, name.length) <= MAX_LENGTH) return name
        return name.substring(0, name.offsetByCodePoints(0, MAX_LENGTH)).trimEnd()
    }
}
