package com.hsr.railfocus.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hsr.railfocus.data.repository.FactsSyncStatus
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FactsSyncSectionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun manualSyncShowsProgressAndRetainsCacheOnFailure() {
        val feedback = mutableStateOf(FactsSyncFeedback.Idle)
        var clicks = 0
        compose.setContent {
            RailFocusTheme {
                FactsSyncSection(
                    status = FactsSyncStatus(lastSyncAtMs = 1_700_000_000_000L, activeCloudCount = 42),
                    feedback = feedback.value,
                    onSync = {
                        clicks++
                        feedback.value = FactsSyncFeedback.Syncing
                    },
                )
            }
        }
        compose.onNodeWithText("立即同步").performClick()
        compose.onNodeWithText("同步中").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, clicks)
            feedback.value = FactsSyncFeedback.Failed
        }
        compose.onNodeWithText("离线阅读", substring = true).assertIsDisplayed()
        compose.onNodeWithText("已缓存 42 条云端知识").assertIsDisplayed()
        compose.onNodeWithText("上次检查", substring = true).assertIsDisplayed()
        compose.onNodeWithText("重新同步").assertIsEnabled()
    }

    @Test
    fun unfinishedBatchCanResumeAfterReopeningUnlessAutoSyncIsRunning() {
        val status = mutableStateOf(FactsSyncStatus(hasMore = true))
        compose.setContent {
            RailFocusTheme {
                FactsSyncSection(status.value, FactsSyncFeedback.Idle, onSync = {})
            }
        }
        compose.onNodeWithText("继续同步").assertIsEnabled()
        compose.runOnIdle { status.value = status.value.copy(syncing = true) }
        compose.onNodeWithText("同步中").assertIsNotEnabled()
    }
}
