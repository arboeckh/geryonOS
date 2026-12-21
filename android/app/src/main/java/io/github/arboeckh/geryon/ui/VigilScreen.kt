package io.github.arboeckh.geryon.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.arboeckh.geryon.geryon
import io.github.arboeckh.geryon.vigil.Rule
import io.github.arboeckh.geryon.vigil.Song
import io.github.arboeckh.geryon.vigil.SongBook
import io.github.arboeckh.geryon.vigil.Spotify
import io.github.arboeckh.geryon.vigil.Stage
import io.github.arboeckh.geryon.vigil.Vigil
import io.github.arboeckh.geryon.vigil.VigilService
import kotlin.math.roundToInt

private const val LONGEST = 180

/** How much of the silence is left, 1 at its start to 0; whole while a song is sung. */
internal fun vigilLeft(vigil: Vigil, now: Long): Float =
    if (vigil.stage != Stage.Silence) 1f
    else ((vigil.endsAt - now).toFloat() / (vigil.endsAt - vigil.startedAt).coerceAtLeast(1)).coerceIn(0f, 1f)

/** The middle of the cross was tapped: begins the prayer as it is set, or shows the one being kept. */
internal fun beginVigil(context: Context, model: AppModel) {
    val book = context.geryon.songs.book.value
    val spotify = Spotify(context.applicationContext)
    val wantsSpotify = book.opening?.onSpotify == true || book.closing?.onSpotify == true
    when {
        VigilService.vigil.value != null -> model.openVigil()
        // Nothing to begin with yet: it has to be set first.
        book.songs.isEmpty() || (wantsSpotify && !spotify.allowed) -> model.openVigilRule()
        else -> {
            VigilService.start(context)
            model.openVigil()
        }
    }
}

@Composable
internal fun VigilRoute(model: AppModel, now: Long) {
    val context = LocalContext.current
    val vigil by VigilService.vigil.collectAsState()
    val kept = vigil
    LaunchedEffect(kept == null) {
        if (kept == null) {
            VigilService.trouble.value?.let(model::report)
            if (model.nav.top == Screen.Vigil) model.nav.back()
        }
    }
    if (kept != null) KeepingScreen(kept, now, onStop = { VigilService.stop(context) }, onBack = { model.nav.back() })
}

@Composable
internal fun VigilRuleRoute(model: AppModel) {
    val context = LocalContext.current
    val songs = context.geryon.songs
    val book by songs.book.collectAsState()
    val rule by songs.rule.collectAsState()
    val vigil by VigilService.vigil.collectAsState()
    val trouble by VigilService.trouble.collectAsState()
    val spotify = remember { Spotify(context.applicationContext) }
    // Read again on every return: the user goes to Spotify, or to the system's settings, and comes back.
    val allowed = remember(model.resumeCount) { spotify.allowed }
    val current = remember(model.resumeCount, vigil) { if (allowed) spotify.current() else null }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(songs::keepFile) }
    // Only for the time left on the lock screen: the prayer is kept whatever the answer.
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (mayNotNotify(context)) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }

    VigilRuleScreen(
        rule = rule,
        onRule = songs::setRule,
        book = book,
        onOpenWith = songs::openWith,
        onCloseWith = songs::closeWith,
        onRemove = { songs.remove(it.uri) },
        current = current?.takeIf { c -> book.songs.none { it.uri == c.uri } },
        onKeep = songs::keep,
        spotifyInstalled = spotify.installed,
        needsAccess = !allowed && spotify.installed,
        onGiveAccess = { runCatching { context.startActivity(spotify.askAccess()) } },
        onFindInSpotify = { openApp(context, Spotify.PACKAGE) },
        onPickFile = { runCatching { pickFile.launch(arrayOf("audio/*")) } },
        onHear = {
            if (vigil == null) VigilService.start(context, hear = true)
            model.openVigil()
        },
        trouble = trouble,
        onBack = { model.nav.back() },
    )
}

