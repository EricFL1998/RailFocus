package com.hsr.railfocus.ui

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.settings.AppListLoader
import com.hsr.railfocus.ui.settings.EditFocusTypeSheet
import com.hsr.railfocus.ui.settings.FocusTypeItem
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.util.protectedFocusPackages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppPauseSettingsTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun showEditor(
        original: FocusType,
        missingPermissions: List<PermissionType> = emptyList(),
        onGrant: (PermissionType) -> Unit = {},
    ): State<FocusType> {
        val scene = mutableStateOf(original)
        val editing = mutableStateOf(true)
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                FocusTypeItem(scene.value, onEdit = { editing.value = true }, onDelete = {})
                if (editing.value) {
                    EditFocusTypeSheet(
                        focusType = scene.value,
                        missingPermissions = missingPermissions,
                        onGrant = onGrant,
                        onDismiss = { editing.value = false },
                        onSave = {
                            scene.value = it
                            editing.value = false
                        },
                    )
                }
            }
        }
        return scene
    }

    @Suppress("DEPRECATION")
    private fun appLabel(pkg: String): String =
        context.packageManager.getApplicationInfo(pkg, 0).loadLabel(context.packageManager).toString()

    @Test
    fun whitelistShowsAppsOnlyInEditorAndKeepsPauseListIndependent() {
        val app = runBlocking { AppListLoader.getInstalledApps(context) }.first()
        val name = appLabel(app.packageName)
        val original = FocusType.DEFAULT_LIST.first().copy(pausedAppPackages = setOf("app.music"))
        val scene = showEditor(original)
        val rules = compose.onNodeWithText(context.getString(R.string.scene_notifications))
        rules.performScrollTo().performClick()
        val whitelist = compose.onNodeWithText(context.getString(R.string.settings_app_whitelist_card_title))
        val save = compose.onNodeWithText(context.getString(R.string.settings_save_settings))
        val icon = compose.onNodeWithContentDescription(name, useUnmergedTree = true)
        fun checkIcon() {
            whitelist.performScrollTo()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(name), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            icon.assertIsDisplayed()
        }
        whitelist.performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(app.packageName)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(app.packageName).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_confirm, 1)).performClick()
        checkIcon()
        val allow = compose.onNodeWithContentDescription(context.getString(R.string.settings_allow_notif))
        allow.performScrollTo().performClick()
        icon.assertDoesNotExist()
        allow.performClick()
        checkIcon()
        compose.onNodeWithText(context.getString(R.string.scene_calls)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.settings_call_contacts))
            .performScrollTo().performClick().assertIsSelected()
        save.performClick()
        compose.runOnIdle {
            assertEquals(original.pausedAppPackages, scene.value.pausedAppPackages)
            assertEquals(app.packageName, scene.value.allowedAppPackages)
        }
        icon.assertDoesNotExist()
        compose.onNodeWithContentDescription(
            context.getString(R.string.settings_call_summary, context.getString(R.string.settings_call_contacts)),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        val summary = context.getString(R.string.settings_app_whitelist_selected_count, 1)
        compose.onNodeWithContentDescription(summary, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(summary, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(original.displayName).performClick()
        rules.performScrollTo().performClick()
        checkIcon()
        whitelist.performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_clear_all)).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_confirm, 0)).performClick()
        icon.assertDoesNotExist()
        save.performClick()
        compose.runOnIdle {
            assertTrue(scene.value.allowedAppPackages.isEmpty())
            assertEquals(original.pausedAppPackages, scene.value.pausedAppPackages)
        }
    }

    @Test
    fun unavailableAppsFromAnOldPauseListCanBeRemovedIndividually() {
        val original = FocusType.DEFAULT_LIST.first().copy(
            pausedAppPackages = setOf("old.device.reader", "old.device.radio"),
            allowedAppPackages = "old.device.reader",
        )
        val scene = showEditor(original)
        compose.onNodeWithText(context.getString(R.string.scene_pause_apps)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_cat_selected) + " 2").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("old.device.radio")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("old.device.radio").performClick()
        compose.onNodeWithText("old.device.reader").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_confirm, 1)).performClick()
        compose.runOnIdle { assertEquals(original, scene.value) }
        compose.onNodeWithText(context.getString(R.string.settings_save_settings)).performClick()
        compose.runOnIdle {
            assertEquals(original.copy(pausedAppPackages = setOf("old.device.reader")), scene.value)
        }
    }

    @Test
    fun editAndClearPauseListWithoutChangingNotificationRules() {
        val excluded = context.protectedFocusPackages()
        assertTrue(context.packageName in excluded)
        assertTrue("com.android.settings" in excluded)
        val app = runBlocking { AppListLoader.getInstalledApps(context) }.first { it.packageName !in excluded }
        val original = FocusType.DEFAULT_LIST.first().copy(
            allowNotifications = false,
            allowedAppPackages = "app.messages",
        )
        var requested: PermissionType? = null
        val scene = showEditor(original, listOf(PermissionType.USAGE_STATS)) { requested = it }

        fun openPicker() {
            compose.onNodeWithText("暂停应用").performScrollTo().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(app.packageName)).fetchSemanticsNodes().isNotEmpty()
            }
        }
        openPicker()
        compose.onNodeWithText(app.packageName).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_confirm, 1)).performClick()
        compose.onNodeWithText(context.getString(R.string.perm_title_usage_stats)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(PermissionType.USAGE_STATS, requested) }
        compose.onNodeWithText("保存设置").performClick()
        compose.runOnIdle {
            assertEquals(setOf(app.packageName), scene.value.pausedAppPackages)
            assertEquals(original.allowedAppPackages, scene.value.allowedAppPackages)
        }
        val name = appLabel(app.packageName)
        val icon = compose.onNodeWithContentDescription(name, useUnmergedTree = true)
        icon.assertDoesNotExist()
        compose.onNodeWithText(original.displayName).performClick()
        compose.onNodeWithText("暂停应用").performScrollTo()
        compose.waitUntil(5_000) { runCatching { icon.fetchSemanticsNode() }.isSuccess }
        icon.assertIsDisplayed()
        openPicker()
        compose.onNodeWithText("清空").performClick()
        compose.onNodeWithText(context.getString(R.string.settings_app_picker_confirm, 0)).performClick()
        compose.onNodeWithText("保存设置").performClick()
        compose.runOnIdle { assertTrue(scene.value.pausedAppPackages.isEmpty()) }
        icon.assertDoesNotExist()
    }
}
