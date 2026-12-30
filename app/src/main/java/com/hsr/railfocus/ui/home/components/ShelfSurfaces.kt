package com.hsr.railfocus.ui.home.components

import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.ui.components.LocalTicketLeather
import com.hsr.railfocus.ui.components.preloadLeatherNormalBitmap
import com.hsr.railfocus.ui.components.prepareTicketLeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MaxSurfacePixels = 2_000_000 // 两张 ARGB_8888 底图合计不超过 8 MB。

internal class RestingMetal(val style: MetalCardStyle, val image: ImageBitmap)
internal val LocalRestingMetal = staticCompositionLocalOf<RestingMetal?> { null }

/** 只在首页存放无文字的底纹。尺寸改变、尚未就绪或超出预算时，面板直接使用实时绘制。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WithShelfSurfaces(tier: MembershipTier, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val width = with(density) {
        minOf(windowWidth, BottomSheetDefaults.SheetMaxWidth.roundToPx()) - 2 * PocketSideInset.roundToPx()
    }
    val cardHeight = (width / CardAspectRatio).roundToInt()
    val frontHeight = with(density) { ticketFrontHeight().roundToPx() }
    var metal by remember(density, width, tier) { mutableStateOf<RestingMetal?>(null) }
    var leather by remember(density, width, frontHeight) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(context, density, width, frontHeight, tier) {
        withContext(Dispatchers.Default) {
            preloadBrushedMetal()
            preloadLeatherNormalBitmap(context)
            if (width <= 0 || cardHeight <= 0 || frontHeight <= 0 ||
                width.toLong() * (cardHeight + frontHeight) > MaxSurfacePixels
            ) return@withContext
            if (metal == null) {
                val style = metalCardStyleFor(tier)
                val size = Size(width.toFloat(), cardHeight.toFloat())
                metal = RestingMetal(style, rasterize(density, size, density.prepareRestingMetal(size, style)))
            }
            if (leather == null) {
                val size = Size(width.toFloat(), frontHeight.toFloat())
                leather = rasterize(density, size, density.prepareTicketLeather(context, size))
            }
        }
    }
    CompositionLocalProvider(LocalRestingMetal provides metal, LocalTicketLeather provides leather, content = content)
}

private fun rasterize(density: Density, size: Size, render: DrawScope.() -> Unit): ImageBitmap {
    val image = ImageBitmap(size.width.toInt(), size.height.toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size, render)
    image.prepareToDraw()
    return image
}
