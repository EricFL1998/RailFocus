package com.hsr.railfocus.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OnboardingTest {
    @get:Rule val compose = createComposeRule()

    private val shown = mutableListOf<String>()
    private var completions = 0

    private fun showWelcome(pageIds: List<String> = emptyList(), initialPageId: String? = null) {
        compose.setContent {
            RailFocusTheme {
                OnboardingPagerFlow(
                    overview = PermissionsOverview.from(emptyList()),
                    onRequestPermission = { error("Unexpected permission request") },
                    onComplete = { completions++ },
                    pageIds = pageIds,
                    initialPageId = initialPageId,
                    onPageShown = { shown.add(it) },
                )
            }
        }
    }

    @Test
    fun subsetKeepsOriginalPagesAndOnlyMarksSettledPages() {
        showWelcome(pageIds = listOf("location", "club"))
        compose.onNodeWithText("从身边的车站出发").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("location"), shown) }
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("一路里程，一路升级").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("location", "club"), shown) }
        compose.onNodeWithText("开始第一段旅程").performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }

    @Test
    fun singlePageUsesTheOriginalCompletionButton() {
        showWelcome(pageIds = listOf("club"))
        compose.onNodeWithText("一路里程，一路升级").assertIsDisplayed()
        compose.onNodeWithText("开始第一段旅程").performClick()
        compose.runOnIdle {
            assertEquals(listOf("club"), shown)
            assertEquals(1, completions)
        }
    }

    @Test
    fun interruptedFirstRunResumesWithoutMarkingTheFirstPage() {
        showWelcome(initialPageId = "location")
        compose.onNodeWithText("从身边的车站出发").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("location"), shown) }
    }
}
