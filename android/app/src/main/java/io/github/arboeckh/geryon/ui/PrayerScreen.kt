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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
 * The prayer is the light, set against what it holds down: a bright page under the cross, the
 * words written faintly on it. Saying them aloud inks them in, word by word, and the glory of
 * the cross grows with each one. When the last word is heard [onPrayed] lets the target up for
 * a time, and the cross that stood over the prayer stands over it.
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
    // How far the glory has spread: a little to begin with, all of it at the last word.
    val glory by animateFloatAsState(
        0.22f + 0.78f * progress / JesusPrayer.spoken.size,
        tween(1_100, easing = FastOutSlowInEasing),
        label = "glory",
    )
    val elapsed by rememberElapsed()

    // The cross lets its shaft down to what the prayer has let up, and holds it there.
    val staff by animateFloatAsState(
        if (done && failure == null) 1f else 0f,
        tween(1_100, delayMillis = 350, easing = FastOutSlowInEasing),
        label = "staff",
    )

    Box(modifier.fillMaxSize().drawBehind { drawPaper(Engraved.Bone) }) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        // Everything hangs from the cross, so a short screen draws it all in.
        val unit = (maxHeight / 860.dp).coerceIn(0.72f, 1f)
        val crossAt = 150.dp * unit
        val drop = 178.dp * unit
        val medal = 150.dp * unit

        // The cross: over the prayer while it is said, and afterwards over what is let up.
        Canvas(Modifier.fillMaxSize()) {
            drawCross(
                at = Offset(center.x, crossAt.toPx()),
                glory = if (done) 1f else glory,
                turn = elapsed / 1_000f * 0.8f,
                // Down to the ring round the medallion, and no further.
                staff = (drop - CrossFoot - 5.5.dp).toPx() * staff,
            )
        }

        AnimatedContent(
            targetState = done,
            transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(500)) },
            label = "phase",
        ) { opened ->
            if (opened) {
                RisenScreen(target, minutes, failure, onOpenTarget, onClose, top = crossAt + drop, medal = medal)
            } else {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) {
                            Icon(GeryonIcons.Close, contentDescription = "Close", tint = Engraved.Faded)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${target.name} · ${formatMinutes(minutes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Engraved.Faded,
                        )
                        Spacer(Modifier.width(12.dp))
                        TargetIcon(target, 26.dp, dimmed = true)
                        Spacer(Modifier.width(12.dp))
                    }
                    // Room for the cross and its light.
                    Spacer(Modifier.height(crossAt + 96.dp * unit - 56.dp))
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PrayerText(progress)
                    }

                    when {
                        !granted -> {
                            Caption(
                                if (refused) "geryon needs the microphone to hear the prayer. It is only used on this screen, and nothing leaves the phone."
                                else "Waiting for the microphone…",
                            )
                            if (refused) {
                                QuietButton("Open app settings", color = Engraved.Red, onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            "package:${context.packageName}".toUri(),
                                        ),
                                    )
                                })
                            }
                        }
                        error != null -> {
                            Caption(error.orEmpty())
                            QuietButton("Try again", color = Engraved.Red, onClick = { attempt++ })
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
                    Spacer(Modifier.height(20.dp))
                }
            }
        }

        }

        // Arriving out of the light that came down over the pit.
        Canvas(Modifier.fillMaxSize()) {
            val veil = 1f - easeInOut(phase(elapsed, 0f, 700f))
            if (veil > 0f) drawRect(Engraved.Bone.copy(alpha = veil))
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = FontStyle.Italic,
        color = Engraved.Faded,
        textAlign = TextAlign.Center,
    )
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
    val elapsed by rememberElapsed()
    Canvas(Modifier.size(104.dp)) {
        val core = 6.dp.toPx() + level * 5.dp.toPx()
        if (listening) {
            // Rings going out from it, further the louder the voice.
            repeat(3) { i ->
                val p = (elapsed / 2_200f + i / 3f) % 1f
                val reach = core + (14.dp.toPx() + level * 30.dp.toPx()) * p
                drawCircle(Engraved.Red.copy(alpha = (1f - p) * (0.3f + 0.6f * level)), reach, style = Stroke(1.dp.toPx()))
            }
        }
        drawCircle(if (listening) Engraved.Red else Engraved.Faded.copy(alpha = 0.4f), core)
    }
}
