package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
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
 * What is guarding the phone, whether this is its home screen, and the two tags. Nothing here
 * decides what is blocked; that is fixed.
 */
@Composable
fun WardsScreen(
    wards: List<Ward>,
    nfcStatus: NfcStatus,
    paused: Boolean,
    isHome: Boolean,
    onMakeHome: () -> Unit,
    lockScreenSet: Boolean,
    onSetLockScreen: () -> Unit,
    onSetUp: (String) -> Unit,
    onFix: (EnforcerProblem) -> Unit,
    onOpenNfcSettings: () -> Unit,
    onResume: () -> Unit,
    onWrite: (String) -> Unit,
    keySet: Boolean,
    onSetKey: () -> Unit,
    onReleaseKey: () -> Unit,
    onPrayer: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().background(Daybreak.Morning).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        PageHead("Wards", onBack)

        Card {
            Entry(
                "Centering Prayer", "Its length, its songs and how they sound. A tap on the middle of the cross begins it.",
                standing = null, action = "Set", onAction = onPrayer,
            )
        }
        Spacer(Modifier.height(24.dp))
        Card {
            if (paused) {
                Entry("The block is paused", "Only what is always locked is held.", standing = false, action = "Resume", onAction = onResume)
            }
            wards.forEach { ward ->
                val standing = ward.status == EnforcerStatus.Running
                Entry(
                    title = ward.name,
                    about = when (ward.status) {
                        EnforcerStatus.Running -> "On. ${ward.about}"
                        EnforcerStatus.NeedsSetup -> "Off. ${ward.about}"
                        EnforcerStatus.Unsupported -> "Not possible on this phone."
                    },
                    standing = standing,
                    action = "Turn on".takeIf { ward.canSetUp && ward.status == EnforcerStatus.NeedsSetup },
                    onAction = { onSetUp(ward.id) },
                )
                ward.problems.forEach { p ->
                    Entry(p.title, p.body, standing = false, action = p.fixLabel.takeIf { p.fix != null }, onAction = { onFix(p) })
                }
            }
            Entry(
                title = "Tag reader",
                about = when (nfcStatus) {
                    NfcStatus.Ready -> "On. Tags are read whenever the phone is unlocked."
                    NfcStatus.Off -> "NFC is off, so tags do nothing."
                    NfcStatus.Unavailable -> "This phone has no NFC, so tags can't be read."
                },
                standing = nfcStatus == NfcStatus.Ready,
                action = "Turn on".takeIf { nfcStatus == NfcStatus.Off },
                onAction = onOpenNfcSettings,
            )
            Entry(
                title = "Home screen",
                about = if (isHome) "The Home button comes here." else "The Home button goes elsewhere.",
                standing = isHome,
                action = "Set".takeIf { !isHome },
                onAction = onMakeHome,
            )
            Entry(
                title = "Lock screen",
                about = if (lockScreenSet) "Stone and the cross, as at home." else "Another picture. Set it to the stone and the cross.",
                standing = lockScreenSet,
                action = "Set".takeIf { !lockScreenSet },
                onAction = onSetLockScreen,
            )
        }

        Spacer(Modifier.height(24.dp))
        Text("Tags", style = MaterialTheme.typography.titleLarge, color = Daybreak.Ink, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        Card {
            Entry("Unlock tag", "Opens the way down, to raise one app by the prayer.", standing = null, action = "Write", onAction = { onWrite(Defaults.GRANT_TAG_ID) })
            Entry("Restore tag", "Casts everything down and locks it again.", standing = null, action = "Write", onAction = { onWrite(Defaults.RESTORE_TAG_ID) })
            if (keySet) {
                Entry(
                    "Hardware key",
                    "Set. Only it, with its PIN, opens the way down, not the unlock tag, and only it can stop being needed.",
                    standing = true,
                    action = "Release",
                    onAction = onReleaseKey,
                )
            } else {
                Entry(
                    "Hardware key",
                    "Optional. A security key with a PIN, such as a YubiKey, that once set opens the way down in place of the unlock tag.",
                    standing = null,
                    action = "Set",
                    onAction = onSetKey,
                )
            }
        }
        Text(
            "Any NFC tag will do. Writing one replaces whatever it held.",
            style = MaterialTheme.typography.bodySmall,
            color = Daybreak.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
        )
    }
}

