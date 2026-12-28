package com.hsr.railfocus.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.PermissionState
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsOpeningTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun firstPermissionIsUsableBeforeTheLastRowIsLaidOut() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val permissions = PermissionType.entries.map { PermissionState(it, PermissionStatus.DENIED) }
        val chosen = mutableListOf<PermissionType>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                PermissionsReminderSection(rememberPermissionRows(permissions), onRequestPermission = { chosen.add(it) })
            }
        }
        val first = compose.onNodeWithText(context.getString(permissions.first().type.titleRes))
        val last = compose.onNodeWithText(context.getString(permissions.last().type.titleRes))
        first.assertIsDisplayed()
        last.assertDoesNotExist()
        first.performClick()
        compose.mainClock.autoAdvance = true
        last.assertExists()
        assertEquals(listOf(permissions.first().type), chosen)
    }
}
