package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The two rules, one heavy and one fine, that close a heading in an old book. */
@Composable
fun DoubleRule(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Engraved.Ink))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Engraved.Ink))
    }
}

/** A screen's heading: centred small capitals over a double rule, with optional back and actions. */
@Composable
fun EngravedHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth().background(Engraved.Paper).statusBarsPadding().padding(horizontal = 20.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(GeryonIcons.Back, contentDescription = "Back")
                }
            }
            Text(
                title,
                style = if (onBack == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = if (onBack == null) 0.dp else 64.dp),
            )
            Row(Modifier.align(Alignment.CenterEnd)) { actions() }
        }
        DoubleRule()
    }
}

/** A bordered panel. [framed] adds the second, outer line that marks the important one. */
@Composable
fun Plate(
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    color: Color = Engraved.Ink,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var m = modifier.fillMaxWidth()
    if (framed) m = m.border(1.dp, color).padding(3.dp)
    m = m.border(if (framed) 2.dp else 1.dp, color)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m, content = content)
}

private val Square = RoundedCornerShape(0.dp)

/** The main thing to do: a solid block of ink. */
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Engraved.Ink,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = Square,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Engraved.Bone),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text) }
}

/** A lesser action: an outlined box. */
@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = Square,
        border = BorderStroke(2.dp, if (enabled) Engraved.Ink else Engraved.Faded.copy(alpha = 0.4f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Engraved.Ink),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text) }
}

/** The bottom tabs, as words under a double rule; the current one is in red. */
@Composable
fun <T> EngravedTabs(
    tabs: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(Engraved.Paper).navigationBarsPadding()) {
        DoubleRule()
        Row(Modifier.fillMaxWidth()) {
            tabs.forEach { (tab, label) ->
                val on = tab == selected
                Box(
                    Modifier.weight(if (label.length > 7) 1.35f else 1f).heightIn(min = 60.dp)
                        .selectable(on, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (on) Engraved.Red else Engraved.Ink,
                            maxLines = 1,
                        )
                        Box(
                            Modifier.padding(top = 3.dp).height(2.dp).padding(horizontal = 0.dp)
                                .background(if (on) Engraved.Red else Color.Transparent)
                                .fillMaxWidth(0.6f),
                        )
                    }
                }
            }
        }
    }
}
