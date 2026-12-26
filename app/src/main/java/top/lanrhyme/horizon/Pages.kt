package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
fun SplitPicker(b: Browser) {
    val choices = b.tabs.filter(b::canPair)
    if (choices.isEmpty()) {
        RevoEmptyState("还没有可并排浏览的网页", Modifier.fillMaxWidth(),
            description = "请在同一空间打开另一个网页。普通标签与隐私标签分别配对。",
            action = { RevoButton({ b.newTab(privateMode = b.tab.privateMode) }) { Text("新建标签页") } })
    } else LazyColumn {
        items(choices, key = { it.id }) { page ->
            LinkRow(page.link, { b.pairWith(page) }) { Icon(Tabler.LayoutColumns, null, tint = RevoTheme.colors.accent) }
        }
    }
}

@Composable
fun Pages(b: Browser, wide: Boolean, framed: Boolean, bottomInset: Dp, toolbarHidden: Boolean) {
    val split = b.split?.takeIf { wide && !b.tab.fullscreen }
    val pages = split?.let { listOf(it.first, it.second) } ?: listOf(b.tab)
    val paired = split != null
    val c = RevoTheme.colors
    val shape = RevoTheme.corners.smoothShape(if (paired) 15.dp else 19.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = with(LocalDensity.current) { (maxWidth - 16.dp).toPx().coerceAtLeast(1f) }
        val minFraction = with(LocalDensity.current) { (280.dp.toPx() / width).coerceIn(.27f, .48f) }
        var ratio by remember(split) { mutableFloatStateOf(.5f) }
        val fraction = ratio.coerceIn(minFraction, 1f - minFraction)
        Row(Modifier.fillMaxSize()) {
            pages.forEachIndexed { index, page ->
                if (index == 1) {
                    Box(Modifier.width(16.dp).fillMaxHeight().semantics { contentDescription = "调节分屏宽度" }
                        .draggable(rememberDraggableState { delta ->
                            ratio = (ratio.coerceIn(minFraction, 1f - minFraction) + delta / width)
                                .coerceIn(minFraction, 1f - minFraction)
                        }, Orientation.Horizontal), Alignment.Center) {
                        Box(Modifier.size(4.dp, 44.dp).background(c.icon.copy(.54f), CircleShape))
                    }
                }
                // Keep each GeckoView with its session as focus moves between panes.
                key(page.id) {
                    val current = b.tab === page
                    val focus = if (!paired || current) Modifier else Modifier.pointerInput(page.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            b.select(page)
                        }
                    }
                    Column(Modifier.weight(if (index == 0) fraction else 1f - fraction).fillMaxHeight()
                        .then(focus).then(if (framed || paired) Modifier.clip(shape).background(c.panel)
                            .glassBorder(shape) else Modifier)
                        .then(if (paired && current) Modifier.border(2.dp, c.accent, shape) else Modifier)) {
                        if (paired) {
                            Row(Modifier.fillMaxWidth().height(42.dp).clickable { b.select(page) }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SiteMark(page.url, 18.dp, privateMode = page.privateMode)
                                Text(page.url.toUri().authority.orEmpty(), Modifier.weight(1f), fontSize = 13.sp,
                                    color = if (current) c.accent else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ChromeAction(Tabler.ArrowsDiagonal, "单独显示此页", size = 34.dp) { b.single(page) }
                            }
                        }
                        Box(Modifier.fillMaxSize()) {
                            val session = page.session
                            when {
                                page.url.isBlank() -> Home(b, wide, bottomInset)
                                page.error -> RevoEmptyState("无法加载网页", Modifier.align(Alignment.Center),
                                    description = "请检查网址和网络连接", icon = { Icon(Tabler.CloudOff, null) },
                                    action = { RevoButton({ b.select(page); b.reload() }) { Text("重新加载") } })
                                session != null -> EmbeddedPage(session, overlay = true,
                                    toolbarHeightPx = with(LocalDensity.current) { bottomInset.roundToPx() },
                                    toolbarHidden = toolbarHidden)
                            }
                            if (!page.error && !page.fullscreen && page.url.isNotBlank() && session != null) {
                                PageLoadOverlay(page, session, b.panel == Panel.None)
                            }
                        }
                    }
                }
            }
        }
    }
}