private fun mayNotNotify(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** Everything about the centering prayer that can be set. */
@Composable
fun VigilRuleScreen(
    rule: Rule,
    onRule: (Rule) -> Unit,
    book: SongBook,
    /** Null for none. */
    onOpenWith: (String?) -> Unit,
    onCloseWith: (String?) -> Unit,
    onRemove: (Song) -> Unit,
    /** What Spotify is at now, if it isn't kept yet. */
    current: Song?,
    onKeep: (Song) -> Unit,
    spotifyInstalled: Boolean,
    needsAccess: Boolean,
    onGiveAccess: () -> Unit,
    onFindInSpotify: () -> Unit,
    onPickFile: () -> Unit,
    /** Plays the closing song now, as it would come in at the end of a prayer. */
    onHear: () -> Unit,
    trouble: String?,
    onBack: () -> Unit,
) {
    val type = MaterialTheme.typography
    val swell = rule.swell
    Column(
        Modifier.fillMaxSize().background(Daybreak.Morning).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        PageHead("Centering Prayer", onBack)
        if (trouble != null) Text(trouble, Modifier.padding(vertical = 8.dp), style = type.bodyMedium, color = Daybreak.Alarm)

        Heading("Silence")
        val minutes = { to: Int -> onRule(rule.copy(minutes = to.coerceIn(1, LONGEST))) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            RoundButton(Glyphs.Less, "A minute less", { minutes(rule.minutes - 1) }, tint = Daybreak.Muted)
            Column(Modifier.widthIn(min = 140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${rule.minutes}", style = type.displayMedium, color = Daybreak.Ink)
                Text(if (rule.minutes == 1) "minute" else "minutes", style = type.bodyMedium, color = Daybreak.Muted)
            }
            RoundButton(Glyphs.More, "A minute more", { minutes(rule.minutes + 1) }, tint = Daybreak.Muted)
        }

        Heading("Songs")
        if (book.songs.isEmpty()) {
            Text(
                "No song yet. In Spotify, open a song's menu, tap Share, then More, and choose geryon. Or play it there and come back.",
                style = type.bodyMedium, color = Daybreak.Muted,
            )
        }
        book.songs.forEach { s ->
            val opens = s.uri == book.openingUri
            val closes = s.uri == book.closingUri
            SongRow(s, opens, closes, { onOpenWith(s.uri.takeUnless { opens }) }, { onCloseWith(s.uri.takeUnless { closes }) }, { onRemove(s) })
        }
        if (current != null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(current.title, style = type.bodyLarge, color = Daybreak.Quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("In Spotify now", style = type.bodySmall, color = Daybreak.Muted)
                }
                TextButton(onClick = { onKeep(current) }) { Text("Add", style = type.labelLarge) }
            }
        }
        if (needsAccess) {
            Text(
                "To start Spotify by itself geryon needs notification access. It reads no notifications.",
                Modifier.padding(top = 8.dp), style = type.bodyMedium, color = Daybreak.Muted,
            )
            TextButton(onClick = onGiveAccess) { Text("Give access", style = type.labelLarge) }
        }
        Row(Modifier.fillMaxWidth()) {
            if (spotifyInstalled) TextButton(onClick = onFindInSpotify) { Text("Find in Spotify", style = type.labelLarge) }
            TextButton(onClick = onPickFile) { Text("Choose a file", style = type.labelLarge) }
        }
        if (book.opening?.onSpotify == true && book.closing?.onSpotify == true && book.openingUri != book.closingUri) {
            Text(
                "With two different Spotify songs, leave the screen on until the first one is over. If it is dark by then, the first is played again at the end.",
                Modifier.padding(top = 4.dp), style = type.bodySmall, color = Daybreak.Muted,
            )
        }

        Heading("Length of the songs")
        Setting("Opening song", songLength(rule.openingSeconds), rule.openingSeconds, 600, 15) { onRule(rule.copy(openingSeconds = it)) }
        Setting("Closing song", songLength(rule.closingSeconds), rule.closingSeconds, 600, 15) { onRule(rule.copy(closingSeconds = it)) }

        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { Heading("Sound") }
            TextButton(onClick = onHear, enabled = book.closing != null || book.opening != null) { Text("Hear it", style = type.labelLarge) }
        }
        Setting("Opening song fades out over", seconds(swell.outSeconds), swell.outSeconds, 60, 5) { onRule(rule.copy(swell = swell.copy(outSeconds = it))) }
        Setting("Closing song begins at", if (swell.from == 0) "silence" else "${swell.from}% of full", swell.from, 100, 5) { onRule(rule.copy(swell = swell.copy(from = it))) }
        Setting("Closing song fades in over", seconds(swell.seconds), swell.seconds, 180, 5) { onRule(rule.copy(swell = swell.copy(seconds = it))) }
        Setting("Full volume", if (swell.full == 0) "as the phone is set" else "${swell.full}% of the loudest", swell.full, 100, 5) { onRule(rule.copy(swell = swell.copy(full = it))) }
        Spacer(Modifier.height(24.dp))
    }
}

private fun songLength(seconds: Int) = if (seconds == 0) "the whole song" else formatRemaining(seconds * 1000L)

private fun seconds(n: Int) = if (n == 0) "at once" else "$n seconds"

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, color = Daybreak.Ink)
}

