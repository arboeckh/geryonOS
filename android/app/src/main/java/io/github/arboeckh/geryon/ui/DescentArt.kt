package io.github.arboeckh.geryon.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hell seen from over its mouth: every circle a ring, each inside the one above, down to the
 * dark at the bottom. Going down is flying into it: the ring you stand on fills the plate, the
 * ones you have passed slide out past its edge, and the ones below come up out of the middle.
 *
 * Each circle is drawn once, in a ring whose outer edge is at radius 1 and whose inner edge is at
 * [Descent.Shrink]; after that it is only scaled and turned.
 */
class CircleArt(
    /** The floor of the circle. */
    val ground: Color,
    /** Its engraving, stroked. */
    val lines: Path,
    val line: Color = Engraved.Bone,
    /** Anything drawn solid in the line colour. */
    val solid: Path? = null,
    /** What burns, bleeds or freezes there: filled in [accent]. */
    val marked: Path? = null,
    val accent: Color = Ember,
)

/** Red that still reads as red against the dark. */
val Ember = Color(0xFFB4281C)
val Ice = Color(0xFFBCD2DC)

private const val In = Descent.Shrink
private const val Tau = 2 * PI.toFloat()

private fun at(r: Float, a: Float) = Offset(r * cos(a), r * sin(a))
private fun Path.from(r: Float, a: Float) = at(r, a).let { moveTo(it.x, it.y) }
private fun Path.to(r: Float, a: Float) = at(r, a).let { lineTo(it.x, it.y) }
private fun Path.dot(r: Float, a: Float, size: Float) = addOval(Rect(at(r, a), size))

/** A closed curve round the centre whose radius is [radius] of the angle. */
private fun Path.loop(steps: Int = 240, radius: (Float) -> Float) {
    for (i in 0..steps) {
        val a = i * Tau / steps
        if (i == 0) from(radius(a), a) else to(radius(a), a)
    }
    close()
}

private fun Path.ring(r: Float) = addOval(Rect(Offset.Zero, r))

/** The art of every circle, outermost first, and then the pit under the last of them. */
fun circleArts(): List<CircleArt> = listOf(wood(), limbo(), lust(), gluttony(), greed(), wrath(), heresy(), violence(), fraud(), treachery())

/** The dark wood: firs standing round the mouth, their tops towards the middle. */
private fun wood(): CircleArt {
    val random = Random(1300)
    val lines = Path().apply {
        val trees = 46
        repeat(trees) { i ->
            val a = (i + random.nextFloat() * 0.5f) * Tau / trees
            val foot = 0.985f
            val tall = 0.13f + 0.2f * random.nextFloat()
            from(foot, a)
            to(foot - tall, a)
            // Boughs, shorter towards the top.
            val boughs = 5
            for (b in 1..boughs) {
                val r = foot - tall * b / (boughs + 0.6f)
                val reach = tall * 0.24f * (1f - b / (boughs + 1.5f))
                val spread = reach / r
                from(r + reach * 0.9f, a - spread); to(r, a); to(r + reach * 0.9f, a + spread)
            }
        }
    }
    return CircleArt(Color(0xFF2A2820), lines)
}

/** Limbo: still air and a few lights, far apart. */
private fun limbo(): CircleArt {
    val random = Random(4)
    val lines = Path().apply {
        listOf(0.70f, 0.81f, 0.92f).forEachIndexed { k, r ->
            val dashes = 30 + 8 * k
            repeat(dashes) { i ->
                val a = (i + k * 0.4f) * Tau / dashes
                val sweep = Tau / dashes * 0.55f
                for (s in 0..6) if (s == 0) from(r, a) else to(r, a + sweep * s / 6)
            }
        }
    }
    val lights = Path().apply { repeat(34) { dot(In + 0.04f + 0.3f * random.nextFloat(), random.nextFloat() * Tau, 0.006f) } }
    return CircleArt(Color(0xFF38342C), lines, solid = lights)
}

/** The lustful: the wind, and nothing in it holding still. */
private fun lust(): CircleArt {
    val lines = Path().apply {
        val streaks = 54
        repeat(streaks) { i ->
            val a = i * Tau / streaks
            val long = i % 3 != 0
            val start = if (long) 0.985f else 0.9f
            val end = if (long) In + 0.02f else 0.74f
            val sweep = if (long) 1.15f else 0.6f
            for (s in 0..14) {
                val t = s / 14f
                // The wind falls inwards slowly at first and then is pulled round.
                val r = start + (end - start) * t
                val turn = a + sweep * t * t
                if (s == 0) from(r, turn) else to(r, turn)
            }
        }
    }
    return CircleArt(Color(0xFF2B2622), lines)
}

