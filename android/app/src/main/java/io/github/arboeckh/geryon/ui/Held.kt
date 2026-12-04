package io.github.arboeckh.geryon.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Target

// What the held apps are made of, wherever they are shown.

/** One held app or site, with what the policy says about it now. */
data class LockTile(val target: Target, val decision: Decision, val grantStarted: Long? = null)

/** How long the prayer opens something for. */
val UnlockChoices = listOf(5, 10, 20, 30)

/** 5 · 10 · 20 · 30: the chosen length is inked, with a red mark that slides under it. */
@Composable
internal fun MinutesChoice(
    selected: Int,
    onSelect: (Int) -> Unit,
    ink: Color = Engraved.Ink,
    faded: Color = Engraved.Faded,
    mark: Color = Engraved.Red,
) {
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
                val strength by animateFloatAsState(if (on) 1f else 0.42f, tween(250), label = "ink")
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
                        color = ink.copy(alpha = ink.alpha * strength),
                    )
                }
            }
        }
        Box(Modifier.width(cell * choices.size)) {
            Canvas(Modifier.offset(x = at).size(cell, 8.dp)) { drawLozenge(center, 3.5.dp.toPx(), mark) }
        }
        Text("minutes", style = MaterialTheme.typography.labelSmall, color = faded)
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
