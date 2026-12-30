package com.hsr.railfocus.ui.focus

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.addRailOutline

internal const val HeroSurfaceMillis = 420
internal const val HeroContentDelayMillis = 230
internal const val HeroContentMillis = 150

/**
 * One actual native surface is drawn by the shared-element overlay, not two translucent
 * sharedBounds renderings. The destination keeps its real Material/paper backing opaque.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.journeyHeroBounds(
    scope: SharedTransitionScope?,
    visibility: AnimatedVisibilityScope?,
    key: String,
    overlay: Float = 0f,
): Modifier {
    if (scope == null || visibility == null || LocalReduceMotion.current) return this
    return with(scope) {
        sharedElement(
            rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            boundsTransform = { _, _ -> tween(HeroSurfaceMillis, easing = FastOutSlowInEasing) },
            zIndexInOverlay = overlay,
        )
    }
}

/** Shape and pigment follow the real shared surface; content lands after its bulk has moved. */
@Composable
internal fun heroSurfaceProgress(visibility: AnimatedVisibilityScope?): Float {
    if (visibility == null || LocalReduceMotion.current) return 1f
    return visibility.transition.animateFloat(
        transitionSpec = { tween(HeroSurfaceMillis, easing = FastOutSlowInEasing) },
        label = "hero-material-progress",
    ) { if (it == EnterExitState.PreEnter) 0f else 1f }.value
}

/** This only fades surface CONTENT, never the real outer background or physical paper. */
@Composable
internal fun heroContentOpacity(visibility: AnimatedVisibilityScope?): Float {
    if (visibility == null || LocalReduceMotion.current) return 1f
    return visibility.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) tween(HeroContentMillis, delayMillis = HeroContentDelayMillis)
            else tween(70)
        },
        label = "hero-staged-content",
    ) { if (it == EnterExitState.Visible) 1f else 0f }.value
}

internal class HeroBoardingShape(private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = progress.coerceIn(0f, 1f)
        if (p >= 0.999f) return RailSmoothShape(36.dp, topOnly = true).createOutline(size, layoutDirection, density)
        if (p <= 0.001f) return RailSmoothShape(30.dp).createOutline(size, layoutDirection, density)
        val topPx = with(density) { (30f + 6f * p).dp.toPx() }
        val bottomPx = with(density) { (30f * (1f - p)).dp.toPx() }
        val top = minOf(topPx, size.width / 2f, size.height / 2f)
        val bottom = minOf(bottomPx, size.width / 2f, size.height / 2f)
        return Outline.Generic(Path().apply {
            addRailOutline(Rect(0f, 0f, size.width, size.height), top, top, bottom, bottom)
        })
    }
}