/** One thing to set, from 0 to [most], [step] at a time. */
@Composable
private fun Setting(name: String, says: String, value: Int, most: Int, step: Int, onValue: (Int) -> Unit) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(name, Modifier.weight(1f), style = type.bodyLarge, color = Daybreak.Ink)
            Text(says, style = type.bodyMedium, color = Daybreak.Bronze)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { v -> ((v / step).roundToInt() * step).let { if (it != value) onValue(it) } },
            valueRange = 0f..most.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Daybreak.Bronze, activeTrackColor = Daybreak.Gold, inactiveTrackColor = Daybreak.Well),
            modifier = Modifier.semantics { contentDescription = name },
        )
    }
}

/** A song, and whether a prayer begins with it, ends with it, or both. */
@Composable
private fun SongRow(song: Song, opens: Boolean, closes: Boolean, onOpens: () -> Unit, onCloses: () -> Unit, onRemove: () -> Unit) {
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(song.title, style = type.bodyLarge, color = Daybreak.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val by = song.by.ifEmpty { if (song.onSpotify) "Spotify" else "On this phone" }
            Text(by, style = type.bodySmall, color = Daybreak.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Opening", opens, onOpens)
                Chip("Closing", closes, onCloses)
            }
        }
        RoundButton(Glyphs.Close, "Remove ${song.title}", onRemove, tint = Daybreak.Muted)
    }
}

@Composable
private fun Chip(name: String, on: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (on) Daybreak.Gold else Daybreak.Page)
            .border(1.dp, if (on) Daybreak.Gold else Daybreak.Hairline, CircleShape)
            .toggleable(on, role = Role.Checkbox) { onToggle() }
            .heightIn(min = 40.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) Daybreak.Ink else Daybreak.Muted) }
}

/** While a prayer is kept: the cross, ringed by the silence that is left, or the song that is sung. */
@Composable
private fun KeepingScreen(vigil: Vigil, now: Long, onStop: () -> Unit, onBack: () -> Unit) {
    val type = MaterialTheme.typography
    val view = LocalView.current
    if (vigil.holdScreen) {
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Daybreak.Morning).safeDrawingPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageHead("Centering Prayer", onBack)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val wide = 3.dp.toPx()
                drawCircle(Daybreak.Hairline, size.minDimension / 2 - wide / 2, style = Stroke(1.dp.toPx()))
                drawArc(
                    Daybreak.Gold, -90f, 360f * vigilLeft(vigil, now), useCenter = false,
                    topLeft = Offset(wide / 2, wide / 2),
                    size = Size(size.width - wide, size.height - wide),
                    style = Stroke(wide, cap = StrokeCap.Round),
                )
            }
            Cross(disc = 190.dp, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(32.dp))
        if (vigil.stage == Stage.Silence) {
            Text(formatRemaining(vigil.endsAt - now), style = type.displayMedium, color = Daybreak.Ink)
        } else {
            Text(vigil.song?.title.orEmpty(), style = type.headlineSmall, color = Daybreak.Ink, textAlign = TextAlign.Center)
            Text(vigil.song?.by.orEmpty(), style = type.bodyMedium, color = Daybreak.Muted, textAlign = TextAlign.Center)
            if (vigil.holdScreen) {
                Text(
                    "Leave the screen on until this song is over.",
                    Modifier.padding(top = 12.dp), style = type.bodyMedium, color = Daybreak.Bronze, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.weight(1.3f))
        if (vigil.stage == Stage.Opening && vigil.song != null) {
            TextButton(onClick = VigilService::skipSong, modifier = Modifier.height(56.dp)) { Text("Begin the silence", style = type.labelLarge) }
        }
        TextButton(onClick = onStop, modifier = Modifier.height(56.dp)) { Text("End the prayer", style = type.labelLarge) }
        Spacer(Modifier.height(12.dp))
    }
}

@Preview(heightDp = 1200, widthDp = 390)
@Composable
private fun VigilRulePreview() {
    val song = Song("spotify:track:21aOLjTFH10qpcgy6vvvXP", "O Euchari in leta via", "Hildegard von Bingen")
    DaybreakTheme {
        VigilRuleScreen(
            rule = Rule(), onRule = {}, book = SongBook().with(song).with(Song("content://a", "Salve Regina")),
            onOpenWith = {}, onCloseWith = {}, onRemove = {}, current = null, onKeep = {}, spotifyInstalled = true,
            needsAccess = false, onGiveAccess = {}, onFindInSpotify = {}, onPickFile = {}, onHear = {}, trouble = null, onBack = {},
        )
    }
}
