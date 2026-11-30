package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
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
    return ring(outer, PitShape.Rim / 2) + ring(count - outer, 0.22f)
}

/**
 * The whole app, nearly: everything that can be locked, standing round the pit. Tapping a held
 * one brings the light down for the prayer; tapping a risen (unlocked) one casts it down again.
 * Nothing is opened here.
 *
 * [summons] goes up each time a tag calls the circle: it then turns in from far off.
 */
@Composable
fun UnlockScreen(
    tiles: List<LockTile>,
    minutes: Int,
    now: Long,
    onMinutes: (Int) -> Unit,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    onWards: () -> Unit,
    modifier: Modifier = Modifier,
    summons: Int = 0,
    /** Something that should be guarding the phone isn't. */
    wardsDown: Boolean = false,
    /** What the last tag did, shown for a moment. */
    notice: String? = null,
    /** Set when a tag that offers only some of the apps opened this screen. */
    tagName: String? = null,
    onShowAll: () -> Unit = {},
) {
    val type = MaterialTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val risen = tiles.filter { it.decision.layer == Layer.Grant }.sortedBy { it.decision.until }

    // The prayer is light: it comes down over the pit and covers it, and is said in that light.
    val light = remember { Animatable(0f) }
    val answer = { target: Target ->
        if (light.value == 0f && !light.isRunning) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            scope.launch {
                light.animateTo(1f, tween(1_050, easing = CubicBezierEasing(0.5f, 0f, 0.7f, 1f)))
                onPray(target)
            }
        }
    }

    Box(modifier.fillMaxSize().paper()) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                Modifier.graphicsLayer { alpha = 1f - light.value * 2f },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(18.dp))
                Text("Malebolge", style = type.displaySmall)
                OrnamentRule(Modifier.padding(top = 6.dp, bottom = 10.dp).widthIn(max = 260.dp))
                Text(
                    "Choose what you would raise from the pit.",
                    style = type.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = Engraved.Faded,
                    textAlign = TextAlign.Center,
                )
                if (tagName != null) {
                    Text(
                        "By the tag “$tagName”. Show all",
                        style = type.bodySmall,
                        color = Engraved.Red,
                        modifier = Modifier.clickable(onClickLabel = "Show all apps", onClick = onShowAll).padding(8.dp),
                    )
                }
            }

            Pit(
                tiles = tiles,
                now = now,
                summons = summons,
                onPray = answer,
                onLockAgain = onLockAgain,
                modifier = Modifier.padding(vertical = 12.dp).widthIn(max = 440.dp),
            )

            Column(
                Modifier.graphicsLayer { alpha = 1f - light.value * 2f },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MinutesChoice(minutes, onMinutes)
                Spacer(Modifier.height(14.dp))
                val first = risen.firstOrNull()
                val status = when {
                    notice != null -> StatusLine(notice, notice)
                    first != null -> StatusLine(
                        first.target.id,
                        "${first.target.name} is risen · ${formatRemaining((first.decision.until ?: now) - now)}",
                    )
                    else -> StatusLine(null, null)
                }
                AnimatedContent(
                    targetState = status,
                    transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(250)) },
                    // The countdown changes every second; only a change of subject is animated.
                    contentKey = { it.subject },
                    label = "status",
                ) { line ->
                    Text(
                        line.text ?: "All are held below.",
                        style = type.titleMedium,
                        fontStyle = FontStyle.Italic,
                        color = if (line.text == null) Engraved.Ink else Engraved.Red,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    when {
                        risen.size > 1 -> "and ${risen.size - 1} more. Tap a red one to cast it down."
                        risen.isNotEmpty() -> "Tap it to cast it down."
                        else -> "Tap one, and say the prayer."
                    },
                    style = type.bodySmall,
                    color = Engraved.Faded,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                WardsLink(wardsDown, onWards)
                Spacer(Modifier.height(4.dp))
            }
        }

        }

        // The light coming down over everything.
        Canvas(Modifier.fillMaxSize()) {
            val d = light.value
            if (d > 0f) {
                val from = Offset(size.width / 2, -size.height * 0.12f)
                val reach = hypot(size.width / 2, size.height * 1.12f) * 1.3f * d
                drawRays(from, reach * 0.5f, reach * 1.6f, Engraved.Bone, count = 96, turn = 3f * d, stroke = 2.dp.toPx())
                drawCircle(
                    Brush.radialGradient(0f to Engraved.Bone, 0.66f to Engraved.Bone, 1f to Engraved.Bone.copy(alpha = 0f), center = from, radius = reach),
                    reach,
                    from,
                )
                // By the end there is nothing else.
                drawRect(Engraved.Bone.copy(alpha = easeIn(phase(d, 0.7f, 1f), 2f)))
            }
        }
    }
}

