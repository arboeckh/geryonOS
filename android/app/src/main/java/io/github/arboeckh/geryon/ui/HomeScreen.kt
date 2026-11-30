package io.github.arboeckh.geryon.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.BlockConfig
import io.github.arboeckh.geryon.block.BlockState
import io.github.arboeckh.geryon.block.Catalog
import io.github.arboeckh.geryon.enforce.EnforcerProblem
import io.github.arboeckh.geryon.enforce.EnforcerStatus

data class EnforcerRow(
    val id: String,
    val label: String,
    val description: String,
    val status: EnforcerStatus,
    val canSetUp: Boolean,
    /** Settings that stop it from working even though it is on. */
    val problems: List<EnforcerProblem> = emptyList(),
)

@Composable
fun HomeScreen(
    config: BlockConfig,
    state: BlockState,
    catalog: Catalog,
    enforcers: List<EnforcerRow>,
    nfcStatus: NfcStatus,
    lastOutcome: OutcomeMessage?,
    now: Long,
    onToggleBase: () -> Unit,
    onEndProfile: (String) -> Unit,
    onEndGrant: (String) -> Unit,
    onSetUpEnforcer: (String) -> Unit,
    onOpenNfcSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onFixProblem: (EnforcerProblem) -> Unit = {},
) {
    val base = config.profile(config.baseProfileId)
    val profiles = state.activeProfiles.filter { it.until == null || it.until > now }.sortedByDescending { it.startedAt }
    val grants = state.grants.filter { it.until > now }.sortedBy { it.until }
    val targetName = { id: String -> catalog.targets.firstOrNull { it.id == id }?.name ?: id }

    Scaffold(modifier = modifier, topBar = { EngravedHeader("Geryon") }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "status") {
                BlockStatusCard(
                    paused = state.basePaused,
                    summary = base?.let { ruleSummary(it, catalog) } ?: "Base profile missing",
                    onToggle = onToggleBase,
                )
            }

            if (nfcStatus != NfcStatus.Ready) {
                item(key = "nfc") {
                    WarningCard(
                        title = if (nfcStatus == NfcStatus.Off) "NFC is off" else "No NFC on this device",
                        body = if (nfcStatus == NfcStatus.Off) "Tags won't do anything until NFC is on."
                        else "Tags can't be scanned on this device.",
                        action = if (nfcStatus == NfcStatus.Off) "Open NFC settings" else null,
                        onAction = onOpenNfcSettings,
                    )
                }
            }

            items(enforcers.filter { it.status != EnforcerStatus.Running }, key = { "enforcer-${it.id}" }) { e ->
                WarningCard(
                    title = if (e.status == EnforcerStatus.Unsupported) "${e.label}: not available" else "Set up ${e.label}",
                    body = e.description,
                    action = if (e.canSetUp && e.status == EnforcerStatus.NeedsSetup) "Set up" else null,
                    onAction = { onSetUpEnforcer(e.id) },
                )
            }

            items(enforcers.flatMap { e -> e.problems.map { e.id to it } }, key = { (id, p) -> "problem-$id-${p.title}" }) { (_, p) ->
                WarningCard(
                    title = p.title,
                    body = p.body,
                    action = if (p.fix != null) p.fixLabel else null,
                    onAction = { onFixProblem(p) },
                )
            }

            if (lastOutcome != null) {
                item(key = "outcome") {
                    Column {
                        Text(
                            "Last tag, ${formatAgo(now - lastOutcome.at)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Engraved.Faded,
                        )
                        Text(lastOutcome.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            item(key = "profiles-header") { SectionHeader("Active profiles") }
            if (profiles.isEmpty()) {
                item(key = "profiles-empty") { Hint("No profiles running. Tap a profile tag to start one.") }
            }
            items(profiles, key = { "profile-${it.profileId}" }) { active ->
                val name = config.profile(active.profileId)?.name ?: active.profileId
                val until = active.until
                CountdownRow(
                    title = name,
                    subtitle = if (until == null) "On until turned off" else "${formatRemaining(until - now)} left",
                    endLabel = "End",
                    onEnd = { onEndProfile(active.profileId) },
                )
            }

            item(key = "grants-header") { SectionHeader("Risen") }
            if (grants.isEmpty()) {
                item(key = "grants-empty") { Hint("All are held below. Choose one on the Unlock tab, or tap an unlock tag.") }
            }
            items(grants, key = { "grant-${it.targetId}" }) { g ->
                CountdownRow(
                    title = targetName(g.targetId),
                    subtitle = "${formatRemaining(g.until - now)} left",
                    endLabel = "Cast down",
                    onEnd = { onEndGrant(g.targetId) },
                )
            }
        }
    }
}

/** The gate: barred while the base block is on, standing open while it is paused. */
@Composable
private fun BlockStatusCard(paused: Boolean, summary: String, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gate(open = paused, Modifier.fillMaxWidth().height(220.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            if (paused) "The gate stands open." else "The gate is barred.",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            if (paused) "The block is paused." else summary,
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        if (paused) InkButton("Resume block", onToggle, color = Engraved.Red) else LineButton("Pause block", onToggle)
    }
}

/** A stone arch with its portcullis, cut in line. */
@Composable
private fun Gate(open: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.border(2.dp, Engraved.Ink)) {
        // Hatched sky behind the stone.
        clipRect {
            var x = -size.height
            while (x < size.width) {
                drawLine(Engraved.Ink.copy(alpha = 0.35f), Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx())
                x += 5.dp.toPx()
            }
        }
        fun arch(width: Float, top: Float) = Path().apply {
            val left = center.x - width / 2
            moveTo(left, size.height)
            lineTo(left, top + width / 2)
            arcTo(Rect(left, top, left + width, top + width), 180f, 180f, false)
            lineTo(left + width, size.height)
            close()
        }
        val outer = size.height * 0.82f
        drawPath(arch(outer, size.height * 0.07f), Engraved.Ink)
        val inner = outer * 0.8f
        val mouth = arch(inner, size.height * 0.07f + (outer - inner) / 2)
        drawPath(mouth, if (open) Engraved.Paper else Engraved.Ink)
        drawPath(mouth, Engraved.Paper, style = Stroke(2.dp.toPx()))
        // The portcullis: down when barred, drawn up into the arch when open.
        clipPath(mouth) {
            val bottom = if (open) size.height * 0.36f else size.height
            val line = if (open) Engraved.Ink else Engraved.Paper
            repeat(5) {
                val x = center.x - inner / 2 + inner * (it + 1) / 6
                drawLine(line, Offset(x, 0f), Offset(x, bottom), 3.dp.toPx())
            }
            var y = bottom - 6.dp.toPx()
            while (y > size.height * 0.1f) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
                y -= size.height * 0.2f
            }
        }
    }
}

@Composable
private fun WarningCard(title: String, body: String, action: String?, onAction: () -> Unit) {
    Plate(color = Engraved.Red) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Engraved.Red)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (action != null) InkButton(action, onAction, color = Engraved.Red)
        }
    }
}