@Composable
internal fun PageHead(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Glyphs.Back, "Back", onBack)
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Daybreak.Ink, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, Daybreak.Hairline, shape).padding(vertical = 6.dp),
        content = content,
    )
}

/**
 * A line of a card: a mark (gold when [standing], a ring of warning when not, none when null),
 * what it is, and at most one thing to do about it.
 */
@Composable
private fun Entry(title: String, about: String, standing: Boolean?, action: String?, onAction: () -> Unit) {
    val type = MaterialTheme.typography
    var row = Modifier.fillMaxWidth()
    if (action != null) row = row.clickable(role = Role.Button, onClickLabel = action, onClick = onAction)
    Row(row.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (standing != null) {
            Box(
                Modifier.size(12.dp).then(
                    if (standing) Modifier.background(Daybreak.Gold, CircleShape)
                    else Modifier.border(2.dp, Daybreak.Alarm, CircleShape),
                ),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = type.titleMedium, color = if (standing == false) Daybreak.Alarm else Daybreak.Ink)
            Text(about, style = type.bodySmall, color = Daybreak.Muted)
        }
        if (action != null) Text(action, style = type.labelLarge, color = Daybreak.Bronze)
    }
}

/**
 * Waiting for a tag to be held to the phone. Whatever is held there is written as [tagName];
 * then the cross lights and the page goes back by itself.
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
    HoldToPhoneScreen(
        title = tagName.replaceFirstChar { it.uppercase() },
        prompt = "Hold a tag to the back of the phone",
        doneHeading = "It is written.",
        about = if (written) "This is now the $tagName." else "It becomes the $tagName. Whatever it held is replaced.",
        nfcStatus = nfcStatus,
        done = written,
        error = error,
        onOpenNfcSettings = onOpenNfcSettings,
        onBack = onBack,
        modifier = modifier,
    )
}

/** What a hardware key screen is for. */
enum class KeyPurpose { Set, Release, Open }

/**
 * Waiting for the hardware key to be held to the phone, its PIN typed first: to make it the one
 * needed, to stop needing it (only the key that was set can), or to open the way down.
 */
@Composable
fun HardwareKeyScreen(
    purpose: KeyPurpose,
    /** Setting: the first tap made the credential, and the key is to be held once more to check it. */
    confirming: Boolean,
    pin: String,
    onPin: (String) -> Unit,
    nfcStatus: NfcStatus,
    done: Boolean,
    error: String?,
    onOpenNfcSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HoldToPhoneScreen(
        title = "Hardware key",
        prompt = when {
            confirming -> "Hold the key to the phone once more"
            purpose == KeyPurpose.Open -> "Hold the key to the phone again"
            else -> "Hold the key to the back of the phone"
        },
        doneHeading = if (purpose == KeyPurpose.Release) "The key is released." else "The key is set.",
        about = when (purpose) {
            KeyPurpose.Set -> if (done) "Only this key, with its PIN, opens the way down now."
            else if (confirming) "To see it answer with its PIN. Only then is it set."
            else "Type its PIN first. From then on only this key, with its PIN, opens the way down, not the unlock tag, and only it can undo that."
            KeyPurpose.Release -> if (done) "The unlock tag opens the way down again."
            else "Type its PIN first. Only the key that was set, with its PIN, can stop it being needed."
            KeyPurpose.Open -> "Type its PIN first. Then the way down opens."
        },
        nfcStatus = nfcStatus,
        done = done,
        error = error,
        onOpenNfcSettings = onOpenNfcSettings,
        onBack = onBack,
        modifier = modifier,
        // While checking, the PIN typed for the first tap is still there; ask again only if it was spent.
        below = if (done || (confirming && pin.isNotEmpty())) null else ({ PinField(pin, onPin) }),
    )
}

/** The key's own PIN, typed here and sent to the key to check. Hidden as it is typed. */
@Composable
private fun PinField(pin: String, onPin: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val style = MaterialTheme.typography.titleMedium.copy(color = Daybreak.Ink, textAlign = TextAlign.Center, letterSpacing = 4.sp)
    val shape = CircleShape
    BasicTextField(
        value = pin,
        onValueChange = { onPin(it.take(63)) },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Daybreak.Ink),
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        // Put the keyboard away, so the key can be held to the phone.
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.padding(top = 20.dp).widthIn(max = 280.dp).fillMaxWidth()
            .semantics { contentDescription = "The key's PIN" },
        decorationBox = { field ->
            Box(
                Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, Daybreak.Hairline, shape)
                    .heightIn(min = 52.dp).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (pin.isEmpty()) Text("The key's PIN", style = style.copy(color = Daybreak.Muted, letterSpacing = 0.sp))
                field()
            }
        },
    )
}