/** The line under the pit. Only a change of [subject] is worth an animation. */
private data class StatusLine(val subject: String?, val text: String?)

/** The one way out of the circle: to the wards and the tags. Red when something is down. */
@Composable
private fun WardsLink(down: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ).heightIn(min = 48.dp).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (down) {
            Text(
                "The wards are down: apps aren't being locked.",
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = Engraved.Red,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            if (down) "Raise them" else "Wards & tags",
            style = MaterialTheme.typography.labelMedium,
            color = if (down) Engraved.Red else Engraved.Faded,
        )
    }
}

/** 5 · 10 · 20 · 30: the chosen length is inked, with a red mark that slides under it. */
@Composable
private fun MinutesChoice(selected: Int, onSelect: (Int) -> Unit) {
    // A tag may ask for a length that is not one of the usual ones.
    val choices = (UnlockChoices + selected).distinct().sorted()
    val cell = 52.dp
    val at by animateDpAsState(
        cell * choices.indexOf(selected),
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "mark",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            choices.forEach { choice ->
                val on = choice == selected
                val ink by animateFloatAsState(if (on) 1f else 0.42f, tween(250), label = "ink")
                Box(
                    Modifier
                        .size(cell, 44.dp)
                        .selectable(
                            selected = on,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(choice) },
                        )
                        .semantics { contentDescription = "$choice minutes" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$choice",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Engraved.Ink.copy(alpha = ink),
                    )
                }
            }
        }
        Box(Modifier.width(cell * choices.size)) {
            Canvas(Modifier.offset(x = at).size(cell, 8.dp)) { drawLozenge(center, 3.5.dp.toPx(), Engraved.Red) }
        }
        Text("minutes", style = MaterialTheme.typography.labelSmall, color = Engraved.Faded)
    }
}

