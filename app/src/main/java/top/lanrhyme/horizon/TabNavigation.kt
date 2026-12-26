package top.lanrhyme.horizon

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import top.reverienook.revo.ui.*
import kotlin.math.abs

// Use the same visual order as the sidebar. A gesture must never reveal a private
// tab from an ordinary tab or cross a workspace boundary.
internal fun adjacentTab(tabs: List<Tab>, current: Tab, step: Int): Tab? {
    val index = tabs.indexOf(current)
    if (index < 0 || step != -1 && step != 1) return null
    var next = index + step
    while (next in tabs.indices) {
        val candidate = tabs[next]
        if (candidate.privateMode == current.privateMode && candidate.space == current.space) return candidate
        next += step
    }
    return null
}

internal fun swipeStep(offset: Float, threshold: Float) = when {
    offset <= -threshold -> 1
    offset >= threshold -> -1
    else -> 0
}

internal fun useSidebar(widthDp: Float, heightDp: Float) = widthDp >= 700 && heightDp >= 500

internal fun useSidebarAddress(widthDp: Float, heightDp: Float) =
    widthDp > heightDp && useSidebar(widthDp, heightDp)

internal fun hidePhoneControls(dx: Float, dy: Float, threshold: Float): Boolean? =
    if (abs(dy) >= threshold && abs(dy) > abs(dx)) dy < 0f else null

// Observe without consuming Gecko's scroll. This also gives short pages with
// no scroll range a way to expose links behind the floating controls.
internal fun Modifier.observePageSwipe(hidden: MutableState<Boolean>) = pointerInput(hidden) {
    val threshold = 36.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
            if (!change.pressed || change.id != down.id) break
            val distance = change.position - down.position
            if (abs(distance.x) >= threshold && abs(distance.x) > abs(distance.y)) break
            val hide = hidePhoneControls(distance.x, distance.y, threshold) ?: continue
            hidden.value = hide
            break
        }
    }
}

@Stable
internal class TabGesture {
    var offset by mutableFloatStateOf(0f)
    var dragging by mutableStateOf(false)
    var step by mutableIntStateOf(0)

    fun release() {
        dragging = false
        step = 0
    }
}

internal fun Modifier.switchOnSwipe(b: Browser, gesture: TabGesture): Modifier {
    if (!b.look.swipeTabs) return this
    return pointerInput(b, b.tab.id, gesture) {
        val distance = 52.dp.toPx()
        var drag = 0f
        var left = false
        var right = false
        val current = b.tab
        try {
            detectHorizontalDragGestures(
                onDragStart = {
                    drag = 0f
                    left = adjacentTab(b.tabs, current, -1) != null
                    right = adjacentTab(b.tabs, current, 1) != null
                    gesture.dragging = true
                },
                onDragCancel = gesture::release,
                onDragEnd = {
                    val step = swipeStep(drag, distance)
                    if (current === b.tab && b.panel == Panel.None && adjacentTab(b.tabs, current, step) != null)
                        gesture.step = step
                    else gesture.release()
                }
            ) { change, dx ->
                change.consume()
                drag += dx
                val edge = if (drag > 0f) !left else !right
                val limit = if (edge) 8.dp.toPx() else 34.dp.toPx()
                gesture.offset = limit * drag / (abs(drag) + distance)
            }
        } finally {
            gesture.release()
        }
    }
}

private class LastTab(var id: String, var index: Int, var split: Boolean)

// Animate the incoming surface only. Retaining the outgoing GeckoView would keep
// an old private page visible and can attach a session to two displays.
@Composable
internal fun Modifier.tabMotion(b: Browser, gesture: TabGesture, wide: Boolean): Modifier {
    val page = b.tab
    val paired = b.split != null
    val motion = RevoTheme.motion
    val position = b.tabs.indexOf(page)
    val last = remember { LastTab(page.id, position, paired) }
    val direction = remember(page.id) { if (position < last.index) -1 else 1 }
    val enter = remember(page.id) {
        val move = last.id != page.id && !paired && !last.split && !page.fullscreen && motion != RevoMotion.Off
        Animatable(if (move) 0f else 1f)
    }
    SideEffect {
        last.id = page.id
        last.index = position
        last.split = paired
    }
    LaunchedEffect(enter, motion) {
        if (enter.value < 1f) enter.animateTo(1f, motion.timing(if (wide) 185 else 220))
    }
    val exit = remember(gesture) { Animatable(0f) }
    val step = gesture.step
    LaunchedEffect(gesture, step) {
        if (step == 0) {
            exit.snapTo(0f)
            return@LaunchedEffect
        }
        // Finish the drag before detaching Gecko. No snapshots or second web view.
        exit.animateTo(1f, motion.timing(78, leaving = true))
        if (page === b.tab && b.panel == Panel.None && !wide && !paired && !page.fullscreen) {
            adjacentTab(b.tabs, page, step)?.let(b::select)
        }
        gesture.release()
    }
    if (motion == RevoMotion.Off || paired || page.fullscreen) return this
    // Read the continuously changing pointer position only in the layer.
    val pull by animateFloatAsState(if (gesture.dragging) 1f else 0f,
        if (gesture.dragging) snap() else motion.timing(150), label = "tabDrag")
    return graphicsLayer {
        val remaining = 1f - enter.value
        // On tablets the tabs run vertically, while a phone swipe runs horizontally.
        translationY = if (wide) direction * remaining * 16.dp.toPx() else 0f
        translationX = if (wide) 0f else direction * remaining * 36.dp.toPx() +
            gesture.offset * pull - step * exit.value * 28.dp.toPx()
        alpha = (1f - .65f * remaining) * (1f - .95f * exit.value)
    }
}
