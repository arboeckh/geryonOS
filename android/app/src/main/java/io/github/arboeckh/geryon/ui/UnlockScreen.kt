package io.github.arboeckh.geryon.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** One app or site in the pit, with what the policy says about it now. */
data class LockTile(val target: Target, val decision: Decision, val grantStarted: Long? = null)

/** How long the prayer opens something for. */
val UnlockChoices = listOf(5, 10, 20, 30)

/** Where an icon stands: [radius] as a share of the pit's width, [angle] in radians. */
data class PitSlot(val radius: Float, val angle: Float)

/** How many icons the outer rim holds before a second, inner circle is started. */
const val PitRim = 12

/** Places [count] icons evenly round the rim, the first at the top; any overflow goes deeper. */
fun pitSlots(count: Int): List<PitSlot> {
    val outer = min(count, PitRim)
    fun ring(n: Int, radius: Float) = List(n) { PitSlot(radius, (it * 2 * PI / n - PI / 2).toFloat()) }
    return ring(outer, 0.40f) + ring(count - outer, 0.22f)
}

/**
 * The front door: everything that can be locked, standing round the pit. Tapping a held one
 * starts the prayer; tapping a risen (unlocked) one casts it down again. Nothing is opened here.
 */
@Composable
fun UnlockScreen(
    tiles: List<LockTile>,
    minutes: Int,
    now: Long,
    onMinutes: (Int) -> Unit,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
    warning: String? = null,
    onWarning: () -> Unit = {},
    /** Set when a grant tag opened this screen. */
    tagName: String? = null,
    onShowAll: () -> Unit = {},
) {
    val type = MaterialTheme.typography
    val risen = tiles.filter { it.decision.layer == Layer.Grant }.sortedBy { it.decision.until }

    Column(
        modifier.fillMaxSize().background(Engraved.Paper).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Malebolge", style = type.displaySmall)
        DoubleRule(Modifier.padding(top = 2.dp, bottom = 10.dp))
        Text(
            "Choose what you would raise from the pit.",
            style = type.bodyMedium,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
        )
        if (tagName != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tag: $tagName", style = type.bodyMedium, color = Engraved.Red)
                TextButton(onClick = onShowAll) { Text("Show all") }
            }
        }
        Spacer(Modifier.height(12.dp))
        MinutesChoice(minutes, onMinutes)
        if (warning != null) {
            Plate(Modifier.padding(top = 12.dp), color = Engraved.Red, onClick = onWarning) {
                Text(warning, style = type.bodyMedium, color = Engraved.Red, modifier = Modifier.padding(14.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        Pit(tiles, now, onPray, onLockAgain, Modifier.widthIn(max = 440.dp))
        Spacer(Modifier.height(16.dp))

        if (risen.isEmpty()) {
            Text("All are held below.", style = type.titleMedium, fontStyle = FontStyle.Italic)
        }
        risen.forEach {
            Text(
                "${it.target.name} is risen, ${formatRemaining((it.decision.until ?: now) - now)} remaining",
                style = type.titleMedium,
                fontStyle = FontStyle.Italic,
                color = Engraved.Red,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (risen.isEmpty()) "Tap one and say the prayer." else "Red ones are loose. Tap one to cast it down.",
            style = type.bodySmall,
            color = Engraved.Faded,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MinutesChoice(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.border(1.dp, Engraved.Ink)) {
        // A tag may ask for a length that is not one of the usual ones.
        (UnlockChoices + selected).distinct().sorted().forEach { choice ->
            val on = choice == selected
            Box(
                Modifier
                    .background(if (on) Engraved.Ink else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onSelect(choice) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$choice min",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (on) Engraved.Bone else Engraved.Ink,
                )
            }
        }
    }
}

/** The engraved funnel, with the icons standing round its rim. */
@Composable
private fun Pit(
    tiles: List<LockTile>,
    now: Long,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
) {
    // They climb up out of the dark once, when the screen first shows.
    val climb = remember { Animatable(0f) }
    LaunchedEffect(Unit) { climb.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        val side = maxWidth
        val slots = pitSlots(tiles.size)
        val rimCount = min(tiles.size, PitRim).coerceAtLeast(1)
        val icon = min(58.dp, side * (2f * PI.toFloat() * 0.40f / rimCount * 0.80f))

        Canvas(Modifier.fillMaxSize()) { drawPit() }

        tiles.forEachIndexed { i, tile ->
            val slot = slots[i]
            val depth = slot.radius * (0.35f + 0.65f * climb.value)
            Soul(
                tile = tile,
                now = now,
                onPray = onPray,
                onLockAgain = onLockAgain,
                modifier = Modifier
                    .offset(x = side * (depth * cos(slot.angle)), y = side * (depth * sin(slot.angle)))
                    .graphicsLayer {
                        alpha = climb.value
                        val s = 0.5f + 0.5f * climb.value
                        scaleX = s
                        scaleY = s
                    }
                    .size(icon),
            )
        }
    }
}

/** Concentric ledges and cross-hatching down to a black centre, as an engraver would cut it. */
private fun DrawScope.drawPit() {
    val radius = size.minDimension / 2
    var r = radius
    while (r > radius * 0.2f) {
        drawCircle(Engraved.Ink.copy(alpha = 0.75f), r, style = Stroke(1.dp.toPx()))
        r -= 6.dp.toPx()
    }
    val circle = Path().apply { addOval(Rect(center, radius)) }
    clipPath(circle) {
        var x = -size.height
        while (x < size.width) {
            drawLine(Engraved.Ink.copy(alpha = 0.28f), Offset(x, 0f), Offset(x + size.height, size.height), 1.dp.toPx())
            x += 5.dp.toPx()
        }
    }
    drawCircle(Brush.radialGradient(0.5f to Color(0xFF050403), 0.8f to Engraved.Ink, 1f to Color.Transparent, center = center, radius = radius * 0.44f), radius * 0.44f)
    drawCircle(Engraved.Ink, radius, style = Stroke(3.dp.toPx()))
}

@Composable
private fun Soul(
    tile: LockTile,
    now: Long,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
) {
    val risen = tile.decision.layer == Layer.Grant
    val locked = tile.decision.blocked
    val hard = tile.decision.layer == Layer.Hard

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(stiffness = 600f), label = "press")

    val state = when {
        risen -> "unlocked, ${formatRemaining((tile.decision.until ?: now) - now)} left"
        hard -> "always locked"
        locked -> "locked"
        else -> "not blocked"
    }

    Box(
        modifier
            .graphicsLayer {
                scaleX *= press
                scaleY *= press
            }
            .semantics { contentDescription = "${tile.target.name}, $state" }
            .clickable(
                interactionSource = interaction,
                indication = null,
                // Something no rule covers has nothing to unlock and nothing to lock again.
                enabled = !hard && (locked || risen),
                role = Role.Button,
                onClickLabel = if (locked) "Pray to unlock ${tile.target.name}" else "Lock ${tile.target.name} again",
                onClick = { if (locked) onPray(tile.target) else onLockAgain(tile.target) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(if (risen) Engraved.Red else Engraved.Paper)
                .border(2.dp, Engraved.Ink, CircleShape),
        )
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TargetIcon(tile.target, maxWidth * 0.7f, dimmed = locked)
        }
        if (risen) {
            // The red ring outside drains as the time runs out.
            val until = tile.decision.until ?: now
            val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
            val left = ((until - now).toFloat() / total).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxSize()) {
                val gap = 4.dp.toPx()
                drawArc(
                    color = Engraved.Red,
                    startAngle = -90f,
                    sweepAngle = 360f * left,
                    useCenter = false,
                    topLeft = Offset(-gap, -gap),
                    size = Size(size.width + 2 * gap, size.height + 2 * gap),
                    style = Stroke(3.dp.toPx()),
                )
            }
        }
    }
}

@Preview(heightDp = 800)
@Composable
private fun UnlockScreenPreview() {
    val t = SampleData.catalog.targets
    GeryonTheme {
        UnlockScreen(
            tiles = listOf(
                LockTile(t[0], Decision(false, Layer.Grant, "youtube", "YouTube", SampleData.NOW + 300_000), SampleData.NOW - 300_000),
                LockTile(t[1], Decision(true, Layer.Base, "base", "Base")),
                LockTile(t[2], Decision(true, Layer.Base, "base", "Base")),
                LockTile(t[3], Decision.Allowed),
            ),
            minutes = 10,
            now = SampleData.NOW,
            onMinutes = {},
            onPray = {},
            onLockAgain = {},
        )
    }
}
