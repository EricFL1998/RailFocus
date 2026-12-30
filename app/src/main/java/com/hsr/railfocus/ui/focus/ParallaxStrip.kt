package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.floor

internal fun SceneryDepth.offset(phase: Float, anchor: Float, tiltX: Float, travel: Float): Float =
    phase * SCENERY_WIDTH * speed - anchor + tiltX * turn - travel * pan

/** 同一地貌的两个画稿交替铺开。每次从绝对坐标取样，经过一块画布时无需重置视差。 */
private fun DrawScope.repeatArtwork(tiles: List<GraphicsLayer>, start: Float, width: Float) {
    var index = floor(start / SCENERY_WIDTH).toInt()
    var x = index * SCENERY_WIDTH - start
    while (x < width) {
        translate(left = x) { drawLayer(tiles[index.mod(tiles.size)]) }
        index++
        x += SCENERY_WIDTH
    }
}

/**
 * 山脊和近处地面独立移动，遮罩的边界始终取中景里程。只有两种地貌交接的区域
 * 才需要局部离屏混合。普通路段只平移记录好的矢量绘制指令。
 */
@Composable
internal fun ParallaxStrip(
    track: WindowTrack,
    sky: WindowScenery,
    cabin: CarriageLayout,
    anchor: Float,
    tilt: () -> Offset,
    travel: () -> Float,
    scroll: () -> Float,
    depth: SceneryDepth,
) {
    Box(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
        val tiles = track.landscapes.associateWith { scene ->
            List(2) { index ->
                obtainGraphicsLayer().apply {
                    record(this@drawWithCache, this@drawWithCache.layoutDirection,
                        IntSize(SCENERY_WIDTH.toInt() + 1, CABIN_HEIGHT.toInt())) {
                        drawLandscapeTile(scene, sky, depth, landmark = index == 0)
                    }
                }
            }
        }
        val paint = Paint()
        // Brush 默认取整节车厢的画布宽度，clipRect 不会改变它。长短过渡段各自限定渐变终点。
        val fades = mutableMapOf<Float, Pair<Brush, Brush>>()
        onDrawBehind {
            val phase = scroll()
            val look = tilt()
            val pan = travel()
            val boundary = SceneryDepth.MIDDLE.offset(phase, anchor, look.x, pan)
            val motion = depth.offset(phase, anchor, look.x, pan)
            val visible = track.strip.visibleIndices(boundary, boundary + cabin.width)
            scale(size.width / cabin.width, size.height / CABIN_HEIGHT, Offset.Zero) {
                for (i in visible) {
                    val piece = track.strip[i]
                    val x = piece.x - boundary
                    translate(x, -look.y * depth.turn * 0.3f) {
                        val bounds = Rect(0f, 0f, piece.width, WINDOW_BOTTOM + 8f)
                        clipRect(0f, 0f, bounds.right, bounds.bottom) {
                            val start = motion + x
                            if (piece.from == piece.to) {
                                repeatArtwork(tiles.getValue(piece.from), start, piece.width)
                            } else {
                                // 每一侧都沿用相邻路段的取样相位，避免在接缝处闪现下一幅画。
                                fun side(pattern: List<GraphicsLayer>, mask: Brush) {
                                    drawContext.canvas.withSaveLayer(bounds, paint) {
                                        repeatArtwork(pattern, start, piece.width)
                                        drawRect(mask, size = bounds.size, blendMode = BlendMode.DstIn)
                                    }
                                }
                                val (fadeOut, fadeIn) = fades.getOrPut(piece.width) {
                                    Brush.horizontalGradient(
                                        0.16f to Color.Black, 0.67f to Color.Transparent, endX = piece.width,
                                    ) to Brush.horizontalGradient(
                                        0.33f to Color.Transparent, 0.84f to Color.Black, endX = piece.width,
                                    )
                                }
                                side(tiles.getValue(piece.from), fadeOut)
                                side(tiles.getValue(piece.to), fadeIn)
                            }
                        }
                    }
                }
            }
        }
    })
}