/** The gluttons: rain, on mud. */
private fun gluttony(): CircleArt {
    val random = Random(33)
    val lines = Path().apply {
        repeat(260) {
            val r = In + 0.03f + 0.33f * random.nextFloat()
            val a = random.nextFloat() * Tau
            from(r, a); to(r - 0.032f, a + 0.012f)
        }
        loop { In + 0.045f + 0.008f * sin(9 * it) }
        loop { In + 0.1f + 0.01f * sin(7 * it + 1f) }
    }
    return CircleArt(Color(0xFF24211C), lines)
}

/** The hoarders and the wasters: great weights, rolled round and round a worn track. */
private fun greed(): CircleArt {
    val lines = Path().apply {
        ring(0.905f); ring(0.715f)
        val weights = 14
        repeat(weights) { i ->
            val a = i * Tau / weights
            addOval(Rect(at(0.81f, a), 0.062f))
            // The cut of the stone.
            for (s in 0..5) {
                val t = -0.5f + s / 5f
                val p = at(0.81f, a) + Offset(cos(a + 1.2f), sin(a + 1.2f)) * (0.045f * t * 2f)
                val q = p + Offset(cos(a - 0.4f), sin(a - 0.4f)) * 0.025f
                if (s % 2 == 0) { moveTo(p.x, p.y); lineTo(q.x, q.y) }
            }
        }
    }
    return CircleArt(Color(0xFF201D19), lines)
}

/** The wrathful: the black water of Styx. */
private fun wrath(): CircleArt {
    val lines = Path().apply {
        repeat(7) { k ->
            val r = In + 0.035f + k * 0.048f
            loop(300) { r + 0.011f * sin(13 * it + k * 1.7f) + 0.005f * sin(29 * it + k) }
        }
    }
    return CircleArt(Color(0xFF1B1917), lines)
}

/** The heretics: the wall of Dis, and inside it the open tombs with their fire. */
private fun heresy(): CircleArt {
    val tombs = 16
    val lines = Path().apply {
        ring(0.955f)
        // Battlements.
        repeat(72) { i ->
            if (i % 2 == 0) {
                val a = i * Tau / 72
                val b = (i + 1) * Tau / 72
                from(0.955f, a); to(0.985f, a); to(0.985f, b); to(0.955f, b)
            }
        }
        repeat(tombs) { i ->
            val a = i * Tau / tombs
            val half = 0.052f
            from(0.87f, a - half / 0.87f); to(0.87f, a + half / 0.87f)
            to(0.72f, a + half / 0.72f); to(0.72f, a - half / 0.72f); close()
        }
    }
    val fire = Path().apply {
        repeat(tombs) { i ->
            val a = i * Tau / tombs
            // A flame: wide at the foot, leaning as it rises towards the middle.
            from(0.845f, a - 0.036f)
            to(0.78f, a - 0.018f); to(0.80f, a - 0.004f); to(0.735f, a + 0.012f)
            to(0.79f, a + 0.02f); to(0.775f, a + 0.03f); to(0.845f, a + 0.036f)
            close()
        }
    }
    return CircleArt(Color(0xFF241411), lines, marked = fire)
}

/** The violent: the river of blood round the outside, and the wood of thorns within it. */
private fun violence(): CircleArt {
    val random = Random(7)
    val river = Path().apply {
        loop { 0.975f + 0.008f * sin(11 * it) }
        loop { 0.86f + 0.014f * sin(8 * it + 2f) }
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    }
    val lines = Path().apply {
        repeat(40) { i ->
            val a = (i + random.nextFloat() * 0.6f) * Tau / 40
            val foot = 0.83f - 0.05f * random.nextFloat()
            val tall = 0.06f + 0.07f * random.nextFloat()
            from(foot, a); to(foot - tall, a + 0.02f)
            from(foot - tall * 0.45f, a + 0.01f); to(foot - tall * 0.8f, a - 0.035f)
            from(foot - tall * 0.6f, a + 0.012f); to(foot - tall * 0.95f, a + 0.05f)
        }
    }
    return CircleArt(Color(0xFF260F0C), lines, marked = river, accent = Color(0xFF7E160F))
}

/** Malebolge: ditch inside ditch, and the bridges of rock that cross them all. */
private fun fraud(): CircleArt {
    val lines = Path().apply {
        val ditches = 7
        for (k in 0 until ditches) {
            val outer = 0.98f - k * (0.98f - In - 0.02f) / ditches
            val inner = 0.98f - (k + 1) * (0.98f - In - 0.02f) / ditches
            ring(outer)
            // The walls, cut slanting like the ledges of the old pit.
            val strokes = 84 - 6 * k
            if (k % 2 == 0) repeat(strokes) { i ->
                val a = i * Tau / strokes + k * 0.3f
                from(outer, a); to(inner, a + 0.05f)
            }
        }
        repeat(10) { i ->
            val a = i * Tau / 10
            from(0.98f, a - 0.012f); to(In + 0.02f, a - 0.018f)
            from(0.98f, a + 0.012f); to(In + 0.02f, a + 0.018f)
        }
    }
    return CircleArt(Color(0xFF14110E), lines)
}

