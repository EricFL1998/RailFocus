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

    private fun render(camera: CarriageCamera, x: Float, draw: CarriageModel.() -> Unit): IntArray {
        val image = ImageBitmap(240, 240)
        val center = camera.point(x, -38f * camera.figureScale, NEAR_Z)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(240f, 240f)) {
            scale(2f, 2f, Offset.Zero) {
                translate(60f - center.x, 60f - center.y) {
                    model(camera, x, 0f, NEAR_Z, camera.figureScale, depthScale = 1.1f).draw()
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
