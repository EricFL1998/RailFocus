package com.hsr.railfocus.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/** Smooth shoulders on roomy surfaces, with a continuous return to a capsule on short controls. */
@Immutable
data class RailSmoothShape(val radius: Dp, val topOnly: Boolean = false) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val limit = minOf(size.width / 2, if (topOnly) size.height else size.height / 2)
        val r = minOf(with(density) { radius.toPx() }, limit)
        if (r <= 0f) return Outline.Rectangle(size.toRect())
        if (r == limit && !topOnly) {
            return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(r)))
        }

        val bottom = if (topOnly) 0f else r
        return Outline.Generic(Path().apply {
            addRailOutline(size.toRect(), r, r, bottom, bottom)
        })
    }
}

/**
 * The moving outline and resting surface use the same two cubics per corner.
 * Zero smoothing gives a circular corner like the one on a Material button.
 */
internal fun Path.addRailOutline(
    bounds: Rect,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float,
    smoothing: Float = 1f,
) {
    val (left, top, right, bottom) = bounds
    val radius = maxOf(maxOf(topLeft, topRight), maxOf(bottomRight, bottomLeft))
    val topOnly = bottomLeft == 0f && bottomRight == 0f
    val limit = minOf(bounds.width / 2, if (topOnly) bounds.height else bounds.height / 2)
    // Normalise the curve once, then scale it to each radius. Keep the shoulders
    // inside the available space while the container is still button-height.
    val extra = if (radius > 0f) minOf((limit - radius) / radius, 0.4f * smoothing).coerceAtLeast(0f) else 0f
    moveTo(left + topLeft * (1f + extra), top)
    railCorner(topRight, extra) { reach, tangent, handle, inset, diagonal ->
        lineTo(right - reach, top)
        cubicTo(right - tangent, top, right - handle, top + inset, right - diagonal, top + diagonal)
        cubicTo(right - inset, top + handle, right, top + tangent, right, top + reach)
    }
    if (topOnly) {
        lineTo(right, bottom)
        lineTo(left, bottom)
    } else {
        railCorner(bottomRight, extra) { reach, tangent, handle, inset, diagonal ->
            lineTo(right, bottom - reach)
            cubicTo(right, bottom - tangent, right - inset, bottom - handle, right - diagonal, bottom - diagonal)
            cubicTo(right - handle, bottom - inset, right - tangent, bottom, right - reach, bottom)
        }
        railCorner(bottomLeft, extra) { reach, tangent, handle, inset, diagonal ->
            lineTo(left + reach, bottom)
            cubicTo(left + tangent, bottom, left + handle, bottom - inset, left + diagonal, bottom - diagonal)
            cubicTo(left + inset, bottom - handle, left, bottom - tangent, left, bottom - reach)
        }
    }
    railCorner(topLeft, extra) { reach, tangent, handle, inset, diagonal ->
        lineTo(left, top + reach)
        cubicTo(left, top + tangent, left + inset, top + handle, left + diagonal, top + diagonal)
        cubicTo(left + handle, top + inset, left + tangent, top, left + reach, top)
    }
    close()
}

private inline fun railCorner(
    radius: Float,
    extra: Float,
    draw: (Float, Float, Float, Float, Float) -> Unit,
) {
    val diagonal = radius * 0.29289322f // 1 - cos(45°)
    val tangent = radius * (0.7347835f + extra * 0.54f)
    val inset = radius * (1f - extra / 0.4f) * 0.10535684f
    draw(radius * (1f + extra), tangent, 2 * diagonal - inset, inset, diagonal)
}
