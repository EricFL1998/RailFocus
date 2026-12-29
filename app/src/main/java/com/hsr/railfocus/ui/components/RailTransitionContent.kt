package com.hsr.railfocus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.unit.Constraints
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.first

private const val CompositionBudgetNanos = 5_000_000L
private const val PreparationBudgetNanos = 2_500_000L

/**
 * 展开时先确定容器的最终尺寸，再利用轮廓尚未展开的几帧分批组合正文。
 * 面板占满可用空间，滚动区域内的后续内容按自身高度排版。子树只挂载一次。
 */
@Composable
internal fun RailTransitionContent(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prepareWhen: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val state = remember { SubcomposeLayoutState() }
    var ready by remember { mutableStateOf(!enabled || (reduced && prepareWhen == null)) }
    val latest by rememberUpdatedState(content)
    val canPrepare by rememberUpdatedState(prepareWhen)
    val viewport = remember { OpeningViewport() }
    // 准备和测量使用同一个内容实例；准备期间收到的新数据也交给这棵子树。
    val body: @Composable () -> Unit = remember {
        { Box(Modifier.fillMaxSize()) { latest() } }
    }

    SubcomposeLayout(state, modifier.fillMaxSize()) { constraints ->
        if (!ready) viewport.constraints = constraints
        val child = if (ready) subcompose(Unit, body).single().measure(constraints) else null
        layout(constraints.maxWidth, child?.height ?: constraints.minHeight) { child?.place(0, 0) }
    }

    LaunchedEffect(state) {
        if (ready) return@LaunchedEffect
        // 仅在隐藏排版期间让出手势和其它转场。面板一旦打开，直接接着已有进度工作。
        suspend fun awaitFrame() {
            withFrameNanos { }
            if (canPrepare?.invoke() == false) {
                snapshotFlow { canPrepare?.invoke() != false }.first { it }
            }
        }
        val pending = state.createPausedPrecomposition(Unit, body)
        var applied: SubcomposeLayoutState.PrecomposedSlotHandle? = null
        try {
            var frames = 0
            while (!pending.isComplete) {
                awaitFrame()
                // 未展示的抽屉没有赶工期限。点击后接着上次进度组合，最多再让出四帧。
                if (canPrepare == null) frames++
                val budget = if (canPrepare != null) PreparationBudgetNanos else CompositionBudgetNanos
                val deadline = System.nanoTime() + budget
                if (pending.resume { frames < 5 && System.nanoTime() >= deadline }) break
            }
            // 完成后立即应用。跨帧时状态可能变化，让刚完成的预组合重新失效。
            val beforeApply = System.nanoTime()
            applied = pending.apply()
            // 仅提前测量尺寸确定的面板。若首次挂载输入框等控件较慢，就把测量留到下一帧。
            if (viewport.isFixed && applied.placeablesCount == 1) {
                if (canPrepare != null || System.nanoTime() - beforeApply >= CompositionBudgetNanos) awaitFrame()
                if (viewport.isFixed) applied.premeasure(0, viewport.constraints)
            }
            ready = true
        } finally {
            if (!ready) {
                if (applied == null) pending.cancel() else applied.dispose()
            }
        }
    }
}

private class OpeningViewport {
    var constraints: Constraints = Constraints()
    val isFixed get() = constraints.hasFixedWidth && constraints.hasFixedHeight
}

/** LazyColumn 在测量时才组合每行。只分摊最初几帧的工作，滚动和增删始终使用完整列表。 */
@Composable
internal fun <T> rememberOpeningItems(
    items: List<T>,
    batchSize: Int,
    enabled: Boolean = true,
    initialCount: Int = 0,
): List<T> {
    var count by rememberSaveable { mutableIntStateOf(initialCount) }
    val stagger = enabled && !LocalReduceMotion.current
    LaunchedEffect(stagger) {
        if (stagger) {
            while (count < minOf(items.size, 4 * batchSize)) {
                withFrameNanos { }
                count += batchSize
            }
        }
        count = Int.MAX_VALUE
    }
    return if (stagger && count < items.size) items.subList(0, count) else items
}
