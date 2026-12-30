package com.hsr.railfocus.domain.model

/** 本机场景名的输入限制，按 Unicode 码点计数。 */
object FocusName {
    const val MAX_LENGTH = 4
    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}]")

    fun clean(text: String): String = text.replace(invisible, "").trim()

    fun length(text: String): Int = clean(text).let { it.codePointCount(0, it.length) }

    fun isValid(text: String): Boolean = length(text) in 1..MAX_LENGTH
}
