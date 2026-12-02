package io.github.hadiazraq.acronome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The app's icon set: simple 2 px rounded line icons (24 × 24), drawn from the open-source Feather icon
 * shapes (MIT). They take their colour from the surrounding `Icon(tint = …)`.
 */
object AppIcons {
    private fun icon(name: String, vararg paths: String, filled: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in paths) {
                addPath(
                    pathData = PathParser().parsePathString(d).toNodes(),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Search = icon("search", "M3 11a8 8 0 1 0 16 0a8 8 0 1 0 -16 0", "M21 21l-4.35 -4.35")
    val Expand = icon("expand", "M17 10H3", "M21 6H3", "M21 14H3", "M17 18H3")
    val Cards = icon("cards", "M12 2L2 7l10 5l10 -5l-10 -5z", "M2 17l10 5l10 -5", "M2 12l10 5l10 -5")
    val Bookmark = icon("bookmark", "M19 21l-7 -5l-7 5V5a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2z")
    val Settings = icon("settings", "M4 21v-7", "M4 10V3", "M12 21v-9", "M12 8V3", "M20 21v-5", "M20 12V3", "M1 14h6", "M9 8h6", "M17 16h6")
    val Copy = icon("copy", "M11 9h9a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-9a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2z", "M5 15H4a2 2 0 0 1 -2 -2V4a2 2 0 0 1 2 -2h9a2 2 0 0 1 2 2v1")
    val Plus = icon("plus", "M12 5v14", "M5 12h14")
    val Check = icon("check", "M20 6L9 17l-5 -5")
    val Close = icon("close", "M18 6L6 18", "M6 6l12 12")
    val ChevronRight = icon("chevronRight", "M9 18l6 -6l-6 -6")
    val ChevronLeft = icon("chevronLeft", "M15 18l-6 -6l6 -6")
    val ChevronDown = icon("chevronDown", "M6 9l6 6l6 -6")
    val Filter = icon("filter", "M22 3H2l8 9.46V19l4 2v-8.54L22 3z")
    val Sparkles = icon(
        "sparkles",
        "M11 3l1.8 5.2L18 10l-5.2 1.8L11 17l-1.8 -5.2L4 10l5.2 -1.8z",
        "M19 14l.7 1.8l1.8 .7l-1.8 .7L19 19l-.7 -1.8l-1.8 -.7l1.8 -.7z",
    )
    val Star = icon("star", "M12 2l3.09 6.26L22 9.27l-5 4.87l1.18 6.88L12 17.77l-6.18 3.25L7 14.14l-5 -4.87l6.91 -1.01L12 2z")
    val StarFilled = icon("starFilled", "M12 2l3.09 6.26L22 9.27l-5 4.87l1.18 6.88L12 17.77l-6.18 3.25L7 14.14l-5 -4.87l6.91 -1.01L12 2z", filled = true)
    val Download = icon("download", "M21 15v4a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2v-4", "M7 10l5 5l5 -5", "M12 15V3")
    val Upload = icon("upload", "M21 15v4a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2v-4", "M17 8l-5 -5l-5 5", "M12 3v12")
    val Trash = icon("trash", "M3 6h18", "M19 6l-1 14a2 2 0 0 1 -2 2H8a2 2 0 0 1 -2 -2L5 6", "M10 11v6", "M14 11v6", "M9 6V4a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v2")
    val Edit = icon("edit", "M12 20h9", "M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1l1 -4L16.5 3.5z")
    val Globe = icon("globe", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M2 12h20", "M12 2a15.3 15.3 0 0 1 4 10a15.3 15.3 0 0 1 -4 10a15.3 15.3 0 0 1 -4 -10a15.3 15.3 0 0 1 4 -10z")
    val ArrowUpDown = icon("arrowUpDown", "M7 15l5 5l5 -5", "M7 9l5 -5l5 5")
}