/** Cocytus: ice, cracked from edge to edge. */
private fun treachery(): CircleArt {
    val random = Random(99)
    val lines = Path().apply {
        repeat(22) { i ->
            var a = (i + random.nextFloat() * 0.4f) * Tau / 22
            var r = 0.985f
            from(r, a)
            while (r > In + 0.04f) {
                r -= 0.03f + 0.04f * random.nextFloat()
                a += (random.nextFloat() - 0.5f) * 0.11f
                to(r.coerceAtLeast(In + 0.01f), a)
                // A crack off to one side.
                if (random.nextFloat() < 0.35f) {
                    val side = if (random.nextBoolean()) 1f else -1f
                    to(r - 0.02f, a + side * 0.07f)
                    from(r, a)
                }
            }
        }
        ring(0.82f)
    }
    return CircleArt(Color(0xFF1A2126), lines, line = Ice)
}

/** The plate's own strokes, at radius 1: the divided limb the wheel is turned by. */
class WheelPaths {
    private fun ticks(to: Float, pick: (Int) -> Boolean) = Path().apply {
        repeat(180) { i ->
            if (pick(i)) {
                val a = i * Tau / 180
                from(1.02f, a); to(to, a)
            }
        }
    }

    val fine = ticks(1.045f) { it % 5 != 0 }
    val mid = ticks(1.06f) { it % 5 == 0 && it % 15 != 0 }
    val long = ticks(1.085f) { it % 15 == 0 }
}

/**
 * Draws the way down as it looks from [depth], inside a plate of [radius] centred on [at].
 * [turn] is how far the wheel has been turned, in degrees: everything turns with it.
 */
fun DrawScope.drawDescent(arts: List<CircleArt>, plate: Path, at: Offset, radius: Float, depth: Float, turn: Float) {
    translate(at.x, at.y) {
        clipPath(plate) {
            drawCircle(Engraved.Pitch, radius, Offset.Zero)
            val first = depth.toInt()
            for (k in first..arts.size) {
                val size = Descent.scale(k, depth)
                // Too small to be more than a speck.
                if (size < 0.03f) break
                val r = radius * size
                if (k == arts.size) {
                    // Under the last circle there is only the dark.
                    drawCircle(Color.Black, r, Offset.Zero)
                    drawCircle(Ice.copy(alpha = 0.35f), r * 0.985f, Offset.Zero, style = Stroke(1.2f * density))
                    break
                }
                val art = arts[k]
                drawCircle(art.ground, r, Offset.Zero)
                // What is far below is only half seen.
                val seen = (0.3f + 0.7f * phase(size, 0.08f, 0.62f))
                rotate(turn * (1f + 0.04f * k), Offset.Zero) {
                    scale(r, r, Offset.Zero) {
                        art.marked?.let { drawPath(it, art.accent.copy(alpha = seen)) }
                        drawPath(art.lines, art.line.copy(alpha = 0.62f * seen), style = Stroke((0.55f + 0.6f * size.coerceAtMost(1f)) * density / r))
                        art.solid?.let { drawPath(it, art.line.copy(alpha = 0.8f * seen)) }
                    }
                }
                // The lip of the drop to the next one.
                drawCircle(Engraved.Bone.copy(alpha = 0.5f * seen), r * Descent.Shrink, Offset.Zero, style = Stroke(1.4f * density))
                drawCircle(
                    Brush.radialGradient(
                        0.86f to Color.Black.copy(alpha = 0f),
                        1f to Color.Black.copy(alpha = 0.55f),
                        center = Offset.Zero,
                        radius = r * Descent.Shrink,
                    ),
                    r * Descent.Shrink,
                    Offset.Zero,
                )
            }
            // It is darker the further down you look, and the walls close in at the edge.
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.8f),
                    0.42f to Color.Black.copy(alpha = 0.3f),
                    0.7f to Color.Black.copy(alpha = 0f),
                    0.9f to Color.Black.copy(alpha = 0f),
                    1f to Color.Black.copy(alpha = 0.5f),
                    center = Offset.Zero,
                    radius = radius,
                ),
                radius,
                Offset.Zero,
            )
        }
    }
}

/** What the pit gives off at [depth]: nothing much, then fire, then the cold. */
fun glowAt(depth: Float): Color {
    val dim = Engraved.Bone.copy(alpha = 0.07f)
    val fire = Ember.copy(alpha = 0.34f)
    val cold = Ice.copy(alpha = 0.22f)
    return when {
        depth < 4.5f -> dim
        depth < 7f -> lerp(dim, fire, phase(depth, 4.5f, 6.5f))
        else -> lerp(fire, cold, phase(depth, 8.1f, 9f))
    }
}
