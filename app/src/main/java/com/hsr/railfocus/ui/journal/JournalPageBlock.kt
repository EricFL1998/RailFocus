package com.hsr.railfocus.ui.journal

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.drawLeather

// 纸面和书芯共用同一条装订线。书芯的厚度在书脊处逐渐收至零。
internal fun sheetInsets(unit: Dp) = PaddingValues(
    start = unit * 0.012f, end = unit * 0.029f, bottom = unit * 0.032f,
)

// The real page geometry stays in place; it is a digital sheet, not a
// stack of leather, fabric, and physical paper edges.
internal fun Modifier.journalPageBlock(
    unit: Dp,
    shape: Shape,
    leather: ImageBitmap,
    ribbonDrop: Dp,
    progress: State<Float>?,
) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawBehind { drawOutline(outline, Color(0xFFE6ECE8)) }
}
