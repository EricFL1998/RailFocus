package com.hsr.railfocus.ui.focus

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hsr.railfocus.ui.theme.LocalReduceMotion

/** Native shared bounds attach to the real source/destination surface, not an overlay replica. */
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
        sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
            boundsTransform = { _, _ -> tween(420) },
            zIndexInOverlay = overlay,
        )
    }
}
