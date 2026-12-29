package com.hsr.railfocus.ui.settings

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.ui.account.AccountSettingsContent
import com.hsr.railfocus.ui.account.AccountSettingsUiState
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.home.HomeMenuContent
import com.hsr.railfocus.ui.home.HomePanelActions
import com.hsr.railfocus.ui.home.components.HomePanelSheet
import com.hsr.railfocus.ui.home.components.HomePanelSlot
import com.hsr.railfocus.ui.home.components.LocalPanelPreparation
import com.hsr.railfocus.ui.home.components.MyJourneysContent
import com.hsr.railfocus.ui.navigation.MyPanelPages
import com.hsr.railfocus.ui.navigation.MyPageEntry
import com.hsr.railfocus.ui.navigation.Screen
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SceneTransitionsTest {
    @get:Rule val compose = createComposeRule()
    private val saved = mutableListOf<FocusType>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entry get() = compose.onNode(hasText(context.getString(R.string.settings_focus_management)) and hasClickAction())
    private val scene get() = compose.onNodeWithText(FocusType.DEFAULT_LIST[3].displayName)
    private val back get() = compose.onNodeWithContentDescription(context.getString(R.string.selection_back))

    private class PageModel(val onClose: () -> Unit) : ViewModel() {
        override fun onCleared() = onClose()
    }

    @Test
    fun closingAPageClearsItsViewModelsWhileThePanelStaysOpen() {
        var cleared = 0
        compose.setContent {
            RailFocusTheme {
                MyPanelPages(page = { _, back ->
                    viewModel { PageModel { cleared++ } }
                    Button(onClick = back) { Text("返回抽屉") }
                }) { _, open ->
                    Button(onClick = { open(MyPageEntry.SETTINGS, Rect.Zero) }) { Text("打开设置") }
                }
            }
        }
        repeat(2) { index ->
            compose.onNodeWithText("打开设置").performClick()
            compose.onNodeWithText("返回抽屉").performClick()
            compose.onNodeWithText("打开设置").assertIsDisplayed()
            compose.runOnIdle { assertEquals(index + 1, cleared) }
        }
    }

    @Test
    fun preparedPagesStayHiddenAndReuseOnlyTheSelectedEntry() {
        compose.mainClock.autoAdvance = false
        val mounted = mutableListOf<MyPageEntry>()
        var starts = 0
        val idle = mutableStateOf(false)
        val panelShown = mutableStateOf(false)
        val account = mutableStateOf(MyPageEntry.AUTH)
        compose.setContent {
            RailFocusTheme {
                val homeIdle = { idle.value }
                CompositionLocalProvider(LocalPanelPreparation provides if (panelShown.value) null else homeIdle) {
                    MyPanelPages(prepareAccount = account.value, page = { entry, back ->
                        DisposableEffect(Unit) {
                            starts++
                            mounted.add(entry)
                            onDispose { mounted.remove(entry) }
                        }
                        Button(onClick = back) { Text(entry.name) }
                    }) { _, open ->
                        Button(onClick = { open(account.value, Rect.Zero) }) { Text("打开账户") }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_600)
        compose.runOnIdle {
            assertTrue(mounted.isEmpty())
            idle.value = true
        }
        compose.mainClock.advanceTimeBy(2_600)
        compose.runOnIdle {
            assertEquals(listOf(MyPageEntry.SETTINGS, MyPageEntry.AUTH), mounted)
            panelShown.value = true
            account.value = MyPageEntry.ACCOUNT
        }
        compose.mainClock.advanceTimeBy(1_600)
        compose.runOnIdle { assertEquals(listOf(MyPageEntry.SETTINGS, MyPageEntry.ACCOUNT), mounted) }
        MyPageEntry.entries.forEach { compose.onNodeWithText(it.name).assertDoesNotExist() }
        compose.onNodeWithText("打开账户").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(MyPageEntry.SETTINGS.name).assertDoesNotExist()
        compose.onNodeWithText(MyPageEntry.ACCOUNT.name).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle {
            assertEquals(3, starts)
            assertEquals(listOf(MyPageEntry.SETTINGS), mounted)
        }
        compose.onNodeWithText("打开账户").assertIsDisplayed()
    }

    @Test
    fun editingKeepsTheListWindow() {
        lateinit var listRoot: android.view.View
        lateinit var editorRoot: android.view.View
        compose.setContent {
            RailFocusTheme {
                listRoot = LocalView.current.rootView
                SceneEditorSheet(
                    origin = Rect(20f, 40f, 360f, 160f),
                    creating = false,
                    onDismiss = {},
                    onSave = {},
                ) { _, _ ->
                    editorRoot = LocalView.current.rootView
                    Text("编辑场景")
                }
            }
        }
        compose.onNodeWithText("编辑场景").assertIsDisplayed()
        compose.runOnIdle { assertSame(listRoot, editorRoot) }
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
    private fun showMyPanel(
        reduced: Boolean = false,
        expanded: Boolean = false,
        authState: AuthState = AuthState.LoggedOut,
        prepare: Boolean = false,
    ) {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    val nav = rememberNavController()
                    NavHost(nav, startDestination = Screen.Home) {
                        composable<Screen.Home> {
                            val myOrigin = remember { mutableStateOf<Rect?>(null) }
                            val actions = remember { HomePanelActions() }
                            SharedTransitionLayout {
                                HomeMenuContent(
                                    panelActions = actions,
                                    onStartJourney = {},
                                    onMyJourneysClick = { myOrigin.value = it },
                                    onDataClick = {},
                                    sharedTransitionScope = this,
                                    animatedVisibilityScope = null,
                                )
                            }
                            HomePanelSlot(
                                open = myOrigin.value != null,
                                prepareWhen = { prepare && myOrigin.value == null },
                                delayMillis = 0,
                                trigger = actions.myJourneys,
                            ) {
                                val button = myOrigin.value ?: Rect.Zero
                                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = expanded)
                                MyPanelPages(page = { route, back ->
                                    if (route == MyPageEntry.SCENES) {
                                        FocusTypeSettingsContent(
                                            focusTypes = FocusType.DEFAULT_LIST,
                                            missingPermissions = emptyList(),
                                            onBack = back,
                                            onGrant = {},
                                            onSave = { saved.add(it) },
                                            onDelete = {},
                                        )
                                    } else {
                                        AccountSettingsContent(
                                            authState = authState,
                                            uiState = AccountSettingsUiState(),
                                            onBack = back,
                                            onOpenTerms = {},
                                            onOpenPrivacy = {},
                                        )
                                    }
                                }) { covered, open ->
                                    HomePanelSheet(sheet, onDismiss = { myOrigin.value = null }, origin = button) {
                                        MyJourneysContent(
                                            uiState = HistoryUiState(isLoading = false),
                                            authState = authState,
                                            covered = covered,
                                            onSettingsClick = { open(MyPageEntry.SETTINGS, it) },
                                            onAccountClick = { open(MyPageEntry.ACCOUNT, it) },
                                            onFocusTypeSettingsClick = { open(MyPageEntry.SCENES, it) },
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
        showMyPanel(prepare = true)
        entry.assertIsDisplayed()
        Espresso.pressBack()
        entry.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.home_my_journeys)).performTouchInput { click() }
        entry.assertIsDisplayed()
    }

    @Test
    fun editorHidesListActionsAndOutsideTapReturnsToTheList() {
        showMyPanel()
        entry.performClick()
        scene.performClick()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        back.assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(center.x, height * 0.04f)) }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        back.assertIsDisplayed()
        assertEquals(0, saved.size)
    }

    @Test
    fun expandedPanelCollapsesBeforeClosingAndScrimClosesIt() {
        showMyPanel()
        val start = entry.fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            swipe(Offset(center.x, height * 0.54f), Offset(center.x, height * 0.08f), 300)
        }
        compose.waitForIdle()
        assertTrue(entry.fetchSemanticsNode().boundsInRoot.top < start.top)
        Espresso.pressBack()
        compose.waitForIdle()
        assertEquals(start, entry.fetchSemanticsNode().boundsInRoot)
        compose.onRoot().performTouchInput { click(Offset(center.x, height * 0.25f)) }
        entry.assertDoesNotExist()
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
