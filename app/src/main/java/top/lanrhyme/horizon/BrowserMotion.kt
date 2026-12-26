package top.lanrhyme.horizon

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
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
