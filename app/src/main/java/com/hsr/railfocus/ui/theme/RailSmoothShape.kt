package com.hsr.railfocus.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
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

        // Split each quarter at 45°. As space permits, move both controls onto the
        // straight edge so the curve joins it with zero curvature, without changing r.
        val extra = minOf(limit - r, r * 0.4f)
        val reach = r + extra
        val diagonal = r * 0.29289322f // 1 - cos(45°)
        val tangent = r * 0.7347835f + extra * 0.54f
        val inset = (r - extra / 0.4f).coerceAtLeast(0f) * 0.10535684f
        val handle = 2 * diagonal - inset
        val w = size.width
        val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(reach, 0f)
            lineTo(w - reach, 0f)
            cubicTo(w - tangent, 0f, w - handle, inset, w - diagonal, diagonal)
            cubicTo(w - inset, handle, w, tangent, w, reach)
            if (topOnly) {
                lineTo(w, h)
                lineTo(0f, h)
            } else {
                lineTo(w, h - reach)
                cubicTo(w, h - tangent, w - inset, h - handle, w - diagonal, h - diagonal)
                cubicTo(w - handle, h - inset, w - tangent, h, w - reach, h)
                lineTo(reach, h)
                cubicTo(tangent, h, handle, h - inset, diagonal, h - diagonal)
                cubicTo(inset, h - handle, 0f, h - tangent, 0f, h - reach)
            }
            lineTo(0f, reach)
            cubicTo(0f, tangent, inset, handle, diagonal, diagonal)
            cubicTo(handle, inset, tangent, 0f, reach, 0f)
            close()
        })
    }
}