/**
 * Waiting for something to be held to the phone, with rings going out from it; once it is [done]
 * the cross lights and the page goes back by itself.
 */
@Composable
private fun HoldToPhoneScreen(
    title: String,
    prompt: String,
    doneHeading: String,
    about: String,
    nfcStatus: NfcStatus,
    done: Boolean,
    error: String?,
    onOpenNfcSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Something to fill in before holding it to the phone, under the words. */
    below: (@Composable () -> Unit)? = null,
) {
    val type = MaterialTheme.typography
    val view = LocalView.current
    // While the keyboard is up there is less room: the rings make way for the words and the field.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val ring by animateDpAsState(if (keyboardUp) 110.dp else 260.dp, tween(250), label = "ring")
    val elapsed by rememberElapsed()
    val lit by animateFloatAsState(if (done) 1f else 0f, tween(600), label = "lit")
    LaunchedEffect(done) {
        if (!done) return@LaunchedEffect
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        delay(1_700)
        onBack()
    }

    Column(
        modifier.fillMaxSize().background(Daybreak.Morning).safeDrawingPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageHead(title, onBack)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(ring), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                // Rings going out from the phone, one after another, thinning as they go.
                if (nfcStatus == NfcStatus.Ready) {
                    repeat(4) { i ->
                        val p = ((elapsed / 2_600f + i / 4f) % 1f)
                        drawCircle(
                            Daybreak.Gold.copy(alpha = 0.8f * (1f - p) * (1f - lit)),
                            size.minDimension / 2 * mix(0.3f, 1f, easeOut(p, 2f)),
                            style = Stroke(mix(2.dp.toPx(), 0.5.dp.toPx(), p)),
                        )
                    }
                }
            }
            Cross(disc = (84f + 36f * lit).dp * (ring / 260.dp), modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(28.dp))
        Text(
            when {
                done -> doneHeading
                nfcStatus == NfcStatus.Ready -> prompt
                nfcStatus == NfcStatus.Off -> "NFC is turned off"
                else -> "This phone has no NFC"
            },
            style = type.headlineSmall,
            color = if (nfcStatus == NfcStatus.Ready) Daybreak.Ink else Daybreak.Alarm,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            error ?: about,
            style = type.bodyMedium,
            color = if (error != null) Daybreak.Alarm else Daybreak.Muted,
            textAlign = TextAlign.Center,
        )
        if (nfcStatus == NfcStatus.Off) TextButton(onClick = onOpenNfcSettings) { Text("Open NFC settings") }
        below?.invoke()
        Spacer(Modifier.weight(1.3f))
    }
}

@Preview(heightDp = 860)
@Composable
private fun WardsPreview() {
    DaybreakTheme {
        WardsScreen(
            wards = listOf(
                Ward("dns", "Website blocker", "Blocks websites with a local DNS VPN.", EnforcerStatus.NeedsSetup, true),
            ),
            nfcStatus = NfcStatus.Ready,
            paused = false,
            isHome = false,
            lockScreenSet = false,
            keySet = false,
            onMakeHome = {}, onSetLockScreen = {}, onSetUp = {}, onFix = {}, onOpenNfcSettings = {}, onResume = {}, onWrite = {},
            onSetKey = {}, onReleaseKey = {}, onPrayer = {}, onBack = {},
        )
    }
}

@Preview(heightDp = 760)
@Composable
private fun WriteTagPreview() {
    DaybreakTheme { WriteTagScreen("unlock tag", NfcStatus.Ready, written = false, error = null, onOpenNfcSettings = {}, onBack = {}) }
}

@Preview(heightDp = 760)
@Composable
private fun HardwareKeyPreview() {
    DaybreakTheme {
        HardwareKeyScreen(KeyPurpose.Set, confirming = false, pin = "", onPin = {}, NfcStatus.Ready, done = false, error = null, onOpenNfcSettings = {}, onBack = {})
    }
}
