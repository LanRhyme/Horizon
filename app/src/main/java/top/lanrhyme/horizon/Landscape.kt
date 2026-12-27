package top.lanrhyme.horizon

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import top.reverienook.revo.ui.RevoTheme
import java.lang.ref.WeakReference
import kotlin.math.*
import kotlin.random.Random

private class Lake(val sky: List<Color>, val hills: List<Color>, val water: Color)

private fun lake(scene: Scene, night: Boolean): Lake? {
    fun colors(vararg rgb: Long) = rgb.map { Color(it) }
    return when (scene) {
        Scene.Tide -> null
        Scene.Dusk -> if (night) Lake(
            colors(0xff111a37, 0xff25376a, 0xff59699f, 0xffba8fa4, 0xffffbd92),
            colors(0xffa37b95, 0xff6e628c, 0xff454f7d, 0xff2c3c65, 0xff172947, 0xff0c192e), Color(0xff132746))
        else Lake(
            colors(0xff89b2dc, 0xffadd1eb, 0xffd0e4f1, 0xfff9dac6, 0xffffcf95),
            colors(0xffdfa5a0, 0xffba94a6, 0xff838eb4, 0xff526f99, 0xff314f73, 0xff1a3450), Color(0xff385f8c))
        Scene.Pine -> if (night) Lake(
            colors(0xff091d2b, 0xff193e51, 0xff437986, 0xff74aaac, 0xfff2d5aa),
            colors(0xff6b959b, 0xff4e7880, 0xff365961, 0xff213f49, 0xff112f36, 0xff071c23), Color(0xff113743))
        else Lake(
            colors(0xff92c6c8, 0xffbadbd4, 0xffd2e6d8, 0xffffebc8, 0xffffd9a5),
            colors(0xffa8b99d, 0xff88a59a, 0xff64928d, 0xff437772, 0xff245355, 0xff10363b), Color(0xff336965))
        Scene.Ember -> if (night) Lake(
            colors(0xff221734, 0xff432f5f, 0xff885887, 0xffd58499, 0xffffb289),
            colors(0xffba6f82, 0xff93557b, 0xff693e67, 0xff492e55, 0xff2b213c, 0xff180f25), Color(0xff401f45))
        else Lake(
            colors(0xffcdafcc, 0xffedc6cd, 0xfffbded0, 0xffffca92, 0xffffba77),
            colors(0xffe69878, 0xffca7777, 0xffa5596c, 0xff753f5a, 0xff4a3049, 0xff2c1e35), Color(0xff803d55))
    }
}

private data class LakeKey(val scene: Scene, val night: Boolean, val width: Int, val height: Int)

// Reuse the last full-size scene between tabs without pinning a large bitmap in memory.
private var lastLake: Pair<LakeKey, WeakReference<ImageBitmap>>? = null

@Composable
fun Landscape(scene: Scene, modifier: Modifier) {
    val night = RevoTheme.current.dark
    val palette = remember(scene, night) { lake(scene, night) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    // Rasterize once per scene and size. Avoid replaying thousands of path segments
    // on the render thread when the sidebar, keyboard or clock changes.
    // Never put light lettering over a cached light wallpaper when the theme changes.
    val image by key(scene, night) {
        produceState<ImageBitmap?>(null, bounds) {
            val target = bounds
            if (target.width < 1 || target.height < 1) return@produceState
            val scale = min(1f, 2048f / max(target.width, target.height))
            val width = (target.width * scale).roundToInt().coerceAtLeast(1)
            val height = (target.height * scale).roundToInt().coerceAtLeast(1)
            val key = LakeKey(scene, night, width, height)
            lastLake?.takeIf { it.first == key }?.second?.get()?.let {
                value = it
                return@produceState
            }
            // Scale the previous frame while resizing instead of allocating a bitmap per frame.
            if (value != null) delay(100)
            val rendered = withContext(Dispatchers.Default) {
                val bitmap = ImageBitmap(width, height)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap),
                    Size(width.toFloat(), height.toFloat())) { if (palette == null) paintTide(night) else paintLake(palette, night) }
                bitmap.prepareToDraw()
                bitmap
            }
            if (height >= 400) lastLake = key to WeakReference(rendered)
            value = rendered
        }
    }
    Canvas(modifier.onSizeChanged { bounds = it }) {
        val rendered = image
        if (rendered == null) {
            if (palette == null) paintTide(night) else drawRect(Brush.verticalGradient(palette.sky))
        } else drawImage(rendered, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
    }
}

