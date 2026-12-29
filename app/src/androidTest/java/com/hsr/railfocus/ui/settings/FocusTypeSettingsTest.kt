package com.hsr.railfocus.ui.settings

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FocusTypeSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scene = FocusType(
        id = "study",
        displayName = "阅读",
        iconName = "Lightbulb",
        colorHex = 0xFF2E7D32.toInt(),
        containerColorHex = 0x332E7D32,
    )

    private fun showEditor(original: FocusType?): MutableList<FocusType> {
        val saved = mutableListOf<FocusType>()
        compose.setContent {
            RailFocusTheme {
                EditFocusTypeSheet(
                    focusType = original,
                    missingPermissions = emptyList(),
                    onGrant = {},
                    onDismiss = {},
                    onSave = { saved.add(it) },
                )
            }
        }
        return saved
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))
    private fun icon(id: Int) = compose.onNodeWithContentDescription(context.getString(id))

    @Test
    fun narrowSceneCardShowsTheSameRulesAsTheEditorOnlyWhenApplicable() {
        val current = mutableStateOf(
            scene.copy(
                pausedAppPackages = setOf("app.video"),
                allowedAppPackages = "mail, mail, calendar, ",
                callFilter = "CONTACTS",
            ),
        )
        compose.setContent {
            RailFocusTheme {
                FocusTypeItem(current.value, Modifier.width(280.dp), onEdit = {}, onDelete = {})
            }
        }
        fun status(id: Int, vararg args: Any) =
            compose.onNodeWithText(context.getString(id, *args), useUnmergedTree = true)
        status(R.string.scene_short_pause, 1).assertIsDisplayed()
        status(R.string.scene_short_screen).assertIsDisplayed()
        status(R.string.scene_summary_apps, 2).assertIsDisplayed()
        status(R.string.settings_call_contacts).assertIsDisplayed()
        compose.runOnIdle { current.value = current.value.copy(dndMode = DND_ALARMS) }
        status(R.string.settings_dnd_alarms).assertIsDisplayed()
        status(R.string.scene_summary_apps, 2).assertDoesNotExist()
        status(R.string.settings_call_contacts).assertDoesNotExist()
    }

    @Test
    fun colorSelectionCanBeCollapsedWithoutLosingTheDraft() {
        val saved = showEditor(scene)
        val palette = icon(R.string.scene_choose_color)
        val blue = icon(R.string.fts_color_blue)
        blue.assertDoesNotExist()
        palette.performClick()
        blue.performClick()
        palette.performClick()
        blue.assertDoesNotExist()
        text(R.string.settings_save_settings).performClick()
        compose.runOnIdle { assertEquals(0xFF1565C0.toInt(), saved.single().colorHex) }
    }

    @Test
    fun collapsedRulesShowTheCurrentDraftAndOmitInactiveOptions() {
        val original = scene.copy(
            allowedAppPackages = "app.mail, app.mail, app.reader, ",
            muteNotificationPreview = true,
            callFilter = "CONTACTS",
            allowRepeatedCalls = false,
            autoReplySms = true,
        )
        val saved = showEditor(original)
        val notifications = text(R.string.scene_notifications)
        val calls = text(R.string.scene_calls)
        calls.performScrollTo()
        compose.onNodeWithText(context.getString(R.string.scene_summary_apps, 2)).assertIsDisplayed()
        icon(R.string.settings_mute_preview).assertIsDisplayed()
        text(R.string.settings_call_contacts).assertIsDisplayed()
        icon(R.string.settings_call_repeat).assertDoesNotExist()
        icon(R.string.settings_auto_reply_sms).assertIsDisplayed()

        notifications.performClick()
        icon(R.string.settings_allow_notif).performScrollTo().performClick()
        calls.performScrollTo().performClick()
        icon(R.string.settings_allow_notif).assertDoesNotExist()
        text(R.string.settings_call_everyone).performScrollTo().performClick()
        calls.performScrollTo().performClick()
        text(R.string.scene_short_muted).assertIsDisplayed()
        text(R.string.settings_call_everyone).assertIsDisplayed()
        icon(R.string.settings_mute_preview).assertDoesNotExist()
        icon(R.string.settings_auto_reply_sms).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, saved.size) }
    }

    @Test
    fun newSceneHasAnIndependentDndSwitchAndRemembersTheLastLevelWhileEditing() {
        val saved = showEditor(null)
        compose.onNode(hasSetTextAction()).performTextReplacement("夜读")
        val dnd = text(R.string.settings_dnd_section)
        val alarms = text(R.string.settings_dnd_alarms)
        dnd.assertIsOff()
        alarms.assertDoesNotExist()
        text(R.string.settings_dnd_off).assertDoesNotExist()
        dnd.performScrollTo().performClick()
        text(R.string.settings_dnd_priority).assertIsSelected()
        text(R.string.scene_notifications).assertIsDisplayed()
        alarms.performScrollTo().performTouchInput { click() }
        text(R.string.scene_notifications).assertDoesNotExist()
        dnd.performScrollTo().performClick()
        alarms.assertDoesNotExist()
        dnd.performClick()
        alarms.assertIsSelected()
        text(R.string.action_done).performClick()
        compose.runOnIdle {
            assertEquals("夜读", saved.single().displayName)
            assertEquals("ALARMS_ONLY", saved.single().dndMode)
        }
    }

    @Test
    fun cancelledSwipeKeepsTheOldLevelAndReleasedSwipeCommitsOnlyOnSave() {
        val saved = showEditor(scene)
        val priority = text(R.string.settings_dnd_priority).performScrollTo()
        priority.performTouchInput {
            down(center)
            moveTo(center + Offset(width * 1.8f, 0f))
            cancel()
        }
        priority.assertIsSelected()
        text(R.string.settings_save_settings).assertIsNotEnabled()
        priority.performTouchInput {
            swipe(center, center + Offset(width * 2f, 0f), durationMillis = 300)
        }
        compose.mainClock.advanceTimeBy(600)
        text(R.string.settings_dnd_total_silence).assertIsSelected()
        text(R.string.scene_notifications).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, saved.size) }
        text(R.string.settings_save_settings).performClick()
        compose.runOnIdle { assertEquals(scene.copy(dndMode = "TOTAL_SILENCE"), saved.single()) }
    }

    @Test
    fun editingAnOldScenePreservesLegacyValuesAndHiddenRules() {
        val original = scene.copy(
            displayName = "旧版长场景名称",
            colorHex = 0xFFFFFFCC.toInt(),
            containerColorHex = 0xFFEFE5A0.toInt(),
            dndMode = "TOTAL_SILENCE",
            allowedNotificationCategories = "IM,WORK",
            allowedAppPackages = "app.mail, app.calendar",
            muteNotificationPreview = true,
            callFilter = "CONTACTS",
            allowRepeatedCalls = false,
            autoReplySms = true,
            pausedAppPackages = setOf("app.movie"),
        )
        val saved = showEditor(original)
        val save = text(R.string.settings_save_settings)
        save.assertIsNotEnabled()
        text(R.string.settings_dnd_total_silence).assertIsSelected()
        text(R.string.settings_dnd_priority).performScrollTo().performClick()
        text(R.string.scene_notifications).performScrollTo().performClick()
        text(R.string.settings_mute_preview).assertIsOn()
        text(R.string.scene_calls).performScrollTo().performClick()
        text(R.string.settings_call_contacts).assertIsSelected()
        text(R.string.settings_call_everyone).performScrollTo().performClick()
        text(R.string.settings_call_repeat).assertDoesNotExist()
        text(R.string.settings_auto_reply_sms).assertDoesNotExist()
        text(R.string.settings_call_contacts).performScrollTo().performClick()
        text(R.string.settings_call_repeat).assertIsOff()
        text(R.string.settings_auto_reply_sms).assertIsOn()
        text(R.string.settings_dnd_section).performScrollTo().performClick()
        text(R.string.scene_notifications).assertDoesNotExist()
        icon(R.string.settings_allow_notif).assertDoesNotExist()
        text(R.string.settings_keep_screen_on_label).performScrollTo().performClick()
        save.performClick()
        compose.runOnIdle {
            assertEquals(original.copy(dndMode = "OFF", keepScreenOn = false), saved.single())
        }
    }

    @Test
    fun renamingAnOldSceneDoesNotReenableDndOrNormalizeItsAppListAndColors() {
        val original = scene.copy(
            dndMode = "OFF",
            colorHex = 0xFF000000.toInt(),
            containerColorHex = 0xFFBBDDCC.toInt(),
            allowedAppPackages = "app.mail, app.calendar",
            pausedAppPackages = setOf("app.reader"),
        )
        val saved = showEditor(original)
        text(R.string.settings_dnd_section).assertIsOff()
        compose.onNode(hasSetTextAction()).performTextReplacement("阅读课")
        text(R.string.settings_save_settings).performClick()
        compose.runOnIdle { assertEquals(original.copy(displayName = "阅读课"), saved.single()) }
    }

    @Test
    fun deleteAndCancelledTouchesDoNotOpenTheScene() {
        val actions = mutableListOf<String>()
        compose.setContent {
            RailFocusTheme {
                FocusTypeItem(scene, onEdit = { actions.add("edit") }, onDelete = { actions.add("delete") })
            }
        }

        val card = compose.onNodeWithText(scene.displayName)
        val bounds = card.fetchSemanticsNode().boundsInRoot
        card.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(240)
        card.performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(bounds, card.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithContentDescription(context.getString(R.string.settings_delete))
            .performTouchInput { click() }
        card.performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("delete", "edit"), actions) }
    }

    @Test
    fun notificationOptionsFollowTheRowAndSaveOnlyOnce() {
        val saved = showEditor(scene)
        text(R.string.scene_notifications).performScrollTo().performTouchInput { click() }
        val toggle = icon(R.string.settings_allow_notif)
        val preview = text(R.string.settings_mute_preview)
        toggle.performScrollTo().assertIsOn().performTouchInput { click() }
        toggle.assertIsOff()
        preview.assertDoesNotExist()
        toggle.performTouchInput { click() }
        preview.performScrollTo().assertIsOff().performTouchInput { click() }
        preview.assertIsOn()
        compose.onNodeWithText(context.getString(R.string.settings_save_settings)).performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(true, saved.single().allowNotifications)
            assertEquals(true, saved.single().muteNotificationPreview)
        }
    }
}
