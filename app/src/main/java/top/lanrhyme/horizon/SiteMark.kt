package top.lanrhyme.horizon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun HorizonMark(size: Dp) {
    val shape = RevoSmoothCornerShape(size * .32f)
    Canvas(Modifier.size(size).clip(shape).background(Brush.verticalGradient(
        listOf(Color(0xff768feb), Color(0xff42558b)))).glassBorder(shape)) {
        val w = this.size.width
        drawArc(Color(0xffffdfaa), 180f, 180f, true, Offset(.247f*w,.238f*w), Size(.506f*w,.506f*w))
        for (i in 0..2) {
            val x = w * (.16f + .083f*i)
            val y = w * (.56f + i*.096f)
            drawLine(Color.White.copy(1f-.18f*i), Offset(x,y), Offset(w-x,y), .048f*w, StrokeCap.Round)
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
        Icon(Icons.Rounded.VisibilityOff, "隐私标签", Modifier.size(size), tint = color.accent)
        return
    }
    if (url.isBlank()) return HorizonMark(size)
    val host = url.toUri().host.orEmpty().lowercase().removePrefix("www.")
    val brand = brands.entries.find { host == it.key || host.endsWith("." + it.key) }?.value
    val ink = brand?.let { Color(it.second) } ?: color.accent
    val onDark = RevoTheme.current.dark && !tile
    val shape = RevoSmoothCornerShape(size * .33f)
    Box(Modifier.size(size).then(if (tile) Modifier.clip(shape).background(Color.White.copy(.94f)).glassBorder(shape)
        else Modifier), Alignment.Center) {
        if (brand != null) {
            Icon(painterResource(brand.first), null, Modifier.size(if (tile) size * .53f else size * .9f),
                tint = if (onDark) lerp(ink, Color.White, if (ink.luminance() < .1f) .88f else .23f) else ink)
        } else {
            val initial = host.take(1).uppercase().ifBlank { "•" }
            val tint = if (tile) Color(0xff4e66a0) else ink
            Box(Modifier.fillMaxSize().background(tint.copy(.15f), shape), Alignment.Center) {
                Text(initial, color = tint, fontSize = (size.value * .53f).sp, lineHeight = (size.value * .65f).sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}
