package top.lanrhyme.horizon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
internal fun Modifier.siteAction(shape: Shape, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .94f else 1f, RevoTheme.motion.springSnap, label = "shortcut")
    val base = graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).revoHover(shape = shape)
    if (onLongClick == null) return base.clickable(source, LocalIndication.current, onClick = onClick)
    return base.combinedClickable(source, LocalIndication.current, onLongClickLabel = "管理此网站",
        onLongClick = onLongClick, onClick = onClick)
}

@Composable
fun HorizonMark(size: Dp) {
    val shape = RevoSmoothCornerShape(size * .32f)
    Box(Modifier.size(size).clip(shape).background(Brush.verticalGradient(
        listOf(Color(0xff768feb), Color(0xff42558b)))).glassBorder(shape), Alignment.Center) {
        HorizonSymbol(size * .68f, Color.White)
    }
}

@Composable
internal fun HorizonSymbol(size: Dp, ink: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawArc(Brush.verticalGradient(listOf(Color(0xffffc67b), Color(0xffef8459)), .10f*w, .48f*w),
            180f, 180f, true, Offset(.13f*w,.10f*w), Size(.74f*w,.74f*w))
        for (i in 0..2) {
            val x = w * (.035f + .13f*i)
            val y = w * (.59f + i*.136f)
            drawLine(ink.copy(1f-.18f*i), Offset(x,y), Offset(w-x,y), .069f*w, StrokeCap.Round)
        }
    }
}

private val brands = mapOf(
    "github.com" to (R.drawable.site_github to 0xff24292f),
    "bilibili.com" to (R.drawable.site_bilibili to 0xffed5985),
    "zhihu.com" to (R.drawable.site_zhihu to 0xff216df5),
    "wikipedia.org" to (R.drawable.site_wikipedia to 0xff384052),
    "weibo.cn" to (R.drawable.site_sinaweibo to 0xffec5942),
    "weibo.com" to (R.drawable.site_sinaweibo to 0xffec5942),
    "douban.com" to (R.drawable.site_douban to 0xff189f50),
    "youtube.com" to (R.drawable.site_youtube to 0xfff22637),
    "reddit.com" to (R.drawable.site_reddit to 0xffff550e),
    "google.com" to (R.drawable.site_google to 0xff4384ef),
    "baidu.com" to (R.drawable.site_baidu to 0xff3259de),
    "duckduckgo.com" to (R.drawable.site_duckduckgo to 0xffed7647),
    "mozilla.org" to (R.drawable.site_firefox to 0xffff762b),
    "firefox.com" to (R.drawable.site_firefox to 0xffff762b)
)

@Composable
fun SiteMark(url: String, size: Dp, tile: Boolean = false, privateMode: Boolean = false) {
    val color = RevoTheme.colors
    if (privateMode) {
        Icon(Tabler.EyeOff, "隐私标签", Modifier.size(size), tint = color.accent)
        return
    }
    if (url.isBlank()) return HorizonMark(size)
    val host = remember(url) { url.toUri().host.orEmpty().lowercase().removePrefix("www.") }
    val brand = remember(host) { brands.entries.find { host == it.key || host.endsWith("." + it.key) }?.value }
    val ink = brand?.let { Color(it.second) } ?: color.accent
    val onDark = RevoTheme.current.dark && !tile
    val shape = RevoSmoothCornerShape(size * .33f)
    Box(Modifier.size(size).then(if (tile) Modifier.clip(shape).background(Color.White).glassBorder(shape)
        else Modifier), Alignment.Center) {
        if (brand != null) {
            Icon(painterResource(brand.first), null, Modifier.size(if (tile) size * .53f else size * .9f),
                tint = if (onDark) lerp(ink, Color.White, if (ink.luminance() < .1f) .88f else .23f) else ink)
        } else {
            val initial = host.take(1).uppercase().ifBlank { "•" }
            val tint = remember(host, onDark) {
                val hue = Math.floorMod(host.hashCode(), 360).toFloat()
                Color.hsv(hue, if (onDark) .37f else .63f, if (onDark) .98f else .48f)
            }
            Box(Modifier.fillMaxSize().background(tint.copy(.15f), shape), Alignment.Center) {
                Text(initial, color = tint, fontSize = (size.value * .53f).sp, lineHeight = (size.value * .65f).sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}
