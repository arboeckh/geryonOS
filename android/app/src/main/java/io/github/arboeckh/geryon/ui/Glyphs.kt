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
    // What a phone is for.
    val Phone by line("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2")
    val Messages by line("M4 5h16v11H9l-5 4z", "M8 9h8M8 12h5")
    val Calendar by line("M4 7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M4 10h16M8 3v4M16 3v4")
    val Camera by line("M4 8h3l2-3h6l2 3h3v11H4z", circle(12f, 13f, 3.5f))
    val Photos by line("M4 6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M4 17l5-5 4 4 3-3 4 4", circle(15f, 9f, 1.5f))
    val Maps by line("M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z", circle(12f, 9.5f, 2.5f))
    val Contacts by line(circle(9f, 8f, 3.5f), "M3 20c0-4 2.5-6 6-6s6 2 6 6M16 5a3.5 3.5 0 0 1 0 7M18 15c2 1 3 2.5 3 5")
    val Clock by line(circle(12f, 12f, 8.5f), "M12 7v5l3.5 2")
    val Calculator by line("M5 5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z", "M8 7h8M8.5 12h.1M12 12h.1M15.5 12h.1M8.5 16h.1M12 16h.1M15.5 16h.1")
    val Settings by line(circle(12f, 12f, 3f), "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1")

    // Errands.
    val Mail by line("M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M3 7l9 7 9-7")
    val Store by line("M5 8h14l-1 12H6z", "M9 8a3 3 0 0 1 6 0M10.5 11.5l4 2.5-4 2.5z")
    val Browser by line(circle(12f, 12f, 8.5f), "M3.5 12h17M12 3.5c3 3 3 14 0 17M12 3.5c-3 3-3 14 0 17")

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
