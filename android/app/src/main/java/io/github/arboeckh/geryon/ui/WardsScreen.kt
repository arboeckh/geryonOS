package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.Defaults
import io.github.arboeckh.geryon.enforce.EnforcerProblem
import io.github.arboeckh.geryon.enforce.EnforcerStatus
import kotlinx.coroutines.delay

/** One of the mechanisms that keep the pit shut, as the wards page shows it. */
data class Ward(
    val id: String,
    val name: String,
    val about: String,
    val status: EnforcerStatus,
    val canSetUp: Boolean,
    /** Settings that stop it from working even though it is on. */
    val problems: List<EnforcerProblem> = emptyList(),
)

/**
 * The only page besides the pit: what is guarding the phone, and the two tags. Nothing here
 * decides what is blocked; that is fixed.
 */
@Composable
fun WardsScreen(
    wards: List<Ward>,
    nfcStatus: NfcStatus,
    paused: Boolean,
    onSetUp: (String) -> Unit,
    onFix: (EnforcerProblem) -> Unit,
    onOpenNfcSettings: () -> Unit,
    onResume: () -> Unit,
    onWrite: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().paper().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
    ) {
        PageHeader("Wards", onBack)
        Spacer(Modifier.height(18.dp))

        if (paused) {
            Entry(
                title = "The block is paused",
                about = "Nothing but the always-locked is being held.",
                standing = false,
                action = "Resume",
                onAction = onResume,
            )
            FadingRule()
        }
        wards.forEach { ward ->
            val standing = ward.status == EnforcerStatus.Running
            Entry(
                title = ward.name,
                about = when (ward.status) {
                    EnforcerStatus.Running -> "Standing. ${ward.about}"
                    EnforcerStatus.NeedsSetup -> "Down. ${ward.about}"
                    EnforcerStatus.Unsupported -> "Not possible on this phone."
                },
                standing = standing,
                action = "Raise".takeIf { ward.canSetUp && ward.status == EnforcerStatus.NeedsSetup },
                onAction = { onSetUp(ward.id) },
            )
            ward.problems.forEach { p ->
                Entry(
                    title = p.title,
                    about = p.body,
                    standing = false,
                    action = p.fixLabel.takeIf { p.fix != null },
                    onAction = { onFix(p) },
                )
            }
            FadingRule()
        }
        Entry(
            title = "Tag reader",
            about = when (nfcStatus) {
                NfcStatus.Ready -> "Standing. Tags are read whenever the phone is unlocked."
                NfcStatus.Off -> "NFC is off, so tags do nothing."
                NfcStatus.Unavailable -> "This phone has no NFC, so tags can't be read."
            },
            standing = nfcStatus == NfcStatus.Ready,
            action = "Turn on".takeIf { nfcStatus == NfcStatus.Off },
            onAction = onOpenNfcSettings,
        )

        Spacer(Modifier.height(30.dp))
        Text(
            "Tags",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        OrnamentRule(Modifier.padding(top = 4.dp, bottom = 10.dp).widthIn(max = 200.dp).align(Alignment.CenterHorizontally))
        Entry(
            title = "Unlock tag",
            about = "Calls up the circle, to raise one app by the prayer.",
            standing = null,
            action = "Write",
            onAction = { onWrite(Defaults.GRANT_TAG_ID) },
        )
        FadingRule()
        Entry(
            title = "Restore tag",
            about = "Breaks the circle. Everything is cast down and locked again.",
            standing = null,
            action = "Write",
            onAction = { onWrite(Defaults.RESTORE_TAG_ID) },
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "Any NFC tag will do. Writing one replaces whatever it held.",
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = Engraved.Faded,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * A line of the page: a mark (ink when [standing], a red ring when not, none when null), what it
 * is, and at most one thing to do about it.
 */
@Composable
private fun Entry(title: String, about: String, standing: Boolean?, action: String?, onAction: () -> Unit) {
    val type = MaterialTheme.typography
    var row = Modifier.fillMaxWidth()
    if (action != null) {
        row = row.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = action, onClick = onAction)
    }
    Row(row.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (standing != null) {
            Canvas(Modifier.size(14.dp)) {
                val r = size.minDimension / 2
                if (standing) {
                    drawCircle(Engraved.Ink, r * 0.5f)
                    drawCircle(Engraved.Ink, r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                } else {
                    drawCircle(Engraved.Red, r - 1.dp.toPx(), style = Stroke(1.75.dp.toPx()))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = type.titleMedium, color = if (standing == false) Engraved.Red else Engraved.Ink)
            Text(about, style = type.bodySmall, fontStyle = FontStyle.Italic, color = Engraved.Faded)
        }
        if (action != null) Text(action, style = type.labelMedium, color = Engraved.Red)
    }
}

/**
 * Waiting for a tag to be held to the phone. Whatever is held there is written as [tagName];
 * then the rings close on a red seal and the page goes back by itself.
 */
@Composable
fun WriteTagScreen(
    tagName: String,
    nfcStatus: NfcStatus,
    written: Boolean,
    error: String?,
    onOpenNfcSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    val view = LocalView.current
    val elapsed by rememberElapsed()
    val seal by animateFloatAsState(if (written) 1f else 0f, tween(600), label = "seal")
    LaunchedEffect(written) {
        if (!written) return@LaunchedEffect
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        delay(1_700)
        onBack()
    }

    Column(
        modifier.fillMaxSize().paper().safeDrawingPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageHeader(tagName.replaceFirstChar { it.uppercase() }, onBack)
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(240.dp)) {
            val r = size.minDimension / 2
            // Rings going out from the phone, one after another, thinning as they go.
            if (nfcStatus == NfcStatus.Ready) {
                repeat(4) { i ->
                    val p = ((elapsed / 2_600f + i / 4f) % 1f)
                    val ink = (1f - p) * (1f - seal)
                    drawCircle(Engraved.Ink.copy(alpha = 0.75f * ink), r * mix(0.24f, 1f, easeOut(p, 2f)), style = Stroke(mix(2.dp.toPx(), 0.5.dp.toPx(), p)))
                }
            }
            drawCircle(Engraved.Ink, r * 0.24f, style = Stroke(2.dp.toPx()))
            drawCircle(Engraved.Ink.copy(alpha = 0.55f), r * 0.2f, style = Stroke(0.75.dp.toPx()))
            drawCircle(Engraved.Red.copy(alpha = seal), r * 0.24f * seal)
            if (seal > 0f) drawRays(center, r * 0.3f, r * mix(0.3f, 0.95f, seal), Engraved.Ink.copy(alpha = 0.6f * seal), count = 48)
            drawLozenge(center, 4.dp.toPx(), if (seal > 0.5f) Engraved.Bone else Engraved.Ink)
        }
        Spacer(Modifier.height(28.dp))
        Text(
            when {
                written -> "It is written."
                nfcStatus == NfcStatus.Ready -> "Hold a tag to the back of the phone"
                nfcStatus == NfcStatus.Off -> "NFC is turned off"
                else -> "This phone has no NFC"
            },
            style = type.headlineSmall,
            color = if (nfcStatus == NfcStatus.Ready) Engraved.Ink else Engraved.Red,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            error ?: if (written) "This is now the $tagName." else "It becomes the $tagName. Whatever it held is replaced.",
            style = type.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = if (error != null) Engraved.Red else Engraved.Faded,
            textAlign = TextAlign.Center,
        )
        if (nfcStatus == NfcStatus.Off) QuietButton("Open NFC settings", onOpenNfcSettings, color = Engraved.Red)
        Spacer(Modifier.weight(1.3f))
    }
}

@Preview(heightDp = 860)
@Composable
private fun WardsPreview() {
    GeryonTheme {
        WardsScreen(
            wards = listOf(
                Ward("apps", "App blocker", "Closes blocked apps when they open.", EnforcerStatus.Running, true),
                Ward("dns", "Website blocker", "Blocks websites with a local DNS VPN.", EnforcerStatus.NeedsSetup, true),
            ),
            nfcStatus = NfcStatus.Ready,
            paused = false,
            onSetUp = {}, onFix = {}, onOpenNfcSettings = {}, onResume = {}, onWrite = {}, onBack = {},
        )
    }
}

@Preview(heightDp = 760)
@Composable
private fun WriteTagPreview() {
    GeryonTheme { WriteTagScreen("unlock tag", NfcStatus.Ready, written = false, error = null, onOpenNfcSettings = {}, onBack = {}) }
}
