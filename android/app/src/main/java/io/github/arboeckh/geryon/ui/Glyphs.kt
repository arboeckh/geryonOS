package io.github.arboeckh.geryon.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** geryon's own symbols: fine lines on a grid of 24, tinted wherever they are used. */
object Glyphs {
    // The three at home.
    val Candle by line("M9 11h6v10H9zM7 21h10", "M12 8c-2 0-2.5-2.2 0-6 2.5 3.8 2 6 0 6z")
    val Father by line(dotted(12f, 9f, 7f, 12), circle(12f, 9f, 3.2f), "M6 21c0-4.5 2.5-7 6-7s6 2.5 6 7", "M9.8 11c.4 3 1.4 4.5 2.2 5 .8-.5 1.8-2 2.2-5")
    val Bible by line("M6 3h13v18H7a2 2 0 0 1-2-2V4a1 1 0 0 1 1-1zM5 19a2 2 0 0 1 2-2h12", "M12 6v8M9 9h6")

    // The page's own.
    val Down by line("M6 9l6 6 6-6")
    val Close by line("M6 6l12 12M18 6L6 18")
    val Back by line("M20 12H5M11 6l-6 6 6 6")
    val Search by line(circle(10.5f, 10.5f, 6f), "M15 15l5 5")
    val Wards by line("M12 3l7 3v5c0 5-3 8.5-7 10-4-1.500-7-5-7-10V6z")
    val Microphone by line("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3")
}

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"

/** A circle broken into [dashes] short strokes: a halo. */
private fun dotted(x: Float, y: Float, r: Float, dashes: Int) = (0 until dashes).joinToString("") { i ->
    val step = 2 * PI.toFloat() / dashes
    val a = i * step
    val b = a + step * 0.22f
    "M${x + r * cos(a)} ${y + r * sin(a)}A$r $r 0 0 1 ${x + r * cos(b)} ${y + r * sin(b)}"
}

private fun line(vararg paths: String): Lazy<ImageVector> = lazy {
    ImageVector.Builder("glyph", 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach {
            addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
