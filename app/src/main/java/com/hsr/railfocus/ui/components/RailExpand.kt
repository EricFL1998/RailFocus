package com.hsr.railfocus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion

/** 让新增的表单项从上方展开，收起时平稳归零。 */
@Composable
internal fun RailExpand(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val reduced = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) EnterTransition.None else {
            expandVertically(spring(dampingRatio = 0.76f, stiffness = 460f), expandFrom = Alignment.Top) +
                fadeIn(tween(Motion.Fast))
        },
        exit = if (reduced) ExitTransition.None else {
            shrinkVertically(spring(dampingRatio = 1f, stiffness = 500f), shrinkTowards = Alignment.Top) +
                fadeOut(tween(Motion.Instant))
        },
        content = content,
    )
}
