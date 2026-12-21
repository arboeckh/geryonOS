package io.github.arboeckh.geryon.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** geryon's own symbols: simple fine lines on a grid of 24, tinted wherever they are used. */
object Glyphs {
    // The three at home.
    val Candle by line("M10 11h4v8.5h-4z", "M12 8.6c-1.3 0-1.7-1.4 0-4 1.7 2.6 1.3 4 0 4zM8 19.5h8")
    val Father by line(circle(12f, 8.8f, 2.4f), circle(12f, 8.6f, 4.7f), "M6.5 19.5c.6-3.3 2.8-5 5.5-5s4.9 1.7 5.5 5")
    val Bible by line("M6.5 5.5A1.5 1.5 0 0 1 8 4h10v14H8a1.5 1.5 0 0 0-1.5 1.5z", "M6.5 19.5A1.5 1.5 0 0 0 8 21h10M12 7.5v6M9.8 9.6h4.4")

    // The page's own.
    val Down by line("M8 10.5l4 4 4-4")
    val Close by line("M7 7l10 10M17 7L7 17")
    val Less by line("M6.5 12h11")
    val More by line("M6.5 12h11M12 6.5v11")
    val Back by line("M19 12H5.5M11 6.5L5.5 12l5.5 5.5")
    val Search by line(circle(11f, 11f, 6f), "M15.5 15.5l4 4")
    val Wards by line("M12 4l6 2.5V11c0 4.2-2.6 7.2-6 8.5-3.4-1.3-6-4.3-6-8.5V6.5z")
    val Microphone by line("M12 4a2.5 2.5 0 0 1 2.5 2.5V11a2.5 2.5 0 0 1-5 0V6.5A2.5 2.5 0 0 1 12 4z", "M6.5 11a5.5 5.5 0 0 0 11 0M12 16.5V20")
}

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"

private fun line(vararg paths: String): Lazy<ImageVector> = lazy {
    ImageVector.Builder("glyph", 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach {
            addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
