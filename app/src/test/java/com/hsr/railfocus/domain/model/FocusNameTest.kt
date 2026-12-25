package com.hsr.railfocus.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusNameTest {
    @Test
    fun countsUnicodeAndKeepsBubblesSingleLine() {
        assertFalse(FocusName.isValid("  \n\u200B "))
        assertTrue(FocusName.isValid("  读三体🚄  "))
        assertFalse(FocusName.isValid("一二三四五"))
        assertEquals(4, FocusName.length("读三体🚄"))
        assertEquals("写论文🚄", FocusName.forBubble("  写\n论\u202E文🚄超长 "))
        assertEquals("", FocusName.forBubble(null))
    }
}
