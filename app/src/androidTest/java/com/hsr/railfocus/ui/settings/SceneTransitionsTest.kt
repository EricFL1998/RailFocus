package com.hsr.railfocus.ui.settings

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.ui.account.AccountSettingsContent
import com.hsr.railfocus.ui.account.AccountSettingsUiState
import com.hsr.railfocus.ui.components.RailPageWindowProperties
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.home.HomeMenuContent
import com.hsr.railfocus.ui.home.components.HomePanelSheet
import com.hsr.railfocus.ui.home.components.MyJourneysContent
import com.hsr.railfocus.ui.navigation.MyButtonPage
import com.hsr.railfocus.ui.navigation.MyPageEntry
import com.hsr.railfocus.ui.navigation.Screen
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SceneTransitionsTest {
    @get:Rule val compose = createComposeRule()
    private val saved = mutableListOf<FocusType>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entry get() = compose.onNode(hasText(context.getString(R.string.settings_focus_management)) and hasClickAction())
    private val scene get() = compose.onNodeWithText(FocusType.DEFAULT_LIST[3].displayName)
    private val back get() = compose.onNodeWithContentDescription(context.getString(R.string.selection_back))

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
    private fun showMyPanel(
        reduced: Boolean = false,
        expanded: Boolean = false,
        authState: AuthState = AuthState.LoggedOut,
    ) {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    val nav = rememberNavController()
                    val origin = remember { mutableStateOf(Rect.Zero) }
                    NavHost(nav, startDestination = Screen.Home) {
                        composable<Screen.Home> {
                            val myOrigin = remember { mutableStateOf<Rect?>(null) }
                            SharedTransitionLayout {
                                HomeMenuContent(
                                    onStartJourney = {},
                                    onMyJourneysClick = { myOrigin.value = it },
                                    onDataClick = {},
                                    sharedTransitionScope = this,
                                    animatedVisibilityScope = null,
                                )
                            }
                            myOrigin.value?.let { button ->
                                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = expanded)
                                HomePanelSheet(sheet, onDismiss = { myOrigin.value = null }, origin = button) {
                                    MyJourneysContent(
                                        uiState = HistoryUiState(isLoading = false),
                                        authState = authState,
                                        onSettingsClick = {},
                                        onAccountClick = {
                                            origin.value = it
                                            nav.navigate(Screen.MyPage(MyPageEntry.ACCOUNT))
                                        },
                                        onFocusTypeSettingsClick = {
                                            origin.value = it
                                            nav.navigate(Screen.MyFocusScenes) { launchSingleTop = true }
                                        },
                                        onStatusFilter = {},
                                        onFocusTypeFilter = {},
                                        onSortOrder = {},
                                        isFullyExpanded = { sheet.currentValue == SheetValue.Expanded },
                                        isSheetOpening = sheet.currentValue == SheetValue.Hidden,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        dialog<Screen.MyPage>(dialogProperties = RailPageWindowProperties) {
                            assertFalse(origin.value.isEmpty)
                            MyButtonPage(origin.value, onDismiss = { nav.popBackStack() }) { back ->
                                AccountSettingsContent(
                                    authState = authState,
                                    uiState = AccountSettingsUiState(),
                                    onBack = back,
                                    onOpenTerms = {},
                                    onOpenPrivacy = {},
                                )
                            }
                        }
                        dialog<Screen.MyFocusScenes>(dialogProperties = RailPageWindowProperties) {
                            FocusScenesFromMy(origin.value, onDismiss = { nav.popBackStack() }) { back ->
                                FocusTypeSettingsContent(
                                    focusTypes = FocusType.DEFAULT_LIST,
                                    missingPermissions = emptyList(),
                                    onBack = back,
                                    onGrant = {},
                                    onSave = { saved.add(it) },
                                    onDelete = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.home_my_journeys)).performTouchInput { click() }
        compose.waitForIdle()
    }

    @Test
    fun closingThePanelReturnsToTheHomeButtonAndAllowsReopening() {
        showMyPanel()
        entry.assertIsDisplayed()
        Espresso.pressBack()
        entry.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.home_my_journeys)).performTouchInput { click() }
        entry.assertIsDisplayed()
    }

    @Test
    fun accountIdentityIsLaidOutWithTheTitleDuringExpansion() {
        showMyPanel(authState = AuthState.LoggedIn(AccountUser(id = "test", nickname = "旅客", avatarSeed = 0)))
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(context.getString(R.string.account_avatar_cd)).performClick()
        advanceUntilTitle(R.string.account_settings_title)
        compose.onNodeWithText("旅客").assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.account_edit_avatar)).assertExists()
    }

    @Test
    fun loadedScenesNeverStartWithAnEmptyListUnderTheAddButton() {
        showMyPanel()
        compose.mainClock.autoAdvance = false
        entry.performClick()
        advanceUntilTitle(R.string.settings_add_scene)
        compose.onNodeWithText(FocusType.DEFAULT_LIST.first().displayName).assertExists()
    }

    @Test
    fun nameEditorIsLaidOutWithTheTitleDuringExpansion() {
        showMyPanel()
        entry.performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        scene.performClick()
        advanceUntilTitle(R.string.settings_edit_scene_title)
        compose.onNode(hasSetTextAction() and hasText(FocusType.DEFAULT_LIST[3].displayName)).assertExists()
    }

    private fun advanceUntilTitle(title: Int) {
        val heading = hasText(context.getString(title))
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            if (compose.onAllNodes(heading, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) return
        }
        error("Page title did not appear during expansion")
    }

    @Test
    fun accountExpandsFromAvatarAndReturnsToSameHalfOpenPanel() {
        showMyPanel(authState = AuthState.LoggedIn(AccountUser(id = "test", nickname = "旅客", avatarSeed = 0)))
        val avatar = compose.onNodeWithContentDescription(context.getString(R.string.account_avatar_cd))
        val edit = compose.onNodeWithContentDescription(context.getString(R.string.account_edit_avatar))
        val source = avatar.fetchSemanticsNode().boundsInRoot
        avatar.performTouchInput { click() }
        edit.assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        edit.assertDoesNotExist()
        assertEquals(source, avatar.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun returnsToTheSamePanelAndSavesTheTappedSceneOnlyOnce() {
        showMyPanel()
        val source = entry.fetchSemanticsNode().boundsInRoot
        entry.performTouchInput { click() }
        scene.assertIsDisplayed().performTouchInput { click() }
        compose.onNode(hasSetTextAction()).performTextReplacement("夜读")
        val save = compose.onNodeWithText(context.getString(R.string.settings_save_settings))
        save.performTouchInput {
            click()
            click()
        }
        compose.waitForIdle()
        assertEquals(FocusType.DEFAULT_LIST[3].copy(displayName = "夜读"), saved.single())
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        back.performTouchInput { click() }
        compose.waitForIdle()
        back.assertDoesNotExist()
        assertEquals(source, entry.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun systemBackClosesOnlyOneLayerAndDiscardsUnsavedChanges() {
        showMyPanel()
        entry.performClick()
        scene.performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("夜读")
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        scene.assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        back.assertDoesNotExist()
        entry.assertIsDisplayed()
        assertEquals(0, saved.size)
    }

    @Test
    fun closingDuringExpansionLeavesTheSourceUsable() {
        showMyPanel()
        compose.mainClock.autoAdvance = false
        entry.performClick()
        compose.mainClock.advanceTimeBy(128)
        back.performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.mainClock.autoAdvance = true
        back.assertDoesNotExist()
        entry.performClick()
        scene.assertIsDisplayed()
    }

    @Test
    fun pullingEditorDownReturnsToTheListThenToTheExpandedPanel() {
        showMyPanel(expanded = true)
        val source = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()
        scene.performClick()
        compose.onNodeWithText(context.getString(R.string.settings_edit_scene_title)).performTouchInput {
            swipe(center, center + Offset(0f, height * 4f), durationMillis = 150)
        }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        scene.assertIsDisplayed()
        back.performClick()
        compose.waitForIdle()
        assertEquals(source, entry.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        assertEquals(0, saved.size)
    }

    @Test
    fun reducedMotionStillSupportsCreatingAndCancelling() {
        showMyPanel(reduced = true)
        entry.performClick()
        compose.onNodeWithText(context.getString(R.string.settings_add_scene), useUnmergedTree = true)
            .performTouchInput { click() }
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_cancel)).performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        back.performClick()
        entry.assertIsDisplayed()
        assertEquals(0, saved.size)
    }
}
