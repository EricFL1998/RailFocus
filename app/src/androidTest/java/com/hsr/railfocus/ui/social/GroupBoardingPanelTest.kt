package com.hsr.railfocus.ui.social

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.remote.nearby.NearbyRoomMember
import com.hsr.railfocus.data.remote.nearby.NearbyRoomSnapshot
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GroupBoardingPanelTest {
    @get:Rule val compose = createComposeRule()
    private val a = Station("南京南", "南京南", "南京南站", "江苏", "南京", 31.970797, 118.793052, true, 2)
    private val b = Station("江宁", "江宁", "江宁站", "江苏", "南京", 31.938699, 118.893915, true, 2)
    private val route = PathResult(listOf(a,b), 4, 12.09, listOf(PathResult.PathEdge(a,b,4,"宁杭高速线",12.09,222)))
    private fun fixture(host: Boolean) = NearbyJourneyState(uid = if (host) 10001L else 10002L, enabled = true,
        room = NearbyRoomSnapshot("FIXTURE", "ready", host, 2, 3, 1000, 50000, route = route,
            members = listOf(NearbyRoomMember(10001, "发起旅客", 1, true, false, "5", "02A"),
                NearbyRoomMember(10002, "同行旅客", 2, false, false, if (host) null else "5", if (host) null else "02B"))))
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.externalCacheDir, "nearby_ui_shots")
        dir.mkdirs()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun hostActuallyAssignsGuestThenChoosesPrivateModeAndReadyControls() {
        val state = mutableStateOf(fixture(true))
        val assignments = mutableListOf<Triple<Long,String,String>>()
        var started = false
        val actions = GroupBoardingActions(
            assign = { uid, carriage, seat ->
                assignments += Triple(uid, carriage, seat)
                state.value = state.value.copy(room = state.value.room!!.copy(members = state.value.room!!.members.map {
                    if (it.uid == uid) it.copy(carriageNumber=carriage, seatNumber=seat) else it
                }))
            },
            selectMode = { state.value = state.value.copy(localMode = it) },
            toggleReady = { state.value = state.value.copy(room = state.value.room!!.copy(members =
                state.value.room!!.members.map { if (it.uid == 10001L) it.copy(ready = !it.ready) else it })) },
            start = { started = true }, kick = {}, leave = {},
        )
        compose.setContent {
            RailFocusTheme { Box(Modifier.fillMaxSize(), contentAlignment=Alignment.BottomCenter) {
                GroupBoardingPanel(state.value, FocusType.DEFAULT_LIST, MembershipTier.CLASSIC, actions, {}, {})
            } }
        }
        compose.onNodeWithText("南京南 → 江宁").assertIsDisplayed()
        compose.onNodeWithText("同行旅客").performScrollTo().performClick()
        compose.onNodeWithTag("nearby-seat-02B").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Triple(10002L,"5","02B"), assignments.single()) }
        capture("host_assigned")
        compose.onNodeWithText("编程").performScrollTo().performClick()
        compose.onNodeWithTag("nearby-ready").performScrollTo().performClick()
        compose.onNodeWithTag("nearby-start").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            state.value = state.value.copy(room = state.value.room!!.copy(members =
                state.value.room!!.members.map { it.copy(ready = true) }))
        }
        compose.onNodeWithTag("nearby-start").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(started) }
        capture("host_ready")
    }

    @Test
    fun guestCannotAssignSeatsAndItsOwnModeIsLocalBeforeReady() {
        val state = mutableStateOf(fixture(false))
        var localMode: String? = null
        var ready = false
        val actions = GroupBoardingActions(assign = { _,_,_ -> error("guest cannot assign") },
            selectMode = { localMode = it.id; state.value = state.value.copy(localMode=it) },
            toggleReady = { ready = true }, start = { error("guest cannot start") }, kick = {}, leave = {})
        compose.setContent {
            RailFocusTheme(darkTheme = true) { Box(Modifier.fillMaxSize(), contentAlignment=Alignment.BottomCenter) {
                GroupBoardingPanel(state.value, FocusType.DEFAULT_LIST, MembershipTier.CLASSIC, actions, {}, {})
            } }
        }
        compose.onNodeWithTag("nearby-seat-02A").assertDoesNotExist()
        compose.onNodeWithTag("nearby-start").assertDoesNotExist()
        compose.onNodeWithText("5车 02B").assertIsDisplayed()
        compose.onNodeWithTag("nearby-ready").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("学习").performScrollTo().performClick()
        compose.onNodeWithTag("nearby-ready").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("learn", localMode); assertTrue(ready) }
        capture("guest_local_mode")
    }
}
