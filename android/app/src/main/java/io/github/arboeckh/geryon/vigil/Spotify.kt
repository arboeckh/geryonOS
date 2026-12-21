package io.github.arboeckh.geryon.vigil

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.net.toUri

/**
 * Spotify, as far as another app can work it without being registered with Spotify. Its media
 * session answers play, pause and seek, but ignores being asked for a particular track; only
 * opening the track's link, which brings Spotify up on the screen, loads one.
 */
class Spotify(private val context: Context) {
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val access = ComponentName(context, SpotifyAccess::class.java)

    val installed: Boolean get() = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null

    /** Whether the user has given geryon the notification access it takes to work another app's playback. */
    val allowed: Boolean
        get() = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(access)

    /** The system's page where that access is given. */
    fun askAccess(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, access.flattenToString())
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }

    /** Spotify's playback, or null while it isn't running or access isn't given. */
    fun player(): MediaController? =
        runCatching { sessions.getActiveSessions(access) }.getOrDefault(emptyList()).firstOrNull { it.packageName == PACKAGE }

    /** The track Spotify is at now, playing or paused. */
    fun current(): Song? = player()?.let { p ->
        val uri = p.trackUri?.let(::spotifyTrackIn) ?: return null
        Song(uri, p.title ?: UNNAMED, p.artist.orEmpty())
    }

    /** Presses play on Spotify itself, which wakes it even when Android has frozen or ended it. */
    fun wake() {
        val button = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(PACKAGE)
        val receiver = context.packageManager.queryBroadcastReceivers(button, 0).firstOrNull()?.activityInfo ?: return
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            context.sendBroadcast(
                Intent(Intent.ACTION_MEDIA_BUTTON)
                    .setComponent(ComponentName(receiver.packageName, receiver.name))
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)),
            )
        }
    }

    /** Opens a track in Spotify, which starts playing it. */
    fun open(uri: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri.toUri()).setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    companion object {
        const val PACKAGE = "com.spotify.music"
    }
}

val MediaController.trackUri: String? get() = metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
val MediaController.title: String? get() = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
val MediaController.artist: String? get() = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
val MediaController.length: Long get() = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
val MediaController.playing: Boolean get() = playbackState?.state == PlaybackState.STATE_PLAYING

/** Paused or stopped, rather than waiting for the network. */
val MediaController.still: Boolean
    get() = playbackState?.state.let { it == PlaybackState.STATE_PAUSED || it == PlaybackState.STATE_STOPPED }

/** Where in the track it is now, in ms: a session only says where it was when it last changed. */
val MediaController.at: Long
    get() {
        val s = playbackState ?: return 0
        return if (playing) s.position + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else s.position
    }