@Composable
private fun CountdownRow(title: String, subtitle: String, endLabel: String, onEnd: () -> Unit) {
    Plate {
        ListRow(
            headlineContent = { Text(title) },
            supportingContent = { Text(subtitle) },
            trailingContent = { LineButton(endLabel, onEnd) },
        )
    }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun HomeScreenPreview() {
    GeryonTheme {
        HomeScreen(
            config = SampleData.config,
            state = SampleData.state,
            catalog = SampleData.catalog,
            enforcers = listOf(
                EnforcerRow("apps", "App blocker", "Closes blocked apps when they open. Needs the accessibility service.", EnforcerStatus.NeedsSetup, true),
            ),
            nfcStatus = NfcStatus.Ready,
            lastOutcome = OutcomeMessage("Deep work on for 90 min", SampleData.NOW - 180_000),
            now = SampleData.NOW,
            onToggleBase = {}, onEndProfile = {}, onEndGrant = {}, onSetUpEnforcer = {}, onOpenNfcSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPausedPreview() {
    GeryonTheme {
        HomeScreen(
            config = SampleData.config,
            state = SampleData.state.copy(basePaused = true, activeProfiles = emptyList(), grants = emptyList()),
            catalog = SampleData.catalog,
            enforcers = emptyList(),
            nfcStatus = NfcStatus.Off,
            lastOutcome = null,
            now = SampleData.NOW,
            onToggleBase = {}, onEndProfile = {}, onEndGrant = {}, onSetUpEnforcer = {}, onOpenNfcSettings = {},
        )
    }
}
