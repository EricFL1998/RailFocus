package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import com.hsr.railfocus.domain.model.WindowLandscape.TUNNEL
import kotlin.math.floor

/** 整段风景固定在沿线坐标中。每跨过一块画布才更新可见列表，其余帧只平移已绘制的图层。 */
@Composable
internal fun WindowStrip(
    pieces: List<WindowPiece>,
    sky: WindowScenery,
    cabin: CarriageLayout,
    anchor: Float,
    tilt: () -> Offset,
    travel: () -> Float,
    scroll: () -> Float,
    depth: SceneryDepth? = null,
) {
    if (pieces.isEmpty()) return
    val speed = depth?.speed ?: PORTAL_SPEED
    val offset by rememberUpdatedState {
        scroll() * SCENERY_WIDTH * speed - anchor +
            (tilt().x * 12f - travel() * 0.28f) / speed
    }
    val page by remember { derivedStateOf { floor(offset() / SCENERY_WIDTH).toInt() } }
    val visible = remember(pieces, page, cabin.width) {
        val start = page * SCENERY_WIDTH
        val end = start + SCENERY_WIDTH + cabin.width
        val i = pieces.binarySearch { it.x.compareTo(start) }
        var first = if (i >= 0) i else (-i - 2).coerceAtLeast(0)
        if (pieces[first].x + pieces[first].width <= start) first++
        var last = first
        while (last < pieces.size && pieces[last].x < end) last++
        pieces.subList(first, last)
    }
    if (visible.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = maxWidth / cabin.width
        for (piece in visible) {
            key(piece) {
                Canvas(
                    Modifier.fillMaxHeight().width(unit * (piece.width + 1f)).graphicsLayer {
                        translationX = unit.toPx() * (piece.x - offset())
                        translationY = -tilt().y * unit.toPx() * (7f / speed)
                    },
                ) {
                    scale(unit.toPx(), unit.toPx(), Offset.Zero) {
                        drawPiece(piece, sky, depth ?: SceneryDepth.NEAR)
                    }
                }
            }
        }
    }
    if (depth == null) {
        // 反光相对车窗静止，洞口经过哪扇窗，就只在那一部分玻璃上映出车内灯。
        CarriageCanvas(cabin) {
            val left = offset()
            for (piece in visible) {
                val start = piece.x - left
                val x1 = start + if (piece.from == TUNNEL) 0f else PORTAL_FOOT
                val x2 = start + piece.width - if (piece.to == TUNNEL) 0f else PORTAL_FOOT
                if (x2 > 0f && x1 < cabin.width) {
                    clipRect(x1, WINDOW_TOP, x2, WINDOW_BOTTOM) { drawTunnelReflection(cabin) }
                }
            }
        }
    }
}

private fun DrawScope.drawPiece(piece: WindowPiece, sky: WindowScenery, depth: SceneryDepth) {
    when {
        piece.from == piece.to -> scale(piece.width / SCENERY_WIDTH, 1f, Offset.Zero) {
            drawLandscapeTile(piece.from, sky, depth, piece.landmark)
        }
        piece.to == TUNNEL -> drawTunnelPortal(piece.from, sky)
        piece.from == TUNNEL -> scale(-1f, 1f, Offset(PORTAL_WIDTH / 2f, 0f)) {
            drawTunnelPortal(piece.to, sky)
        }
        else -> scale(piece.width / JUNCTION_WIDTH, 1f, Offset.Zero) {
            drawLandscapeJunction(piece.from, piece.to, sky, depth)
        }
    }
}
