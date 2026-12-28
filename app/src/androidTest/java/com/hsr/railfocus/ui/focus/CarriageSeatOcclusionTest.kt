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
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.ui.components.SpiritAppearance
import kotlin.math.abs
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
    fun ordinaryTraysStayAttachedToTheBackAheadAndReleaseTheHandForWork() {
        for (coach in listOf(HsrCoachClass.SECOND, HsrCoachClass.FIRST)) {
            val colors = CarriagePalette(lightColorScheme(), coach = coach)
            val depth = coach.seatLanes().last().depthScale
            val body = SpiritAppearance.fromSeed(7).body
            for (tilt in listOf(Offset.Zero, Offset(-1f, 0.8f), Offset(1f, 0.8f))) {
                val camera = CarriageCamera(400f, tilt, viewWidth = 800f, seatBackTrays = true)
                val pitch = coach.landscapePitch.endInclusive / camera.figureScale
                val back = render(camera, 400f, depth) {
                    shifted(pitch / 2f, 0f).drawBackrest(colors, rear = false)
                }
                for (reverse in listOf(false, true)) {
                    fun frame(progress: Float, passenger: Boolean) = render(camera, 400f, depth) {
                        SeatTrayTable(
                            shifted(-pitch / 2f, 0f), colors, progress, reverse,
                            body = if (passenger) body else null, seatBackPitch = pitch,
                        ).draw()
                    }
                    for (step in 0..20) {
                        val tray = frame(step / 20f, false)
                        assertTrue("$coach $tilt $reverse step=$step", tray.indices.any {
                            tray[it] ushr 24 > 128 && back[it] ushr 24 > 128
                        })
                    }
                    assertFalse(frame(0.5f, false).contentEquals(frame(0.5f, true)))
                    assertTrue(frame(1f, false).contentEquals(frame(1f, true)))
                }
            }
        }
    }

    @Test
    fun returnTrainTrayCoversKneesWhenLookingDown() {
        val camera = CarriageCamera(400f, Offset(0f, 1f), seatBackTrays = true)
        val body = SpiritAppearance.fromSeed(7).body
        for (coach in listOf(HsrCoachClass.SECOND, HsrCoachClass.FIRST)) {
            val colors = CarriagePalette(lightColorScheme(), coach = coach)
            fun frame(reference: Boolean) = render(camera, 400f, coach.seatLanes().last().depthScale) {
                val tray = SeatTrayTable(
                    this, colors, 1f, leftward = true, body = body,
                    seatBackPitch = coach.landscapePitch.start / camera.figureScale,
                )
                if (!reference) tray.drawAtMount()
                block(16f, -26f, 25f, -12f, -5f, 5f, colors.seatBase, 1f)
                if (reference) tray.draw() else tray.drawAboveLegs()
            }
            assertTrue(coach.name, frame(true).contentEquals(frame(false)))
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
            val table = SeatTrayTable(this, business, progress)
            assertTrue(table.ready == ready)
            table.draw()
        }
        assertTrue(tray(0f, ready = false).all { it == 0 })
        val lifting = tray(0.32f, ready = false)
        assertTrue(lifting.occupied(-3, -48))
        assertTrue(lifting.occupied(5, -48))
        assertFalse(lifting.occupied(14, -48))
        assertFalse(lifting.occupied(32, -33))
        val upright = tray(0.49f, ready = false)
        assertFalse(upright.occupied(-14, -43))
        assertTrue(upright.occupied(26, -43))
        val open = tray(1f, ready = true)
        assertFalse(open.occupied(16, -43))
        assertTrue(open.occupied(32, -33))
    }

    @Test
    fun flatTrayAndArmrestFormOneContinuousSurfaceInBothDirections() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val depth = HsrCoachClass.BUSINESS.seatLanes().first().depthScale
        val view = CarriageCamera(400f, Offset.Zero)
        val center = view.point(400f, -38f, NEAR_Z)
        for (leftward in listOf(false, true)) {
            val side = if (leftward) -1f else 1f
            for (progress in listOf(0.65f, 0.75f, TRAY_UNFOLDED, 1f)) {
                // 只画右扶手，不能依靠人物层补画板面或遮住轴套的缝隙。
                val pixels = render(view, 400f, depth) {
                    val tray = SeatTrayTable(this, business, progress, leftward)
                    drawArmrest(business, z = side * 20f, leftward = leftward, tray = tray)
                }
                for (x in -8..32) {
                    val point = view.point(400f + x, TraySlot.PIN_Y, NEAR_Z + side * TraySlot.CENTER * depth)
                    val delta = (point - center) * 2f
                    val index = (120f + delta.y).toInt() * 240 + (120f + delta.x).toInt()
                    assertTrue("leftward=$leftward progress=$progress x=$x", pixels[index] ushr 24 > 128)
                }
                if (progress >= TRAY_UNFOLDED) assertFalse(pixels.occupied(26, -38))
            }
        }
    }

    @Test
    fun theTrayDoesNotAddASecondRightArmWhileWritingOrTyping() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val body = SpiritAppearance.fromSeed(1).body
        val view = CarriageCamera(400f, Offset(0f, 1f))
        for (leftward in listOf(false, true)) {
            fun frame(person: Boolean, laptop: Boolean, packed: Float) = render(view, 400f, 1.4f) {
                SeatTrayTable(
                    this, business, 1f, leftward, if (person) body else null, packed, laptop,
                ).draw()
            }
            val bare = frame(false, false, 0f)
            assertTrue(bare.contentEquals(frame(true, true, 0f)))
            assertTrue(bare.contentEquals(frame(true, false, 0f)))
            assertTrue(bare.contentEquals(frame(true, false, TOOLS_STOWED - 0.01f)))
            assertFalse(bare.contentEquals(frame(true, false, 1f)))
        }
    }

    @Test
    fun armStaysBehindTheRisingTrayAndClearsTheHingeAsItLowers() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val body = SpiritAppearance.fromSeed(1).body
        val view = CarriageCamera(400f, Offset.Zero)
        val depth = HsrCoachClass.BUSINESS.seatLanes().first().depthScale
        fun frame(progress: Float, withHand: Boolean) = render(view, 400f, depth) {
            SeatTrayTable(this, business, progress, body = if (withHand) body else null).draw()
        }
        // 侧视时手从靠乘客的一面提板，不能透过不透明的面板和轴套。
        for (step in 20..48 step 2) {
            val panel = frame(step / 100f, false)
            val held = frame(step / 100f, true)
            // 抗锯齿边缘多次混色后，透明度可能舍入至 255，保留两个色阶的舍入余量。
            var maxDifference = -1
            for (i in panel.indices) {
                if (panel[i] ushr 24 != 255) continue
                for (shift in 0..16 step 8) {
                    val a = (panel[i] ushr shift) and 255
                    val b = (held[i] ushr shift) and 255
                    maxDifference = maxOf(maxDifference, abs(a - b))
                }
            }
            assertTrue("swing=$step difference=$maxDifference", maxDifference in 0..2)
        }
        // 放平时手应沿上沿移动，纵轴的整条外边都应露在手腕下方。
        val center = view.point(400f, -38f, NEAR_Z)
        for (step in 49..67) {
            val panel = frame(step / 100f, false)
            val held = frame(step / 100f, true)
            for (x in 9..22) {
                val rail = view.point(400f + x, TraySlot.TOP + 0.6f, NEAR_Z + TraySlot.CENTER * depth)
                val delta = (rail - center) * 2f
                val index = (120f + delta.y).toInt() * 240 + (120f + delta.x).toInt()
                assertTrue("lower=$step x=$x", panel[index] ushr 24 > 128 && panel[index] == held[index])
            }
        }
    }

    @Test
    fun lookingDownKeepsTheFarSideOfTheDeskVisibleAndBehindThePassenger() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val depth = HsrCoachClass.BUSINESS.seatLanes().first().depthScale
        val view = CarriageCamera(400f, Offset(0f, 1f))
        fun CarriageModel.paper() = block(12f, -36f, 31f, -34f, -9f, 1f, business.seatShell, 0.4f)
        fun CarriageModel.foreground() = block(5f, -52f, 20f, -40f, -7f, 3f, business.seatBase, 1f)
        val expected = render(view, 400f, depth) {
            SeatTrayTable(this, business, 1f).draw()
            paper()
            foreground()
        }
        val actual = render(view, 400f, depth) {
            val tray = SeatTrayTable(this, business, 1f)
            tray.onTable { paper() }
            tray.inFrontOfItems { foreground() }
            tray.draw()
        }
        // clipPath 会对抗锯齿边缘取整。逐像素比较透明度和预乘颜色，保留两个色阶的舍入余量。
        fun channel(pixel: Int, shift: Int) = ((pixel ushr shift) and 255) * (pixel ushr 24) / 255
        var maxDifference = 0
        for (i in expected.indices) {
            val a = expected[i]
            val b = actual[i]
            if (a == b) continue
            maxDifference = maxOf(maxDifference, abs((a ushr 24) - (b ushr 24)))
            for (shift in 0..16 step 8) {
                maxDifference = maxOf(maxDifference, abs(channel(a, shift) - channel(b, shift)))
            }
        }
        assertTrue("Maximum channel difference was $maxDifference", maxDifference <= 2)
    }

    @Test
    fun nearArmrestHidesClosedLaptopAsItLowersToTheLap() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val view = CarriageCamera(400f, Offset.Zero)
        val body = SpiritAppearance.fromSeed(1).body
        fun frame(laptopBottom: Float?) = render(view, 400f) {
            val tray = SeatTrayTable(this, business, TRAY_UNFOLDED)
            if (laptopBottom != null) tray.onTable {
                shifted(-22f, laptopBottom - 27.3f).drawActivity(PassengerActivity.WORK, body, 0L, open = 0f)
            }
            drawArmrest(business, tray = tray)
        }
        val empty = frame(null)
        assertFalse(frame(TraySlot.TOP).contentEquals(empty))
        assertTrue(frame(-23f).contentEquals(empty))
    }

    @Test
    fun foldedTrayStaysInsideThePassengersRightArmrestUntilItClearsTheSlot() {
        val view = CarriageCamera(400f, Offset(0f, 1f))
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        for (leftward in listOf(false, true)) {
            val side = if (leftward) -1f else 1f
            val tray = render(view, 400f) {
                SeatTrayTable(this, business, 0.29f, leftward).draw()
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
    fun movingTrayTouchesTheSameFixedPinThroughoutTheSwingAndFold() {
        val business = CarriagePalette(lightColorScheme(), coach = HsrCoachClass.BUSINESS)
        val depth = HsrCoachClass.BUSINESS.seatLanes().first().depthScale
        for (leftward in listOf(false, true)) {
            for (angle in listOf(Offset.Zero, Offset(-0.7f, 0.6f), Offset(0.7f, 1f))) {
                val view = CarriageCamera(400f, angle)
                // 分开画静止轴耳和运动部件，防止扶手或乘客的颜色掩盖连接处的空隙。
                val mount = render(view, 400f, depth) {
                    (if (leftward) reversedDepth() else this).drawTrayMount(business)
                }
                val pin = mount.indices.filter { mount[it] ushr 24 > 128 }
                for (step in 4..25) {
                    val tray = render(view, 400f, depth) {
                        SeatTrayTable(this, business, step / 25f, leftward).draw()
                    }
                    assertTrue("leftward=$leftward angle=$angle step=$step", pin.any { tray[it] ushr 24 > 128 })
                }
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
