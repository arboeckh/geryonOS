package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import androidx.compose.ui.unit.min
import kotlin.math.sin

/** Where on a circle its apps stand: half way across it, as a share of its outer radius. */
private const val Ledge = (1f + Descent.Shrink) / 2f

/**
 * The way down. You come in at the dark wood, standing over the mouth of the pit, and the only
 * way on is to turn the wheel: clockwise, and each circle comes up round you in turn, with what
 * is held there standing on it; the worse a thing is, the further you turn to reach it. Tapping
 * one brings the light down for the prayer, as it always did; tapping a risen one casts it down.
 *
 * [turn] is how far the wheel has been turned, in degrees. It belongs to the caller so that the
 * place is kept while the prayer is said.
 */
@Composable
fun DescentScreen(
    tiles: List<LockTile>,
    turn: MutableFloatState,
    minutes: Int,
    now: Long,
    onMinutes: (Int) -> Unit,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val here by remember { derivedStateOf { Descent.nearest(turn.floatValue) } }
    val standing = remember(tiles) { tiles.groupBy { circleOf(it.target) } }

    // Coming in: the dark thins and the pit is there.
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(900)) }

    // Each new circle is felt as it comes up.
    LaunchedEffect(Unit) {
        snapshotFlow { here }.drop(1).collect { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
    }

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

    Box(
        modifier.fillMaxSize().drawBehind {
            drawPaper(Engraved.Pitch)
            val depth = Descent.depth(turn.floatValue)
            // What comes up out of the pit lights the whole page a little.
            val glow = glowAt(depth)
            val from = Offset(size.width / 2, size.height * 0.5f)
            drawCircle(
                Brush.radialGradient(0f to glow, 1f to glow.copy(alpha = 0f), center = from, radius = size.width * 0.95f),
                size.width * 0.95f,
                from,
                alpha = arrival.value,
            )
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            // On a tablet on its side, the wheel is small enough to leave the words above and below it on the page.
            val wheelWidth = (maxHeight - WheelRoom).coerceIn(260.dp, 560.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp)
                    .graphicsLayer { alpha = arrival.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    Modifier.graphicsLayer { alpha = 1f - light.value * 2f },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(14.dp))
                    AnimatedContent(
                        targetState = here,
                        transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
                        label = "circle",
                    ) { circle ->
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (circle == Circle.Wood) "The way down" else "Circle ${circle.numeral}",
                                style = type.labelMedium,
                                color = Ember,
                            )
                            Text(circle.title, style = type.displaySmall, color = Engraved.Bone, textAlign = TextAlign.Center)
                            OrnamentRule(Modifier.padding(top = 6.dp, bottom = 10.dp).widthIn(max = 260.dp), color = Engraved.Bone, mark = Ember)
                            Text(
                                circle.line,
                                style = type.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = Engraved.Bone.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Wheel(
                    standing = standing,
                    turn = turn,
                    now = now,
                    onPray = answer,
                    onLockAgain = onLockAgain,
                    modifier = Modifier.padding(vertical = 10.dp).widthIn(max = wheelWidth),
                )

                Column(
                    Modifier.graphicsLayer { alpha = 1f - light.value * 2f },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Depth(here)
                    Spacer(Modifier.height(12.dp))
                    MinutesChoice(minutes, onMinutes, ink = Engraved.Bone, faded = Engraved.Bone.copy(alpha = 0.6f), mark = Ember)
                    Spacer(Modifier.height(12.dp))
                    val held = standing[here].orEmpty()
                    val risen = risenOf(held).firstOrNull()
                    Text(
                        when {
                            here == Circle.Wood -> "Turn the wheel to the left to go down."
                            risen != null -> "${risen.target.name} is risen · ${formatRemaining((risen.decision.until ?: now) - now)}. Tap it to cast it down."
                            held.isNotEmpty() -> "Tap one, and say the prayer."
                            here == Circle.Treachery -> "Nothing here can be raised."
                            else -> "None of yours are held here. Go on down."
                        },
                        style = type.titleSmall,
                        fontStyle = FontStyle.Italic,
                        color = if (risen != null) Ember else Engraved.Bone,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    )
                    QuietButton("Return to the light", onLeave, color = Engraved.Bone.copy(alpha = 0.7f))
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        Canvas(Modifier.fillMaxSize()) { drawFallingLight(light.value) }
    }
}

/** The height the words above and below the wheel take. */
private val WheelRoom = 390.dp

/** How far down you are: a mark for the wood and one for each circle, the one you stand on in red. */
@Composable
private fun Depth(here: Circle) {
    val at by animateFloatAsState(here.ordinal.toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "depth")
    Canvas(
        Modifier.size(width = 190.dp, height = 12.dp).semantics {
            contentDescription = if (here == Circle.Wood) "At the top" else "Circle ${here.ordinal} of ${Descent.Bottom}"
        },
    ) {
        val step = size.width / Descent.Bottom
        for (i in 0..Descent.Bottom) {
            val passed = i <= here.ordinal
            drawLozenge(Offset(i * step, center.y), 2.5.dp.toPx(), Engraved.Bone.copy(alpha = if (passed) 0.85f else 0.28f))
        }
        drawLozenge(Offset(at * step, center.y), 4.5.dp.toPx(), Ember)
    }
}

/** The plate and its divided limb. Dragging round it turns it; letting go, it comes to rest on a circle. */
@Composable
private fun Wheel(
    standing: Map<Circle, List<LockTile>>,
    turn: MutableFloatState,
    now: Long,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val arts = remember { circleArts() }
    val limb = remember { WheelPaths() }
    val elapsed = rememberElapsed()

    val settling = remember { Settling() }
    fun settle(to: Float) {
        settling.job?.cancel()
        settling.job = scope.launch {
            animate(turn.floatValue, to, animationSpec = spring(dampingRatio = 0.8f, stiffness = 90f)) { value, _ -> turn.floatValue = value }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics {
                contentDescription = "The wheel"
                customActions = listOf(
                    CustomAccessibilityAction("Go down a circle") {
                        settle(Descent.clamp(Descent.restingTurn(turn.floatValue) + Descent.TurnPerCircle)); true
                    },
                    CustomAccessibilityAction("Go up a circle") {
                        settle(Descent.clamp(Descent.restingTurn(turn.floatValue) - Descent.TurnPerCircle)); true
                    },
                )
            }
            .pointerInput(Unit) {
                val centre = Offset(size.width / 2f, size.height / 2f)
                val dead = size.width * 0.07f
                detectDragGestures(
                    onDragStart = { settling.job?.cancel() },
                    onDragEnd = { settle(Descent.restingTurn(turn.floatValue)) },
                    onDragCancel = { settle(Descent.restingTurn(turn.floatValue)) },
                ) { change, _ ->
                    val before = change.previousPosition - centre
                    val after = change.position - centre
                    // Too near the middle, a hair's movement is half a turn.
                    if (before.getDistance() > dead && after.getDistance() > dead) {
                        val swept = atan2(before.x * after.y - before.y * after.x, before.x * after.x + before.y * after.y)
                        val was = turn.floatValue
                        val next = Descent.clamp(was + swept * 180f / PI.toFloat())
                        turn.floatValue = next
                        // A tick under the thumb for every division of the limb that goes by.
                        if (floor(was / 15f) != floor(next / 15f)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val side = maxWidth
        // The limb takes the outside tenth of the square; the plate is everything inside it.
        val plateShare = 0.9f

        Box(
            Modifier.fillMaxSize().drawWithCache {
                val outer = size.minDimension / 2
                val radius = outer * plateShare
                val plate = Path().apply { addOval(Rect(Offset.Zero, radius)) }
                onDrawBehind {
                    val turned = turn.floatValue
                    val depth = Descent.depth(turned)
                    // Never quite still: the pit breathes round a little even when the wheel is let go.
                    drawDescent(arts, plate, center, radius, depth, turned + elapsed.value * 0.0012f)

                    translate(center.x, center.y) {
                        val tone = Engraved.Bone.copy(alpha = 0.8f)
                        drawCircle(tone, radius, Offset.Zero, style = Stroke(1.5.dp.toPx()))
                        drawCircle(tone, radius * 1.02f, Offset.Zero, style = Stroke(0.75.dp.toPx()))
                        drawCircle(tone.copy(alpha = 0.5f), outer - 1.dp.toPx(), Offset.Zero, style = Stroke(1.dp.toPx()))
                        rotate(turned, Offset.Zero) {
                            scale(radius, radius, Offset.Zero) {
                                drawPath(limb.fine, tone.copy(alpha = 0.45f), style = Stroke(0.75.dp.toPx() / radius))
                                drawPath(limb.mid, tone.copy(alpha = 0.7f), style = Stroke(1.dp.toPx() / radius))
                                drawPath(limb.long, tone, style = Stroke(1.5.dp.toPx() / radius))
                            }
                        }
                        // The index the limb is read against.
                        drawLozenge(Offset(0f, -radius * 1.055f), 5.dp.toPx(), Ember)

                        // In the wood, a hand to show which way the wheel goes.
                        val hint = (1f - depth * 2.5f).coerceIn(0f, 1f)
                        if (hint > 0f) {
                            val sweep = (elapsed.value % 2_400f) / 2_400f
                            val r = radius * 0.5f
                            val head = -90f + 30f + 80f * easeInOut(sweep)
                            val fade = hint * sin(sweep * PI.toFloat())
                            drawArc(
                                color = Engraved.Bone.copy(alpha = 0.75f * fade),
                                startAngle = head - 62f,
                                sweepAngle = 62f,
                                useCenter = false,
                                topLeft = Offset(-r, -r),
                                size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
                                style = Stroke(2.dp.toPx()),
                            )
                            val a = head * PI.toFloat() / 180f
                            val tip = Offset(r * cos(a), r * sin(a))
                            val along = Offset(-sin(a), cos(a))
                            val out = Offset(cos(a), sin(a))
                            val barb = 9.dp.toPx()
                            drawLine(Engraved.Bone.copy(alpha = 0.75f * fade), tip, tip - along * barb + out * barb * 0.6f, 2.dp.toPx())
                            drawLine(Engraved.Bone.copy(alpha = 0.75f * fade), tip, tip - along * barb - out * barb * 0.6f, 2.dp.toPx())
                        }
                    }
                }
            },
        )

        val icon = min(58.dp, side * 0.155f)
        standing.forEach { (circle, held) ->
            held.forEachIndexed { i, tile ->
                Held(
                    tile = tile,
                    now = now,
                    reachable = { Descent.withinReach(circle.ordinal, Descent.depth(turn.floatValue)) },
                    onPray = onPray,
                    onLockAgain = onLockAgain,
                    modifier = Modifier.size(icon).graphicsLayer {
                        val turned = turn.floatValue
                        val depth = Descent.depth(turned)
                        val size = Descent.scale(circle.ordinal, depth)
                        // They stand evenly round their circle, the first at the top when you arrive,
                        // and are carried round with the wheel as it turns.
                        val angle = (-90f + i * 360f / held.size + (turned - circle.ordinal * Descent.TurnPerCircle)) * PI.toFloat() / 180f
                        val r = side.toPx() / 2 * plateShare * Ledge * size
                        translationX = r * cos(angle)
                        translationY = r * sin(angle)
                        val s = size.coerceAtMost(1.35f)
                        scaleX = s
                        scaleY = s
                        // Gone as their circle slides out past the edge; dim while still far below.
                        alpha = when {
                            size > 1f -> 1f - phase(size, 1.12f, 1.3f)
                            size < 0.12f -> 0f
                            else -> 0.25f + 0.75f * phase(size, 0.3f, 0.95f)
                        }
                    },
                )
            }
        }
    }
}

/** The wheel coming to rest, so that a new touch can stop it. */
private class Settling(var job: Job? = null)

/** One held app, standing on its circle. Only those on the circle you have come to can be touched. */
@Composable
private fun Held(
    tile: LockTile,
    now: Long,
    reachable: () -> Boolean,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
    modifier: Modifier = Modifier,
) {
    val risen = tile.decision.layer == Layer.Grant
    val locked = tile.decision.blocked
    val hard = tile.decision.layer == Layer.Hard
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
    val blood by animateFloatAsState(if (risen) 1f else 0f, tween(700), label = "blood")
    val state = when {
        risen -> "unlocked, ${formatRemaining((tile.decision.until ?: now) - now)} left"
        hard -> "always locked"
        locked -> "locked"
        else -> "not blocked"
    }

    Box(
        modifier
            .semantics { contentDescription = "${tile.target.name}, $state, in ${circleOf(tile.target).title}" }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !hard && (locked || risen),
                role = Role.Button,
                onClickLabel = if (locked) "Pray to unlock ${tile.target.name}" else "Lock ${tile.target.name} again",
                onClick = {
                    // What is still below you, or already behind, is out of reach.
                    if (reachable()) {
                        if (locked) onPray(tile.target) else onLockAgain(tile.target)
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val until = tile.decision.until ?: now
        val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
        val left = if (risen) ((until - now).toFloat() / total).coerceIn(0f, 1f) else 0f
        Medallion(
            blood = blood,
            timeLeft = left,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = press
                scaleY = press
            },
        ) { size -> TargetIcon(tile.target, size * 0.68f, dimmed = locked) }
    }
}

@Preview(heightDp = 860)
@Composable
private fun DescentScreenPreview() {
    val t = SampleData.catalog.targets
    GeryonTheme {
        DescentScreen(
            tiles = listOf(
                LockTile(t[0], Decision(false, Layer.Grant, "youtube", "YouTube", SampleData.NOW + 300_000), SampleData.NOW - 300_000),
                LockTile(t[1], Decision(true, Layer.Base, "base", "Base")),
                LockTile(t[2], Decision(true, Layer.Base, "base", "Base")),
                LockTile(t[3], Decision(true, Layer.Base, "base", "Base")),
            ),
            turn = remember { mutableFloatStateOf(3 * Descent.TurnPerCircle) },
            minutes = 10,
            now = SampleData.NOW,
            onMinutes = {},
            onPray = {},
            onLockAgain = {},
            onLeave = {},
        )
    }
}
