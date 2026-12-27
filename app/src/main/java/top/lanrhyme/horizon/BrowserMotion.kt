package top.lanrhyme.horizon

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import top.reverienook.revo.ui.RevoTheme
import top.reverienook.revo.ui.RevoMotion

// One easing curve for the browser chrome. Never overshoot a viewport or a clipped edge.
private val settle = CubicBezierEasing(.22f, .0f, .08f, 1f)

internal fun <T> RevoMotion.timing(ms: Int, leaving: Boolean = false, delay: Int = 0): FiniteAnimationSpec<T> {
    if (this == RevoMotion.Off) return snap()
    val speed = if (this == RevoMotion.Fast) 2 else 1
    return tween(ms / speed, delay / speed, if (leaving) FastOutLinearInEasing else settle)
}

// Fade through instead of superimposing two sets of labels. Size and clipping
// belong to the outer viewport, not the outgoing content.
@Composable
internal fun <T> SwapContent(
    value: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    content: @Composable (T) -> Unit,
) {
    val motion = RevoTheme.motion
    AnimatedContent(value, modifier, contentAlignment = alignment, transitionSpec = {
        (fadeIn(motion.timing(145, delay = 48)) togetherWith
            fadeOut(motion.timing(70, leaving = true))).using(null)
    }, label = "chromeSwap") { content(it) }
}

// Offset each section once on entry. Keep the transforms on the draw layer so typing,
// clock ticks and page progress never restart the animation or remeasure the grid.
@Composable
internal fun Modifier.homeEntrance(delayMs: Int): Modifier {
    val motion = RevoTheme.motion
    if (motion == RevoMotion.Off) return this
    val amount = remember { Animatable(0f) }
    LaunchedEffect(motion) { amount.animateTo(1f, motion.timing(285, delay = delayMs)) }
    return graphicsLayer {
        val remaining = 1f - amount.value
        alpha = amount.value
        translationY = remaining * 12.dp.toPx()
        scaleX = 1f - .024f * remaining
        scaleY = scaleX
    }
}

internal fun Modifier.libraryMotion(item: LazyItemScope, motion: RevoMotion): Modifier = with(item) {
    if (motion == RevoMotion.Off) this@libraryMotion else this@libraryMotion.animateItem(
        fadeInSpec = motion.timing(160),
        placementSpec = motion.timing(230),
        fadeOutSpec = motion.timing(105, leaving = true)
    )
}
