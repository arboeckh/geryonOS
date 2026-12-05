package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The colours of the cross and its rings: charcoal and gold on stone, pale on the darker pages. */
class Light(internal val cross: Color, internal val ring: Color) {
    companion object {
        val Day = Light(Daybreak.Ink.copy(alpha = 0.88f), Daybreak.Gold)
        /** Over the threshold, where the stone is darkest. */
        val Dusk = Light(Color(0xFFF4EFE5), Color(0xFFDCC9A0))
        /** Over the second tier. */
        val Evening = Light(Daybreak.DuskInk.copy(alpha = 0.85f), Color(0xFF94794A))

        /** Part way from [a] to [b]. */
        fun between(a: Light, b: Light, f: Float) = when {
            f <= 0f -> a
            f >= 1f -> b
            else -> Light(lerp(a.cross, b.cross, f), lerp(a.ring, b.ring, f))
        }
    }
}

/** A point of the upward arm, turned a quarter at a time about the middle of the square. */
private fun turned(x: Float, y: Float, quarters: Int): Offset {
    var dx = x - 50f
    var dy = y - 50f
    repeat(quarters) { val t = dx; dx = -dy; dy = t }
    return Offset(50f + dx, 50f + dy)
}

/**
 * The cross pattée, cut in a square 100 on a side: four arms curving out from a small square in
 * the middle to broad flat ends. One outline goes all the way round, so there are no seams in it.
 */
internal fun crossPath() = Path().apply {
    val start = turned(47f, 47f, 0)
    moveTo(start.x, start.y)
    for (q in 0 until 4) {
        fun to(ax: Float, ay: Float, bx: Float, by: Float) {
            val a = turned(ax, ay, q)
            val b = turned(bx, by, q)
            quadraticTo(a.x, a.y, b.x, b.y)
        }
        to(45.5f, 31f, 37.5f, 19f)
        to(50f, 15.5f, 62.5f, 19f)
        to(54.5f, 31f, 53f, 47f)
    }
    close()
}

/**
 * The cross in its double ring, centred on [at]; the outer ring is a little narrower than [disc].
 * It holds still.
 */
fun DrawScope.drawCross(at: Offset, disc: Float, light: Light, cross: Path) {
    val fine = (disc / 150f).coerceIn(0.8f, 1.4f).dp.toPx()
    drawCircle(light.ring, disc * 0.39f, at, style = Stroke(fine * 1.3f))
    drawCircle(light.ring.copy(alpha = light.ring.alpha * 0.6f), disc * 0.36f, at, style = Stroke(fine * 0.75f))
    translate(at.x - disc / 2, at.y - disc / 2) {
        scale(disc / 100f, Offset.Zero) { drawPath(cross, light.cross) }
    }
}

/** The cross, in whatever room [modifier] gives it, centred there; [disc] is how wide it is drawn. */
@Composable
fun Cross(disc: Dp, modifier: Modifier = Modifier, light: Light = Light.Day) {
    val cross = remember { crossPath() }
    Canvas(modifier.semantics { contentDescription = "Cross" }) {
        drawCross(center, disc.toPx(), light, cross)
    }
}
