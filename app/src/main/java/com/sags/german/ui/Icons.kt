package com.sags.german.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Small hand-drawn line icons (24×24 grid) so the app doesn't rely on emoji. */
object Glyphs {
    private fun line(name: String, vararg paths: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

    private fun solid(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(pathData = PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
        .build()

    val Flame = solid(
        "flame",
        "M12 2.5C12 2.5 5 8.2 5 14.2a7 7 0 0 0 14 0c0-2.9-1.5-5.3-3-6.8c-0.4 1.9-1.3 3.1-2.5 3.7C14.1 7.8 12 4.6 12 2.5z",
    )
    val FlameOutline = line(
        "flame_o",
        "M12 2.5C12 2.5 5 8.2 5 14.2a7 7 0 0 0 14 0c0-2.9-1.5-5.3-3-6.8c-0.4 1.9-1.3 3.1-2.5 3.7C14.1 7.8 12 4.6 12 2.5z",
    )
    private const val STAR = "M12 3.6l2.55 5.2l5.7 0.8l-4.15 4.05l0.98 5.7L12 16.65l-5.08 2.7l0.98-5.7L3.75 9.6l5.7-0.8z"
    val Star = line("star", STAR)
    val StarFilled = solid("star_f", STAR)
    val Trash = line("trash", "M4.5 7h15", "M9.5 7V4.5h5V7", "M6.5 7l0.9 12.5h9.2L17.5 7", "M10.2 10.5v6", "M13.8 10.5v6")
    val Mic = line("mic", "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5.5 11a6.5 6.5 0 0 0 13 0", "M12 17.5V21", "M9 21h6")
    val Speaker = line("speaker", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M15.5 9a4.2 4.2 0 0 1 0 6", "M18 6.5a7.8 7.8 0 0 1 0 11")
    val Moon = line("moon", "M19.5 14.5A8 8 0 1 1 9.5 4.5a6.3 6.3 0 0 0 10 10z")
    val Sun = line(
        "sun", "M12 8a4 4 0 1 1 0 8a4 4 0 1 1 0-8z",
        "M12 2.5v2", "M12 19.5v2", "M2.5 12h2", "M19.5 12h2",
        "M5.3 5.3l1.4 1.4", "M17.3 17.3l1.4 1.4", "M5.3 18.7l1.4-1.4", "M17.3 6.7l1.4-1.4",
    )
    val Snow = line("snow", "M12 3v18", "M4.2 7.5l15.6 9", "M4.2 16.5l15.6-9", "M9.8 4.5L12 6.5l2.2-2", "M9.8 19.5l2.2-2l2.2 2")
    val Shuffle = line("shuffle", "M4 7h3.5l9 10H20", "M4 17h3.5l2.5-2.8", "M14 9.8L16.5 7H20", "M18 5l2 2l-2 2", "M18 15l2 2l-2 2")
    val Pen = line("pen", "M4 20h4L19 9l-4-4L4 16z", "M13.5 6.5l4 4")
    val Gap = line("gap", "M7.5 5H4v14h3.5", "M16.5 5H20v14h-3.5", "M9 15.5h6")
    // settings as three sliders (a gear looked too much like the sun icon)
    val Gear = line(
        "sliders",
        "M4 6h9", "M17 6h3", "M15 4v4",
        "M4 12h3", "M11 12h9", "M9 10v4",
        "M4 18h11", "M19 18h1", "M17 16v4",
    )
    val Back = line("back", "M15 5l-7 7l7 7")
    val Close = line("close", "M6 6l12 12", "M18 6L6 18")
    val Check = line("check", "M5 12.5l4.5 4.5L19 7.5")
    val Cross = line("cross", "M7 7l10 10", "M17 7L7 17")
    val Tilde = line("tilde", "M5 13.5c2-3 4-3 7 0s5 3 7 0")
    val Spark = line("spark", "M12 3v4", "M12 17v4", "M3 12h4", "M17 12h4", "M12 8.5l1 2.5l2.5 1l-2.5 1l-1 2.5l-1-2.5l-2.5-1l2.5-1z")
}
