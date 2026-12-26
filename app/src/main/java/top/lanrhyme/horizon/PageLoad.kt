package top.lanrhyme.horizon

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.mozilla.geckoview.GeckoSession
import top.reverienook.revo.ui.*

@Composable
internal fun PageLoadOverlay(page: Tab, session: GeckoSession, foreground: Boolean) {
    val displayEpoch = (LocalActivity.current as? MainActivity)?.displayEpoch
    key(session, displayEpoch) {
        val motion = RevoTheme.motion
        // Gecko reports a new first paint on reattachment too. Cover the
        // empty TextureView briefly without delaying a frame that's already ready.
        val oldPaint = remember { page.paintCount }
        var timeout by remember { mutableStateOf(false) }
        val attaching = page.paintCount == oldPaint && !timeout
        LaunchedEffect(attaching) {
            if (attaching) {
                delay(64)
                timeout = true
            }
        }
        var reveal by remember { mutableStateOf(false) }
        var expired by remember { mutableStateOf(false) }
        val pending = page.awaitingPaint && !expired
        // Navigations inside a live page keep the last rendered frame.
        LaunchedEffect(pending) {
            if (!pending) return@LaunchedEffect
            delay(185)
            reveal = true
            // Not all documents (e.g. downloads and blank pages) have a contentful paint.
            delay(2800)
            expired = true
        }
        AnimatedVisibility(attaching || pending, enter = EnterTransition.None, exit = fadeOut(motion.timing(95))) {
            Box(Modifier.fillMaxSize().background(RevoTheme.colors.bg)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                Alignment.Center) {
                AnimatedVisibility(reveal, enter = fadeIn(motion.timing(125)), exit = ExitTransition.None) {
                    Column(Modifier.padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        SiteMark(page.url, 48.dp, tile = true, privateMode = page.privateMode)
                        val host = if (page.privateMode) "隐私浏览" else page.url.toUri().host.orEmpty().removePrefix("www.")
                        Text(host, Modifier.padding(vertical = 12.dp), maxLines = 1, fontSize = 14.sp,
                            overflow = TextOverflow.Ellipsis, color = RevoTheme.colors.subText)
                        RevoLoadingDots(animate = foreground)
                    }
                }
            }
        }
        LoadingLine(page)
    }
}

@Composable
private fun LoadingLine(page: Tab) {
    val motion = RevoTheme.motion
    var show by remember { mutableStateOf(false) }
    val fraction = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(page, motion) {
        snapshotFlow { page.loading }.collectLatest { active ->
            if (active) {
                show = false
                fraction.snapTo(0f)
                opacity.snapTo(1f)
                delay(85)
                show = true
                snapshotFlow { page.progress }.collectLatest { percent ->
                    if (percent in 1..99) fraction.animateTo(percent / 100f, motion.timing(160))
                }
            } else if (show) {
                if (fraction.value > 0f) fraction.animateTo(1f, motion.timing(105))
                opacity.animateTo(0f, motion.timing(140, leaving = true))
                show = false
            }
        }
    }
    if (show) {
        RevoLinearProgressIndicator(fraction.value.takeIf { it > 0f },
            Modifier.fillMaxWidth().height(3.dp).graphicsLayer { alpha = opacity.value })
    }
}
