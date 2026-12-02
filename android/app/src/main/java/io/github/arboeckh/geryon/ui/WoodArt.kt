package io.github.arboeckh.geryon.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.random.Random

// ---------------------------------------------------------------------------
// The light: the cross the home page is built round, and the light a prayer brings down.
// ---------------------------------------------------------------------------

/** The page in the light: the same paper, a shade nearer white. */
val HolyPaper = Color(0xFFE8E2D3)

/**
 * The cross of the home page, in its glory. [unit] is the length of an arm of the crossbar and
 * everything else follows from it; [turn] is the slow turning of the rays, in degrees.
 */
fun DrawScope.drawHolyCross(at: Offset, unit: Float, turn: Float = 0f) {
    val glow = unit * 9f
    drawCircle(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.95f),
            0.35f to Color.White.copy(alpha = 0.55f),
            1f to Color.White.copy(alpha = 0f),
            center = at,
            radius = glow,
        ),
        glow,
        at,
    )
    // Two glories, turning against each other, so the light is never still.
    drawRays(at, unit * 2.75f, unit * 6.6f, Engraved.Ink.copy(alpha = 0.42f), count = 120, turn = turn)
    drawRays(at, unit * 2.75f, unit * 5.2f, Engraved.Ink.copy(alpha = 0.3f), count = 60, turn = -turn * 0.6f + 1.5f)
    // The nimbus.
    drawCircle(Engraved.Ink, unit * 2.55f, at, style = Stroke(1.5.dp.toPx()))
    drawCircle(Engraved.Ink.copy(alpha = 0.5f), unit * 2.38f, at, style = Stroke(0.75.dp.toPx()))
    drawCircle(Engraved.Red, unit * 2.66f, at, style = Stroke(0.75.dp.toPx()))

    val top = at + Offset(0f, -unit * 1.55f)
    val foot = at + Offset(0f, unit * 1.75f)
    val bar = at.y - unit * 0.5f
    val weight = unit * 0.3f
    drawLine(Engraved.Ink, top, foot, weight)
    drawLine(Engraved.Ink, Offset(at.x - unit, bar), Offset(at.x + unit, bar), weight)
    // A hairline of paper down the middle of each beam: cut, not painted.
    val hair = weight * 0.16f
    val inset = weight * 0.3f
    drawLine(Engraved.Bone, top + Offset(0f, inset), foot - Offset(0f, inset), hair)
    drawLine(Engraved.Bone, Offset(at.x - unit + inset, bar), Offset(at.x + unit - inset, bar), hair)
}

/**
 * The light of a prayer coming down from over the top of the page. [d] runs 0 → 1; by the end
 * there is nothing else.
 */
fun DrawScope.drawFallingLight(d: Float) {
    if (d <= 0f) return
    val from = Offset(size.width / 2, -size.height * 0.12f)
    val reach = hypot(size.width / 2, size.height * 1.12f) * 1.3f * d
    drawRays(from, reach * 0.5f, reach * 1.6f, Engraved.Bone, count = 96, turn = 3f * d, stroke = 2.dp.toPx())
    drawCircle(
        Brush.radialGradient(0f to Engraved.Bone, 0.66f to Engraved.Bone, 1f to Engraved.Bone.copy(alpha = 0f), center = from, radius = reach),
        reach,
        from,
    )
    drawRect(Engraved.Bone.copy(alpha = easeIn(phase(d, 0.7f, 1f), 2f)))
}

// ---------------------------------------------------------------------------
// The wood at the foot of the home page.
// ---------------------------------------------------------------------------

/**
 * A line of firs [width] wide and at most [height] tall, standing on y = 0 and growing upwards
 * (towards negative y). Two rows: a far one, and a near one in front of it. Seeded, so the wood
 * is the same wood every time.
 */
class TreeLine(width: Float, height: Float, spacing: Float) {
    val far: Path = row(width, height * 0.78f, spacing * 0.8f, Random(17), 0.55f)
    val near: Path = row(width, height, spacing, Random(1300), 0.45f)

    private fun row(width: Float, height: Float, spacing: Float, random: Random, least: Float) = Path().apply {
        var x = -spacing * random.nextFloat()
        while (x < width + spacing) {
            val tall = height * (least + (1f - least) * random.nextFloat())
            fir(x, tall, tall * (0.16f + 0.07f * random.nextFloat()))
            x += spacing * (0.55f + 0.9f * random.nextFloat())
        }
    }

    /** One fir: a ragged spire of boughs, each wider than the one above, on a short trunk. */
    private fun Path.fir(x: Float, tall: Float, half: Float) {
        val boughs = 5
        val trunk = tall * 0.1f
        val crown = tall - trunk
        val right = ArrayList<Offset>(boughs * 2)
        for (i in 1..boughs) {
            val y = -tall + crown * i / boughs
            val reach = half * i / boughs
            right += Offset(reach, y)
            if (i < boughs) right += Offset(reach * 0.42f, y - crown * 0.03f)
        }
        moveTo(x, -tall)
        right.forEach { lineTo(x + it.x, it.y) }
        lineTo(x + half * 0.12f, -trunk)
        lineTo(x + half * 0.12f, 0f)
        lineTo(x - half * 0.12f, 0f)
        lineTo(x - half * 0.12f, -trunk)
        right.asReversed().forEach { lineTo(x - it.x, it.y) }
        close()
    }
}

/**
 * Draws the wood with its ground at [ground]: mist among the far trees, the near ones solid,
 * and the dark of the wood filling everything below.
 */
fun DrawScope.drawWood(trees: TreeLine, ground: Float, height: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Engraved.Ink.copy(alpha = 0f),
            1f to Engraved.Ink.copy(alpha = 0.5f),
            startY = ground - height * 1.25f,
            endY = ground,
        ),
        topLeft = Offset(0f, ground - height * 1.25f),
        size = androidx.compose.ui.geometry.Size(size.width, height * 1.25f),
    )
    translate(0f, ground) {
        drawPath(trees.far, Engraved.Faded.copy(alpha = 0.7f))
        drawPath(trees.near, Engraved.Pitch)
    }
    if (ground < size.height) {
        drawRect(Engraved.Pitch, Offset(0f, ground - 1f), androidx.compose.ui.geometry.Size(size.width, size.height - ground + 1f))
    }
}
