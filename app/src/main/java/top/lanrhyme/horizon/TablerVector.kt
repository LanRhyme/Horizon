package top.lanrhyme.horizon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Parse only on first use. Compose Icon supplies the current RevoUI tint.
internal fun tablerIcon(name: String, path: String, filled: Boolean = false) = lazy {
    val ink = SolidColor(Color.Black)
    ImageVector.Builder(
        name = if (filled) "tabler-$name-filled" else "tabler-$name",
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
        autoMirror = name == "chevron-left" || name == "chevron-right" || name == "folder-symlink",
    ).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        fill = if (filled) ink else null,
        stroke = if (filled) null else ink,
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