/** The engraved funnel, slowly turning, with the icons standing round its rim. */
@Composable
private fun Pit(
    tiles: List<LockTile>,
    now: Long,
    summons: Int,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    // 0 → 1 as the circle arrives. A tag turns it in from far off; opening the app just settles it.
    val arrival = remember { Animatable(0f) }
    val called = summons > 0
    LaunchedEffect(summons) {
        arrival.snapTo(0f)
        arrival.animateTo(1f, tween(if (called) 2_600 else 1_500, easing = LinearEasing))
        if (called) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val drift = rememberPitDrift()

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        val side = maxWidth
        val slots = pitSlots(tiles.size)
        val rimCount = min(tiles.size, PitRim).coerceAtLeast(1)
        val icon = min(60.dp, side * (2f * PI.toFloat() * PitShape.Rim / 2 / rimCount * 0.80f))

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // The body of the circle is in place by two thirds of the way; the rest is the icons.
                    val body = easeOut(phase(arrival.value, 0f, 0.68f), 4f)
                    cameraDistance = 16f * density
                    if (called) {
                        // Lying flat and far away, it spins up to face you and slows to a stop.
                        rotationX = 64f * (1f - body)
                        rotationZ = -250f * (1f - body)
                        translationY = size.height * 0.22f * (1f - body)
                    } else {
                        rotationZ = -30f * (1f - body)
                    }
                    val s = mix(if (called) 0.42f else 0.9f, 1f, body)
                    scaleX = s
                    scaleY = s
                    alpha = phase(arrival.value, 0f, if (called) 0.14f else 0.25f)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.fillMaxSize().drawWithCache {
                    val paths = PitPaths(size.minDimension / 2)
                    onDrawBehind {
                        // Each ledge winds in from further round than the one above it, and they
                        // come to rest one after another, outermost first.
                        val a = arrival.value
                        val wind = if (called) 1f else 0.3f
                        drawPit(
                            paths,
                            limbTurn = 120f * wind * (1f - easeOut(phase(a, 0f, 0.6f), 3f)),
                            ledgeTurn = { k ->
                                val settle = easeOut(phase(a, 0f, 0.62f + 0.05f * k), 3f)
                                driftTurn(k, drift.value) - (140f + 70f * k) * wind * (1f - settle)
                            },
                        )
                    }
                },
            )

            tiles.forEachIndexed { i, tile ->
                val slot = slots[i]
                Soul(
                    tile = tile,
                    now = now,
                    onPray = onPray,
                    onLockAgain = onLockAgain,
                    modifier = Modifier
                        .size(icon)
                        .graphicsLayer {
                            // They climb out of the well and round onto the rim, one after another.
                            val from = if (called) 0.46f else 0.3f
                            val p = phase(arrival.value, from + i * 0.022f, from + 0.26f + i * 0.022f)
                            val climb = easeOut(p, 3f)
                            val r = side.toPx() * mix(PitShape.Well / 2, slot.radius, climb)
                            val angle = slot.angle - 1.1f * (1f - climb)
                            translationX = r * cos(angle)
                            translationY = r * sin(angle)
                            val s = if (p <= 0f) 0f else mix(0.3f, 1f, overshoot(p))
                            scaleX = s
                            scaleY = s
                            alpha = phase(p, 0f, 0.4f)
                        },
                )
            }
        }
    }
}

/** One app's medallion on the rim. */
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
    val press by animateFloatAsState(
        if (pressed) 0.86f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "press",
    )
    // The red comes up through the paper when it rises, and drains out when it is cast down.
    val blood by animateFloatAsState(if (risen) 1f else 0f, tween(700), label = "blood")

    val state = when {
        risen -> "unlocked, ${formatRemaining((tile.decision.until ?: now) - now)} left"
        hard -> "always locked"
        locked -> "locked"
        else -> "not blocked"
    }

    Box(
        modifier
            .graphicsLayer {
                scaleX = press
                scaleY = press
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
        val until = tile.decision.until ?: now
        val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
        val left = if (risen) ((until - now).toFloat() / total).coerceIn(0f, 1f) else 0f
        Medallion(blood = blood, timeLeft = left, modifier = Modifier.fillMaxSize()) { size ->
            TargetIcon(tile.target, size * 0.68f, dimmed = locked)
        }
    }
}

/**
 * A struck disc: paper (or, [blood] = 1, red) inside an ink ring with a hairline within it.
 * [timeLeft] draws the ring outside that drains as a grant runs out.
 */
@Composable
fun Medallion(
    blood: Float,
    modifier: Modifier = Modifier,
    timeLeft: Float = 0f,
    content: @Composable (size: Dp) -> Unit,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Engraved.Paper, r)
            if (blood > 0f) drawCircle(Engraved.Red.copy(alpha = blood), r)
            drawCircle(Engraved.Ink, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            val hair = if (blood > 0.5f) Engraved.Bone else Engraved.Ink
            drawCircle(hair.copy(alpha = 0.55f), r - 4.5.dp.toPx(), style = Stroke(0.75.dp.toPx()))
            if (timeLeft > 0f) {
                val gap = 4.dp.toPx()
                drawArc(
                    color = Engraved.Red,
                    startAngle = -90f,
                    sweepAngle = 360f * timeLeft,
                    useCenter = false,
                    topLeft = Offset(-gap, -gap),
                    size = Size(size.width + 2 * gap, size.height + 2 * gap),
                    style = Stroke(2.5.dp.toPx()),
                )
            }
        }
        content(min(maxWidth, maxHeight))
    }
}

@Preview(heightDp = 860)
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
            onWards = {},
        )
    }
}