private fun DrawScope.paintLake(p: Lake, night: Boolean) {
    // The shoreline is the shared origin for the silhouettes and their reflections.
    val w = size.width
    val h = size.height
    val unit = size.minDimension
    val shore = h * .725f
    val random = Random(207)
    fun between(lo: Float, hi: Float) = lo + random.nextFloat() * (hi - lo)
    val light = Color(0xfffff3d6)
    val sun = Offset(w * .713f, h * .621f)
    val r = unit * .042f
    drawRect(Brush.verticalGradient(0f to p.sky[0], .24f to p.sky[1], .50f to p.sky[2],
        .625f to p.sky[3], .72f to p.sky[4]))
    fun glow(point: Offset, radius: Float, color: Color) {
        drawCircle(Brush.radialGradient(listOf(color, color.copy(0f)), point, radius), radius, point)
    }
    glow(sun, unit * .42f, p.sky[4].copy(if (night) .28f else .5f))
    glow(sun, r * 3.7f, light.copy(.39f))
    if (night) {
        repeat(330) {
            val y = between(0f, .53f)
            val radius = between(.00038f, .0016f) * unit
            val center = Offset(w * random.nextFloat(), h * y)
            val opacity = between(.1f, .84f) * (1f - y * 1.75f)
            drawCircle(Color.White.copy(opacity), radius, center)
            if (it % 24 == 0) glow(center, radius * 5, Color.White.copy(.16f))
        }
        listOf(.16f to .206f, .86f to .115f, .82f to .305f, .29f to .084f).forEach { (x, y) ->
            val center = Offset(w*x,h*y)
            glow(center, .012f * unit, Color.White.copy(.32f))
            drawCircle(Color.White.copy(.84f), unit * .0018f, center)
            val ray = Offset(0f, unit * .005f)
            drawLine(Color.White.copy(.58f), center - ray, center + ray, unit * .001f)
        }
        val head = Offset(.8f*w, .225f*h)
        val tail = head + Offset(unit*.124f, -unit*.075f)
        drawLine(Brush.linearGradient(listOf(Color.White.copy(.8f), Color.Transparent), head, tail),
            head, tail, unit * .0012f)
    }
    drawCircle(light, r, sun)
    repeat(34) {
        val x = between(-.15f, 1f) * w
        val y = between(.48f,.671f) * h
        val length = between(.06f,.38f)*w
        drawOval(Brush.horizontalGradient(listOf(light.copy(0f), light.copy(between(.05f,.19f)), light.copy(0f)), x, x+length),
            Offset(x,y), Size(length,between(.001f,.006f)*h))
    }
    if (!night) repeat(5) {
        val x = (.135f + it*.032f)*w
        val y = between(.285f,.34f)*h
        val d = between(.004f,.011f)*unit
        val gull = Path().apply {
            moveTo(x-d,y-d*.42f)
            quadraticTo(x-.25f*d,y-d*.43f,x,y)
            quadraticTo(x+.45f*d,y-.7f*d,x+d,y-.6f*d)
        }
        drawPath(gull,p.hills[4],style = Stroke(.0015f*unit, cap = StrokeCap.Round))
    }

    val water = Size(w,h-shore)
    drawRect(Brush.verticalGradient(listOf(p.sky[3], p.hills[2], p.water), shore, h), Offset(0f,shore), water)
    // Recursive midpoint displacement keeps the distant ridges craggy at any aspect ratio.
    fun ridge(layer: Int, control: List<Pair<Float,Float>>): Path {
        val path = Path()
        fun segment(x: Float, y: Float, end: Float, endY: Float, depth: Int, jitter: Float) {
            if (depth == 0) return path.lineTo(end, endY)
            val mid = (x + end) * .5f
            val midY = (y + endY) * .5f + between(-jitter, jitter)
            segment(x, y, mid, midY, depth-1, jitter*.56f)
            segment(mid, midY, end, endY, depth-1, jitter*.56f)
        }
        path.moveTo(0f,shore)
        path.lineTo(0f,h*control.first().second)
        control.zipWithNext { (a,b), (x,y) -> segment(w*a,h*b,w*x,h*y,6,h*(.014f-.0018f*layer)) }
        path.lineTo(w,shore)
        path.close()
        return path
    }
    val peaks = listOf(
        listOf(0f to .47f,.21f to .59f,.33f to .55f,.47f to .627f,.55f to .60f,.67f to .672f,.76f to .655f,.83f to .60f,.89f to .617f,1f to .49f),
        listOf(0f to .54f,.11f to .485f,.155f to .524f,.195f to .5f,.32f to .63f,.39f to .61f,.51f to .663f,.64f to .685f,.8f to .657f,.94f to .54f,1f to .526f),
        listOf(0f to .515f,.055f to .49f,.21f to .621f,.264f to .593f,.34f to .647f,.43f to .662f,.54f to .705f,.68f to .682f,.78f to .697f,.93f to .59f,1f to .607f),
        listOf(0f to .56f,.12f to .63f,.18f to .62f,.245f to .663f,.42f to .692f,.5f to .72f,.74f to .71f,.85f to .67f,1f to .615f),
        listOf(0f to .618f,.085f to .667f,.19f to .684f,.26f to .715f,.35f to .731f,.79f to .735f,.94f to .687f,1f to .655f)
    )
    peaks.forEachIndexed { i, points ->
        val path = ridge(i, points)
        val shade = p.hills[i]
        drawPath(path, Brush.verticalGradient(listOf(shade, lerp(shade,p.sky[3],.20f)), h*.57f, shore))
        clipRect(top = shore) {
            scale(1f, -.66f, Offset(0f,shore)) { drawPath(path, shade.copy(.65f)) }
        }
    }
    drawRect(Brush.verticalGradient(listOf(p.sky[4].copy(.22f),p.water.copy(.10f),p.hills[5].copy(.58f)), shore,h),
        Offset(0f,shore),water)
    repeat(290) {
        val x = between(0f,w)
        val y = between(shore,h)
        val shade = if (it%3 == 0) p.sky[3] else p.hills[4]
        drawLine(shade.copy(between(.07f,.24f)), Offset(x,y), Offset(x+between(.005f,.11f)*w,y), unit*between(.0006f,.002f))
    }
    repeat(90) {
        val t = random.nextFloat()
        val y = shore + (t*t*.21f+.005f)*h
        val x = sun.x + between(-1f,1f) * r * (1.12f + t)
        val half = r * between(.04f,.65f)
        drawLine(light.copy((1f-t)*.68f), Offset(x-half,y), Offset(x+half,y), unit*.00145f, StrokeCap.Round)
    }

    // Two wooded headlands frame the lake, with a few closer firs on the banks.
    fun forest(left: Boolean, span: Float, base: Float, rise: Float, color: Color) {
        val path = Path()
        fun bank(t: Float) = h * (base - rise * (1-t).pow(1.3f) + .009f*sin(t*10f))
        fun x(t: Float) = (if (left) t*span else 1f - t*span) * w
        path.moveTo(x(0f),base*h)
        for (i in 0..160) path.lineTo(x(i/160f), bank(i/160f))
        path.lineTo(x(1f), base*h)
        path.close()
        val grove = Path()
        repeat(125) {
            val t = between(0f,.965f)
            val height = between(.013f,.08f) * unit * (1f-t).pow(.56f)
            grove.fir(x(t), bank(t) + height*.15f, height, random)
        }
        drawPath(path, color)
        drawPath(grove, color)
        scale(1f,-.63f,Offset(0f,base*h)) {
            drawPath(path, color.copy(.69f))
            drawPath(grove, color.copy(.69f))
        }
    }
    forest(false,.26f,.785f,.098f,p.hills[4])
    forest(true,.46f,.84f,.138f,p.hills[4])
    forest(false,.345f,.967f,.16f,p.hills[5])
    val trees = Path()
    repeat(32) {
        val t = random.nextFloat()
        trees.fir(t*.30f*w, h*1.09f, unit * (.32f - .25f*t + between(-.1f,.12f)), random)
    }
    trees.fir(.053f*w,h*1.04f,unit*.41f,random)
    trees.fir(.967f*w,h*.946f,unit*.29f,random)
    drawPath(trees,p.hills[5])
}

