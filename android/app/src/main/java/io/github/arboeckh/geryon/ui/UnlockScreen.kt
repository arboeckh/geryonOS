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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.delay

/** One app or site on the unlock grid, with what the policy says about it now. */
data class LockTile(val target: Target, val decision: Decision, val installed: Boolean, val grantStarted: Long? = null)

/** How long the prayer opens something for. */
val UnlockChoices = listOf(5, 10, 20, 30)

/**
 * The front door: everything that can be locked, as icons. Tapping a locked one starts the
 * prayer; tapping an unlocked one locks it again. Nothing is opened from here.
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
    val (installed, web) = tiles.partition { it.installed }

    Box(
        modifier.fillMaxSize().background(Sanctuary.Night),
    ) {
        // A soft light falling from above.
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, -size.width * 0.15f)
            val radius = size.width * 1.1f
            drawCircle(
                Brush.radialGradient(listOf(Sanctuary.Ember.copy(alpha = 0.32f), Color.Transparent), center, radius),
                radius,
                center,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                Column {
                    Text("Unlock", color = Sanctuary.Ivory, fontFamily = FontFamily.Serif, fontSize = 40.sp)
                    Text("Choose one, then say the prayer.", color = Sanctuary.Muted, fontSize = 15.sp)
                    if (tagName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tag: $tagName", color = Sanctuary.Gold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = onShowAll) { Text("Show all", color = Sanctuary.Muted) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    MinutesChoice(minutes, onMinutes)
                }
            }
            if (warning != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "warning") {
                    Text(
                        warning,
                        color = Sanctuary.GoldBright,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Sanctuary.Ember.copy(alpha = 0.22f))
                            .clickable(onClick = onWarning)
                            .padding(16.dp),
                    )
                }
            }

            var index = 0
            listOf("On this phone" to installed, "On the web" to web).forEach { (title, group) ->
                if (group.isEmpty()) return@forEach
                item(span = { GridItemSpan(maxLineSpan) }, key = "section-$title") {
                    Text(title.uppercase(), color = Sanctuary.Gold.copy(alpha = 0.8f), fontSize = 12.sp, letterSpacing = 2.sp)
                }
                val first = index
                index += group.size
                itemsIndexed(group, key = { _, tile -> tile.target.id }) { i, tile ->
                    Tile(tile, now, first + i, onPray, onLockAgain)
                }
            }

            if (tiles.any { it.decision.layer == Layer.Grant }) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "hint") {
                    Text(
                        "Tap an unlocked one to lock it again.",
                        color = Sanctuary.Muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun MinutesChoice(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Sanctuary.Dusk).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // A tag may ask for a length that is not one of the usual ones.
        (UnlockChoices + selected).distinct().sorted().forEach { choice ->
            val on = choice == selected
            Text(
                "$choice min",
                color = if (on) Sanctuary.Night else Sanctuary.Muted,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) Sanctuary.Gold else Color.Transparent)
                    .clickable { onSelect(choice) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun Tile(
    tile: LockTile,
    now: Long,
    index: Int,
    onPray: (Target) -> Unit,
    onLockAgain: (Target) -> Unit,
) {
    val unlocked = tile.decision.layer == Layer.Grant
    val locked = tile.decision.blocked
    val hard = tile.decision.layer == Layer.Hard

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(stiffness = 600f), label = "press")

    // Tiles rise into place one after another, once: not again when scrolled back into view.
    var entered by rememberSaveable { mutableStateOf(false) }
    val enter = remember { Animatable(if (entered) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (entered) return@LaunchedEffect
        delay(35L * index)
        enter.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        entered = true
    }

    Column(
        Modifier
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 40f
                scaleX = press
                scaleY = press
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                // Something no rule covers has nothing to unlock and nothing to lock again.
                enabled = !hard && (locked || unlocked),
                onClickLabel = if (locked) "Pray to unlock ${tile.target.name}" else "Lock ${tile.target.name} again",
                onClick = { if (locked) onPray(tile.target) else onLockAgain(tile.target) },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Sanctuary.Dusk)
                    .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(28.dp)),
            )
            TargetIcon(tile.target, 60.dp, dimmed = locked)

            if (unlocked) {
                // The ring drains as the time runs out.
                val until = tile.decision.until ?: now
                val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
                val left = ((until - now).toFloat() / total).coerceIn(0f, 1f)
                Canvas(Modifier.size(88.dp)) {
                    val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                    val inset = stroke.width / 2
                    drawArc(
                        color = Sanctuary.Gold,
                        startAngle = -90f,
                        sweepAngle = 360f * left,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - stroke.width, size.height - stroke.width),
                        style = stroke,
                    )
                }
            }
            if (locked) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape)
                        .background(Sanctuary.Night).padding(2.dp).clip(CircleShape).background(Sanctuary.Raised),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(GeryonIcons.Lock, contentDescription = "Locked", tint = Sanctuary.Gold, modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(tile.target.name, color = Sanctuary.Ivory, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
        Text(
            when {
                unlocked -> formatRemaining((tile.decision.until ?: now) - now)
                hard -> "Always locked"
                locked -> "Locked"
                else -> "Not blocked"
            },
            color = if (unlocked) Sanctuary.Gold else Sanctuary.Muted,
            fontSize = 11.sp,
            lineHeight = 12.sp,
        )
    }
}

@Preview(heightDp = 800)
@Composable
private fun UnlockScreenPreview() {
    val t = SampleData.catalog.targets
    SanctuaryTheme {
        UnlockScreen(
            tiles = listOf(
                LockTile(t[0], Decision(false, Layer.Grant, "youtube", "YouTube", SampleData.NOW + 300_000), true, SampleData.NOW - 300_000),
                LockTile(t[1], Decision(true, Layer.Base, "base", "Base"), true),
                LockTile(t[2], Decision(true, Layer.Base, "base", "Base"), false),
                LockTile(t[3], Decision.Allowed, false),
            ),
            minutes = 10,
            now = SampleData.NOW,
            onMinutes = {},
            onPray = {},
            onLockAgain = {},
        )
    }
}
