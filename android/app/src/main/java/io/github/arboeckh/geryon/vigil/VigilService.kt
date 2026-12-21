package io.github.arboeckh.geryon.vigil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.arboeckh.geryon.MainActivity
import io.github.arboeckh.geryon.R
import io.github.arboeckh.geryon.geryon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

enum class Stage { Opening, Silence, Closing }

/** A prayer being kept: which part of it, the [song] that is sung or comes next, and when the silence began and ends. */
data class Vigil(
    val stage: Stage,
    val song: Song?,
    val startedAt: Long = 0,
    val endsAt: Long = 0,
    /** The screen has to stay on until the closing song is loaded. */
    val holdScreen: Boolean = false,
)

/**
 * Keeps a centering prayer, with the screen off or geryon closed: a song, silence, a song.
 *
 * Spotify only loads a chosen track by coming up on the screen, which can't be done from a dark
 * phone. So the closing song is loaded before the silence, unheard and paused, and only played at
 * its end. When the two songs differ, that is right after the opening one.
 */
class VigilService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var awake: PowerManager.WakeLock? = null
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val spotify by lazy { Spotify(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val hear = intent.getBooleanExtra(HEAR, false)
        val restarted = flags and START_FLAG_REDELIVERY != 0
        val songs = geryon.songs
        val book = songs.book.value
        val rule = songs.rule.value
        val before = job
        tell(Vigil(Stage.Opening, book.opening), first = true)
        awake?.let { if (it.isHeld) it.release() }
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "geryon:vigil").apply {
            setReferenceCounted(false)
            acquire(rule.minutes * 60_000L + 2 * LONGEST_SONG_MS)
        }
        job = scope.launch {
            // Lets the one before put the volume back first.
            before?.cancel()
            before?.join()
            _trouble.value = null
            when {
                hear -> (book.closing ?: book.opening)?.let { song ->
                    tell(Vigil(Stage.Closing, song))
                    trying { sing(song, rule.closingSeconds, rule.swell) }
                }
                restarted -> if (songs.silenceEnds > 0) keep(book, rule, songs.silenceEnds)
                else -> {
                    songs.silenceEnds = 0
                    book.opening?.let { song ->
                        val another = book.closing?.let { it.onSpotify && it.uri != song.uri } == true
                        tell(Vigil(Stage.Opening, song, holdScreen = another))
                        trying { sing(song, rule.openingSeconds, rule.swell.opening, diesAway = true) }
                    }
                    keep(book, rule, System.currentTimeMillis() + rule.minutes * 60_000L)
                }
            }
            songs.silenceEnds = 0
            stopSelf()
        }
        return START_REDELIVER_INTENT
    }

    /** The silence, until [ends], and the closing song. */
    private suspend fun keep(book: SongBook, rule: Rule, ends: Long) {
        geryon.songs.silenceEnds = ends
        val closing = book.closing
        tell(Vigil(Stage.Silence, closing, ends - rule.minutes * 60_000L, ends))
        var tried = false
        while (true) {
            val left = ends - System.currentTimeMillis()
            if (left <= 0) break
            // At once, or if the phone was dark or elsewhere then, when geryon is next looked at.
            if (closing?.onSpotify == true && !tried && MainActivity.onScreen && left > LOAD_MS) {
                tried = true
                trying { load(closing) }
            }
            delay((ends - System.currentTimeMillis()).coerceIn(0, 1_000))
        }
        val opening = book.opening
        // Better the song it began with again than none.
        val song = if (closing?.onSpotify == true && !loaded(closing) && !MainActivity.onScreen && opening != null && (!opening.onSpotify || loaded(opening))) opening else closing
        tell(Vigil(Stage.Closing, song))
        // Someone with their eyes closed still has to know that the time is over.
        if (song == null || !trying { sing(song, rule.closingSeconds, rule.swell) }) chime()
    }

    /** Whether [what] went well; if not, why is kept for the user to read. */
    private suspend fun trying(what: suspend () -> Unit): Boolean = try {
        what()
        true
    } catch (e: Trouble) {
        Log.w(TAG, "Trouble with a song", e)
        _trouble.value = e.message
        false
    }

    /** Plays [song], or [seconds] of it. If it [diesAway] it does so even when it is played to its end. */
    private suspend fun sing(song: Song, seconds: Int, swell: Swell, diesAway: Boolean = false) {
        skipped = false
        if (song.onSpotify) singOnSpotify(song, seconds, swell, diesAway) else singFile(song, seconds, swell, diesAway)
    }

    private fun tell(vigil: Vigil, first: Boolean = false) {
        _vigil.value = vigil
        if (first) goForeground(vigil) else getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(vigil))
    }

    override fun onDestroy() {
        _vigil.value = null
        // Undoes what it did to the volume and the playback before this returns.
        scope.cancel()
        awake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private class Trouble(message: String) : Exception(message)

    private fun volume() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun setVolume(step: Int) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)

    private fun fullVolume(swell: Swell) = swell.fullStep(volume(), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))

    private suspend fun until(ms: Long, met: () -> Boolean): Boolean =
        withTimeoutOrNull(ms) {
            while (!met()) delay(100)
            true
        } == true

    /** Whether Spotify is at [song], perhaps under another id it goes by. */
    private fun loaded(song: Song): Boolean = spotify.player()?.trackUri.let { it != null && (it == song.uri || it == aliases[song.uri]) }

    /** Puts the song on in Spotify and pauses it at once, unheard, and comes back to geryon. */
    private suspend fun load(song: Song) {
        if (!spotify.allowed) throw Trouble(NO_ACCESS)
        if (loaded(song) && spotify.player()?.playing == false) return
        val before = volume()
        val was = spotify.player()?.trackUri
        // A track can come back under another id than the one asked for, so a change of track will do.
        fun there() = spotify.player()?.let { it.playing && it.trackUri != null && (it.trackUri == song.uri || it.trackUri != was) } == true
        try {
            setVolume(0)
            // Not to be covered while it loads: Spotify only heeds the link once it has the screen to itself.
            runCatching { spotify.open(song.uri) }.onFailure { throw Trouble("Spotify couldn't be opened.") }
            if (!until(LOAD_MS, ::there)) throw Trouble("Spotify didn't load the song. Is it online and signed in?")
            spotify.player()?.let { player ->
                player.trackUri?.let { aliases[song.uri] = it }
                player.title?.let { geryon.songs.name(song.uri, it, player.artist.orEmpty()) }
            }
        } finally {
            // Whatever it came to, nothing is to be heard yet.
            spotify.player()?.transportControls?.pause()
            withContext(NonCancellable) { until(2_000) { spotify.player()?.playing != true } }
            setVolume(before)
            // Only the home app may do this from behind another; if geryon isn't that, Spotify stays up.
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private suspend fun singOnSpotify(song: Song, seconds: Int, swell: Swell, diesAway: Boolean) {
        if (!spotify.allowed) throw Trouble(NO_ACCESS)
        if (!loaded(song) && MainActivity.onScreen) load(song)
        var before = volume()
        var full = fullVolume(swell)
        var set = 0
        try {
            setVolume(0)
            spotify.wake()
            if (!until(LOAD_MS) { spotify.player()?.trackUri != null }) throw Trouble("Spotify didn't wake, so the song didn't play.")
            if (!loaded(song)) throw Trouble("Spotify had something else on, so the song didn't play.")
            spotify.player()?.transportControls?.run { seekTo(0); play() }
            if (!until(LOAD_MS) { spotify.player()?.let { it.playing && it.at < 10_000 } == true }) {
                throw Trouble("Spotify didn't start the song.")
            }
            var stillFor = 0L
            while (true) {
                val player = spotify.player() ?: break
                if (!loaded(song)) break
                val at = player.at
                val end = (player.length - TAIL_MS).takeIf { player.length > 0 }
                val cut = cutAt(player.length, seconds) ?: end.takeIf { diesAway }
                if (skipped || at >= (cut ?: end ?: Long.MAX_VALUE)) break
                // Pausing it, from wherever, is to have done with it.
                stillFor = if (player.still) stillFor + TICK_MS else 0
                if (stillFor > PAUSED_MS) break
                // A hand on the volume keys: the rest goes on from there, and the phone stays at that.
                val now = volume()
                if (now != set) {
                    full = (now / swell.at(at, cut).coerceAtLeast(0.1f)).roundToInt().coerceIn(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                    before = full
                    set = now
                }
                val step = swell.stepAt(at, full, cut)
                if (step != set) {
                    setVolume(step)
                    set = step
                }
                delay(TICK_MS)
            }
        } finally {
            // Without this Spotify goes on to a song of its own choosing.
            spotify.player()?.transportControls?.pause()
            // It takes a moment to fall silent: loud again only after that.
            withContext(NonCancellable) { until(1_000) { spotify.player()?.playing != true } }
            setVolume(before)
        }
    }

    private suspend fun singFile(song: Song, seconds: Int, swell: Swell, diesAway: Boolean) {
        val before = volume()
        val full = fullVolume(swell)
        val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(sound).build()
        val player = MediaPlayer()
        var over = false
        try {
            runCatching {
                player.setAudioAttributes(sound)
                player.setDataSource(this, song.uri.toUri())
                player.prepare()
            }.onFailure { throw Trouble("${song.title} couldn't be read. Was the file moved?") }
            player.setVolume(0f, 0f)
            player.setOnCompletionListener { over = true }
            player.setOnErrorListener { _, _, _ -> over = true; true }
            audio.requestAudioFocus(focus)
            if (full != before) setVolume(full)
            player.start()
            val cut = cutAt(player.duration.toLong(), seconds) ?: player.duration.toLong().takeIf { diesAway }
            while (!over) {
                val at = player.currentPosition.toLong()
                if (skipped || (cut != null && at >= cut)) break
                swell.gainAt(at, cut).let { player.setVolume(it, it) }
                delay(100)
            }
        } finally {
            player.release()
            audio.abandonAudioFocusRequest(focus)
            if (full != before && volume() == full) setVolume(before)
        }
    }

    private suspend fun chime() {
        val tone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) ?: return
        tone.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        tone.play()
        delay(4_000)
        tone.stop()
    }

    private fun notification(vigil: Vigil): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, VigilService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_hourglass)
            .setContentTitle(getString(R.string.vigil_title))
            .setContentText(vigil.song?.title.takeIf { vigil.stage != Stage.Silence })
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // The time left is shown only by the ring round the cross, never in numbers.
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, getString(R.string.vigil_stop), stop).build())
            .build()
    }

    private fun goForeground(vigil: Vigil) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.vigil_channel), NotificationManager.IMPORTANCE_LOW),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification(vigil), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification(vigil))
        }
    }

    companion object {
        private const val TAG = "Vigil"
        private const val CHANNEL = "vigil"
        private const val NOTIFICATION_ID = 2
        private const val ACTION_STOP = "io.github.arboeckh.geryon.vigil.STOP"
        private const val HEAR = "hear"
        private const val NO_ACCESS = "geryon needs notification access to start songs in Spotify."

        private const val LOAD_MS = 15_000L
        private const val TICK_MS = 200L
        /** Stopping this much before the end keeps Spotify's next song from being heard. */
        private const val TAIL_MS = 600L
        private const val PAUSED_MS = 1_500L
        private const val LONGEST_SONG_MS = 60 * 60_000L

        /** The ids Spotify gave tracks it loaded, by the ones they were asked for by. */
        private val aliases = HashMap<String, String>()

        private val _vigil = MutableStateFlow<Vigil?>(null)

        /** The prayer being kept, if any. */
        val vigil: StateFlow<Vigil?> = _vigil.asStateFlow()

        private val _trouble = MutableStateFlow<String?>(null)

        /** Why a song of the last prayer didn't play. */
        val trouble: StateFlow<String?> = _trouble.asStateFlow()

        /** The same, once: it is forgotten when it has been read. */
        fun takeTrouble(): String? = _trouble.value.also { _trouble.value = null }

        /**
         * Begins a prayer as it is set, or only plays its closing song, to [hear] how it comes in.
         * Has to be called while geryon is on the screen: Spotify is opened from there.
         */
        fun start(context: Context, hear: Boolean = false) {
            ContextCompat.startForegroundService(context, Intent(context, VigilService::class.java).putExtra(HEAR, hear))
            _vigil.value = Vigil(if (hear) Stage.Closing else Stage.Opening, null)
        }

        private var skipped = false

        /** Has done with the song being sung, and goes on to what comes after it. */
        fun skipSong() {
            skipped = true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VigilService::class.java))
        }
    }
}
