package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.ui.components.SpiritPose
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CarriagePassengerLightingTest {
    private val screens = setOf(
        PassengerActivity.CODE, PassengerActivity.WORK, PassengerActivity.VIDEO, PassengerActivity.GAME,
        PassengerActivity.PHONE,
    )

    private fun frame(activity: PassengerActivity, night: Boolean, pose: SpiritPose = SpiritPose.SEATED): ImageBitmap {
        val image = ImageBitmap(128, 256)
        val camera = CarriageCamera(64f, Offset.Zero)
        val passenger = PassengerPeer("test", activity, 0, "南京南", "上海虹桥", true)
        val position = CarriagePosition(64f, 0f, 1f, pose)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(128f, 256f)) {
            drawPassenger(camera, passenger, position, clockMs = 0L, reduceMotion = true, isNight = night)
        }
        return image
    }

    @Test
    fun screenLightReachesTheLowerVisorAtNight() {
        for (activity in screens) {
            val day = frame(activity, false).toPixelMap()
            val night = frame(activity, true).toPixelMap()
            // 固定侧视下只采样脸部玻璃下半部，避开右下方的设备和屏幕光晕。
            var litPixels = 0
            for (y in 171..176) for (x in 71..76) {
                if (night[x, y].luminance() > day[x, y].luminance() + 0.01f) litPixels++
            }
            assertTrue("$activity lit $litPixels visor pixels", litPixels >= 12)
        }
    }

    @Test
    fun noScreenLightOnPaperOrWhileWalking() {
        for (activity in PassengerActivity.entries) {
            val pose = if (activity in screens) SpiritPose.WALKING else SpiritPose.SEATED
            val day = frame(activity, false, pose).asAndroidBitmap()
            val night = frame(activity, true, pose).asAndroidBitmap()
            assertTrue("$activity $pose", day.sameAs(night))
        }
    }
}
