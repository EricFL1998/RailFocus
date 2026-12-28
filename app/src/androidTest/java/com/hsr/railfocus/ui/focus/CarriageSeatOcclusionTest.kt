package com.hsr.railfocus.ui.focus

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CarriageSeatOcclusionTest {
    private val palette = CarriagePalette(lightColorScheme())

    // 侧视图以座位中心上方 38 为原点，每车厢单位对应两个像素。
    private fun IntArray.occupied(x: Int, y: Int) =
        this[(120 + (y + 38) * 2) * 240 + 120 + x * 2] ushr 24 > 128

    private fun render(
        camera: CarriageCamera, x: Float, depthScale: Float = 1.1f, draw: CarriageModel.() -> Unit,
    ): IntArray {
        val image = ImageBitmap(240, 240)
        val center = camera.point(x, -38f * camera.figureScale, NEAR_Z)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(240f, 240f)) {
            scale(2f, 2f, Offset.Zero) {
                translate(60f - center.x, 60f - center.y) {
                    model(camera, x, 0f, NEAR_Z, camera.figureScale, depthScale = depthScale).draw()
                }
            }
        }
        return IntArray(240 * 240).also { image.asAndroidBitmap().getPixels(it, 0, 240, 0, 0, 240, 240) }
    }

    @Test
    fun cushionAndFarArmrestNeverCoverTheBackrestWhenPanningOrTilting() {
        for (yaw in listOf(-1f, 0f, 1f)) for (lift in listOf(0f, 0.55f, 1f)) {
            val view = CarriageCamera(400f, Offset(yaw, lift), viewWidth = 800f)
            for (x in listOf(90f, 400f, 710f)) {
                val back = render(view, x) { drawBackrest(palette, rear = false) }
                // 近侧扶手正常遮住软包，此处仅比较它之前的层。
                val seat = render(view, x) { drawSeat(palette, rear = false, outerEdge = true) }
                var opaque = 0
                var changed = 0
                for (i in back.indices) {
                    if (back[i] ushr 24 != 255) continue
                    opaque++
                    if (back[i] != seat[i]) changed++
                }
                val frame = "yaw=$yaw lift=$lift x=$x"
                assertTrue(frame, opaque > 100)
                // 允许圆角上多次抗锯齿合成产生少量舍入差。
                assertTrue("$frame: $changed / $opaque", changed < 0.025f * opaque)
            }
        }
    }

    @Test
    fun businessSeatLowersTheBackAndExtendsTheFootrestTogether() {
        val view = CarriageCamera(400f, Offset.Zero)
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        fun seat(recline: Float) = render(view, 400f) {
            drawSeat(business, rear = false, recline = recline)
            drawArmrest(business)
        }
        val upright = seat(0f)
        val reclined = seat(1f)
        assertTrue(upright.occupied(-22, -67))
        assertFalse(reclined.occupied(-22, -67))
        assertFalse(upright.occupied(-47, -38))
        assertTrue(reclined.occupied(-47, -38))
        assertFalse(upright.occupied(34, -18))
        assertTrue(reclined.occupied(34, -18))
    }

    @Test
    fun trayRisesFromTheArmrestBeforeSpanningThePassengersLap() {
        val view = CarriageCamera(400f, Offset.Zero)
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        fun tray(progress: Float, ready: Boolean) = render(view, 400f) {
            val table = BusinessTrayTable(this, business, progress)
            assertTrue(table.ready == ready)
            table.draw()
        }
        assertTrue(tray(0f, ready = false).all { it == 0 })
        val lifting = tray(0.33f, ready = false)
        assertTrue(lifting.occupied(-14, -43))
        assertTrue(lifting.occupied(9, -43))
        assertFalse(lifting.occupied(13, -43))
        assertFalse(lifting.occupied(32, -36))
        val sliding = tray(0.48f, ready = false)
        assertFalse(sliding.occupied(-14, -43))
        assertTrue(sliding.occupied(26, -43))
        val open = tray(1f, ready = true)
        assertFalse(open.occupied(16, -43))
        assertTrue(open.occupied(32, -36))
    }

    @Test
    fun foldedTrayStaysInsideThePassengersRightArmrestUntilItClearsTheSlot() {
        val view = CarriageCamera(400f, Offset(0f, 1f))
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        for (leftward in listOf(false, true)) {
            val side = if (leftward) -1f else 1f
            val tray = render(view, 400f) {
                BusinessTrayTable(this, business, 0.25f, leftward).draw()
            }
            val slot = render(view, 400f) {
                drawArmrest(business, z = side * 20f, leftward = leftward)
            }
            val pixels = tray.indices.filter { tray[it] ushr 24 > 128 }
            assertTrue(pixels.size > 100)
            assertTrue(pixels.all { (it / 240 - 120) * side > 0 })
            assertTrue(pixels.any { slot[it] ushr 24 > 128 })
            assertTrue(pixels.none { it % 240 > 144 })
        }
    }

    @Test
    fun extendedRailAndPivotStayInContactWithTheRightArmrest() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val depth = HsrCoachClass.BUSINESS.seatLanes().first().depthScale
        for (leftward in listOf(false, true)) {
            val side = if (leftward) -1f else 1f
            fun frame(camera: CarriageCamera, progress: Float) = render(camera, 400f, depth) {
                val tray = BusinessTrayTable(this, business, progress, leftward)
                if (!tray.atArmrest) tray.draw()
                drawArmrest(business, z = side * 20f, leftward = leftward, tray = tray)
            }
            // 从侧面检查刚拔出、前推一半和推到头时，仍在槽口上方的板沿下没有透光缝。
            val view = CarriageCamera(400f, Offset.Zero)
            val y = if (leftward) -37 else -34
            for ((phase, start) in listOf(0.36f to -14, 0.435f to -3, 0.51f to 7)) {
                val image = frame(view, phase)
                for (x in start..9) assertTrue("leftward=$leftward phase=$phase x=$x", image.occupied(x, y))
            }
            // 俯视时，翻平前后滑座都要露在槽中，不能随桌面换层而消失。
            val overhead = CarriageCamera(400f, Offset(0f, 1f))
            val center = overhead.point(400f, -38f * overhead.figureScale, NEAR_Z)
            val pin = overhead.point(400f + 8.5f * overhead.figureScale, -35f * overhead.figureScale,
                NEAR_Z + side * TraySlot.CENTER * depth)
            val delta = (pin - center) * 2f
            val index = (120f + delta.y).toInt() * 240 + (120f + delta.x).toInt()
            val empty = frame(overhead, 0f)[index]
            for (phase in listOf(0.51f, 0.57f, 0.58f, 0.67f, 0.82f, 1f)) {
                assertTrue("leftward=$leftward phase=$phase", frame(overhead, phase)[index] != empty)
            }
        }
    }

    @Test
    fun cameraCanSeeOppositeSidesOfTwoBackrestsInTheSameFrame() {
        for (yaw in listOf(-1f, 0f, 1f)) {
            val view = CarriageCamera(400f, Offset(yaw, 1f), viewWidth = 800f)
            render(view, 90f) { assertFalse(backrestFacesViewer()) }
            render(view, 710f) { assertTrue(backrestFacesViewer()) }
        }
        val side = CarriageCamera(400f, Offset.Zero, viewWidth = 800f)
        render(side, 710f) { assertFalse(backrestFacesViewer()) }
    }
}