private fun Path.fir(x: Float, y: Float, h: Float, random: Random) {
    val top = y-h
    val branches = 12
    moveTo(x,top)
    for (i in 1..branches) {
        val t = i.toFloat()/branches
        val width = h*(.032f+.115f*t)*(.65f+.44f*random.nextFloat())
        lineTo(x+width, top + t*h*.96f)
        lineTo(x+width*.44f, top + (t-.05f)*h*.96f)
    }
    lineTo(x+h*.024f, y-h*.07f)
    lineTo(x+h*.024f, y)
    lineTo(x-h*.024f, y)
    lineTo(x-h*.024f, y-h*.07f)
    for (i in branches downTo 1) {
        val t = i.toFloat()/branches
        val width = h*(.032f+.115f*t)*(.65f+.44f*random.nextFloat())
        lineTo(x-width, top + t*h*.96f)
        lineTo(x-width*.44f, top + (t-.05f)*h*.96f)
    }
    close()
}

// A quiet sky behind the shortcuts, with the brighter part of the tide near
// the lower edge. This uses the same bounded bitmap cache as the lake scenes.
private fun DrawScope.paintTide(night: Boolean) {
    val w = size.width
    val h = size.height
    fun color(day: Long, dark: Long) = Color(if (night) dark else day)
    drawRect(Brush.verticalGradient(
        0f to color(0xffebf3fd, 0xff0f1727),
        .48f to color(0xfff5f7ff, 0xff19253c),
        .78f to color(0xffdbe8fb, 0xff304669),
        1f to color(0xffbdd1f1, 0xff253652),
    ))
    fun haze(x: Float, y: Float, radius: Float, tint: Color) {
        drawRect(Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)),
            center = Offset(w * x, h * y), radius = size.minDimension * radius))
    }
    haze(.08f, .46f, .88f, color(0x78d2eeff, 0x38237793))
    haze(.85f, .59f, .72f, color(0x88ffdad5, 0x484a4577))
    haze(.78f, .77f, .46f, color(0xa6ffdfa9, 0x55c87977))

    fun swell(y: Float, y1: Float, y2: Float, end: Float, left: Color, right: Color) {
        val edge = Path().apply {
            moveTo(0f, y * h)
            cubicTo(.32f * w, y1 * h, .69f * w, y2 * h, w, end * h)
        }
        val water = Path().apply {
            addPath(edge)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(water, Brush.horizontalGradient(listOf(left, right)))
        drawPath(edge, Color.White.copy(if (night) .085f else .40f), style = Stroke(1.dp.toPx()))
    }
    swell(.72f, .89f, .59f, .66f, color(0x667bc5e8, 0x574579a5), color(0x4bc3ace8, 0x60494682))
    swell(.65f, .78f, .88f, .73f, color(0x6686c9ee, 0x68406f9e), color(0x47c3a9ed, 0x695d5d9f))
    swell(.86f, .69f, .95f, .77f, color(0x748bbde9, 0x70255079), color(0x6d98abe6, 0x62404c87))
    swell(.83f, .98f, .83f, .85f, color(0x577bacdf, 0xab193559), color(0x73a389d5, 0x92313264))
    haze(.20f, .95f, .62f, color(0x558ee5f8, 0x3924809c))
}
