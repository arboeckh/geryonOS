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
    // What a phone is for.
    val Phone by line("M8.6 4.5H6.3a1.8 1.8 0 0 0-1.8 1.9c.5 7.2 5.9 12.6 13.1 13.1a1.8 1.8 0 0 0 1.9-1.8v-2.3l-3.7-1.5-1.8 1.8a10 10 0 0 1-5-5l1.8-1.8z")
    val Messages by line("M12 5c4.4 0 7.5 2.7 7.5 6.2s-3.1 6.2-7.5 6.2c-.9 0-1.8-.1-2.6-.3L5.5 19l.9-3.2C5.2 14.6 4.5 13 4.5 11.2 4.5 7.7 7.6 5 12 5z")
    val Calendar by line("M5 7.5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z", "M5 10h14M9 3.6v3.4M15 3.6v3.4")
    val Camera by line("M4.5 8.7A1.7 1.7 0 0 1 6.2 7h2l1.4-2h4.8l1.4 2h2a1.7 1.7 0 0 1 1.7 1.7v8.1a1.7 1.7 0 0 1-1.7 1.7H6.2a1.7 1.7 0 0 1-1.7-1.7z", circle(12f, 12.6f, 3.1f))
    val Photos by line("M5 7a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z", "M5 15.5l4-3.4 4.5 3.9 2.4-2 3.1 2.6")
    val Maps by line("M12 19.5s-5.5-5-5.5-9.3a5.5 5.5 0 0 1 11 0c0 4.3-5.5 9.3-5.5 9.3z", circle(12f, 10.2f, 1.8f))
    val Contacts by line(circle(12f, 9f, 3.2f), "M5.8 19c.7-3.2 3.2-5 6.2-5s5.5 1.8 6.2 5")
    val Clock by line(circle(12f, 12f, 7.5f), "M12 8v4l2.6 1.6")
    val Calculator by line("M6 6a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2z", "M9 8h6M9.5 12.5h.01M12 12.5h.01M14.5 12.5h.01M9.5 16h.01M12 16h.01M14.5 16h.01")
    val Settings by line(circle(15f, 8.5f, 2f), circle(9f, 15.5f, 2f), "M5 8.5h8M17 8.5h2M5 15.5h2M11 15.5h8")

    // Errands.
    val Mail by line("M4.5 7A1.5 1.5 0 0 1 6 5.5h12A1.5 1.5 0 0 1 19.5 7v10a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 17z", "M5 7l7 5.5L19 7")
    val Store by line("M6 8.5h12l-.8 10a1.5 1.5 0 0 1-1.5 1.4H8.3a1.5 1.5 0 0 1-1.5-1.4z", "M9.5 8.5V7a2.5 2.5 0 0 1 5 0v1.5")
    val Browser by line(circle(12f, 12f, 7.5f), "M4.5 12h15M12 4.5c2.2 2.2 2.2 12.8 0 15M12 4.5c-2.2 2.2-2.2 12.8 0 15")

    // The three at home.
    val Candle by line("M10 11h4v8.5h-4z", "M12 8.6c-1.3 0-1.7-1.4 0-4 1.7 2.6 1.3 4 0 4zM8 19.5h8")
    val Father by line(circle(12f, 8.8f, 2.4f), circle(12f, 8.6f, 4.7f), "M6.5 19.5c.6-3.3 2.8-5 5.5-5s4.9 1.7 5.5 5")
    val Bible by line("M6.5 5.5A1.5 1.5 0 0 1 8 4h10v14H8a1.5 1.5 0 0 0-1.5 1.5z", "M6.5 19.5A1.5 1.5 0 0 0 8 21h10M12 7.5v6M9.8 9.6h4.4")

    // The page's own.
    val Down by line("M8 10.5l4 4 4-4")
    val Close by line("M7 7l10 10M17 7L7 17")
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
