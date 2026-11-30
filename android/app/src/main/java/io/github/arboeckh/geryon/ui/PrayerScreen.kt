package io.github.arboeckh.geryon.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.arboeckh.geryon.block.Target
import io.github.arboeckh.geryon.prayer.JesusPrayer
import io.github.arboeckh.geryon.prayer.PrayerFollower
import io.github.arboeckh.geryon.prayer.listenForPrayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch

/** What came of the finished prayer: [error] is set when the target could not be unlocked. */
data class Unlocked(val error: String? = null)

/**
 * The prayer, written faintly. Saying it aloud writes it in, word by word; when the last word
 * is heard [onPrayed] opens the target and the screen turns into the celebration.
 */
@Composable
fun PrayerScreen(
    target: Target,
    minutes: Int,
    onPrayed: () -> Unlocked,
    onOpenTarget: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val follower = remember(target.id) { PrayerFollower() }
    var progress by remember(target.id) { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    var listening by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    // Saved, so a rotation after the prayer doesn't ask for it again or unlock twice.
    var done by rememberSaveable(target.id) { mutableStateOf(false) }
    var failure by rememberSaveable(target.id) { mutableStateOf<String?>(null) }

    fun micGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(micGranted()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        refused = !it
    }
    LaunchedEffect(Unit) { if (!granted && !done) ask.launch(Manifest.permission.RECORD_AUDIO) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, granted, done, attempt) {
        if (done) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // The permission may have been given in system settings while we were away.
            if (!micGranted()) return@repeatOnLifecycle
            granted = true
            error = null
            try {
                listenForPrayer(context, follower)
                    .catch {
                        if (it is CancellationException) throw it
                        Log.e("PrayerScreen", "Listening failed", it)
                        error = it.message ?: "Couldn't listen"
                    }
                    .collect {
                        listening = true
                        level = it.level
                        if (it.progress > progress) {
                            progress = it.progress
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
            } finally {
                listening = false
                level = 0f
            }
        }
    }

    val prayed by rememberUpdatedState(onPrayed)
    LaunchedEffect(progress) {
        if (progress < JesusPrayer.spoken.size || done) return@LaunchedEffect
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        // Let the last word finish being written before the screen changes.
        delay(1_300)
        val result = prayed()
        failure = result.error
        done = true
    }

    val voice by animateFloatAsState(level, tween(140), label = "voice")

    Box(modifier.fillMaxSize().background(Engraved.Paper)) {
        AnimatedContent(
            targetState = done,
            transitionSpec = {
                // The words sink back into the pit.
                fadeIn(tween(700, delayMillis = 350)) togetherWith
                    fadeOut(tween(800)) + scaleOut(tween(900, easing = FastOutSlowInEasing), targetScale = 0.35f)
            },
            label = "phase",
        ) { opened ->
            if (opened) {
                RisenScreen(target, minutes, failure, onOpenTarget, onClose)
            } else {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) {
                            Icon(GeryonIcons.Close, contentDescription = "Close", tint = Engraved.Ink)
                        }
                        Spacer(Modifier.weight(1f))
                        TargetIcon(target, 24.dp, dimmed = true)
                        Spacer(Modifier.width(8.dp))
                        Text("${target.name}, ${formatMinutes(minutes)}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(12.dp))
                    }

                    Box(
                        Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp).border(2.dp, Engraved.Ink).padding(4.dp).border(1.dp, Engraved.Ink),
                        contentAlignment = Alignment.Center,
                    ) {
                        PrayerText(progress)
                    }

                    when {
                        !granted -> {
                            Caption(
                                if (refused) "geryon needs the microphone to hear the prayer. It is only used on this screen, and nothing leaves the phone."
                                else "Waiting for the microphone…",
                            )
                            if (refused) {
                                TextButton(onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            "package:${context.packageName}".toUri(),
                                        ),
                                    )
                                }) { Text("Open app settings") }
                            }
                        }
                        error != null -> {
                            Caption(error.orEmpty())
                            TextButton(onClick = { attempt++ }) { Text("Try again") }
                        }
                        else -> {
                            VoiceLight(voice, listening)
                            Caption(
                                when {
                                    progress >= JesusPrayer.spoken.size -> "Amen"
                                    !listening -> "Preparing…"
                                    progress == 0 -> "Say it aloud"
                                    else -> "Listening"
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Engraved.Faded, textAlign = TextAlign.Center)
}

private val PrayerStyle = TextStyle(fontFamily = Engraved.Fell, fontSize = 38.sp, lineHeight = 48.sp)

/** The whole prayer, faint; each word is inked over once it has been said. */
@Composable
private fun PrayerText(progress: Int) {
    // Words that arrive together are written one after the other.
    var written by remember { mutableIntStateOf(0) }
    val from = written
    LaunchedEffect(progress) { written = progress }

    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_400), RepeatMode.Reverse),
        label = "breath",
    )

    Column(
        Modifier.semantics { contentDescription = "Lord Jesus Christ, Son of God, have mercy on me, a sinner." },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var index = 0
        JesusPrayer.lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEach { word ->
                    val i = index++
                    Word(
                        word = word,
                        said = i < progress,
                        delayMs = (i - from).coerceAtLeast(0) * 140,
                        faint = if (i == progress) 0.34f + 0.2f * breath else 0.2f,
                    )
                }
            }
        }
    }
}

@Composable
private fun Word(word: String, said: Boolean, delayMs: Int, faint: Float) {
    val ink = remember { Animatable(0f) }
    val wet = remember { Animatable(1f) }
    LaunchedEffect(said) {
        if (!said) return@LaunchedEffect
        delay(delayMs.toLong())
        ink.animateTo(1f, tween(380, easing = LinearEasing))
        // Written in red, drying to black.
        wet.animateTo(0f, tween(1_200))
    }
    Box {
        Text(word, style = PrayerStyle, color = Engraved.Ink.copy(alpha = faint))
        Text(
            word,
            style = PrayerStyle,
            color = lerp(Engraved.Ink, Engraved.Red, wet.value),
            // Revealed from left to right, as if being written. The margins leave room for the flourishes.
            modifier = Modifier.drawWithContent {
                if (ink.value > 0f) {
                    val bleed = 40f
                    clipRect(left = -bleed, top = -bleed, right = (size.width + bleed) * ink.value, bottom = size.height + bleed) {
                        this@drawWithContent.drawContent()
                    }
                }
            },
        )
    }
}

/** A drop of red ink that answers the voice, so it's clear the phone is listening. */
@Composable
private fun VoiceLight(level: Float, listening: Boolean) {
    Canvas(Modifier.size(96.dp)) {
        val core = 8.dp.toPx()
        val halo = core + 6.dp.toPx() + level * 30.dp.toPx()
        if (listening) drawCircle(Engraved.Red, halo, style = Stroke(1.dp.toPx()))
        drawCircle(if (listening) Engraved.Red else Engraved.Faded.copy(alpha = 0.4f), core + level * 5.dp.toPx())
    }
}
