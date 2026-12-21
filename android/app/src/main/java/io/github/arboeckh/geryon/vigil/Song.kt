package io.github.arboeckh.geryon.vigil

import kotlinx.serialization.Serializable
import kotlin.math.ceil

// What a prayer begins and ends with, and how it swells and dies away. Kept free of Android so it can be unit tested.

/** A song to begin or end a prayer with: a Spotify track, or a sound file on the phone. */
@Serializable
data class Song(
    /** `spotify:track:<id>`, or the content address of a file. */
    val uri: String,
    val title: String,
    val by: String = "",
) {
    val onSpotify: Boolean get() = uri.startsWith(SPOTIFY_TRACK)
}

private const val SPOTIFY_TRACK = "spotify:track:"

/** Until Spotify has said what a track is called. */
const val UNNAMED = "Spotify song"

private val trackLink = Regex("""(?:spotify:track:|open\.spotify\.com/(?:[\w-]+/)*track/)([A-Za-z0-9]{22})(?![A-Za-z0-9])""")

/** The address of the track in a link or text shared from Spotify, or null if it holds none. */
fun spotifyTrackIn(text: String): String? = trackLink.find(text)?.let { SPOTIFY_TRACK + it.groupValues[1] }

/** The songs kept, and which of them a prayer begins and ends with: the same, two, or none. */
@Serializable
data class SongBook(val songs: List<Song> = emptyList(), val openingUri: String? = null, val closingUri: String? = null) {
    val opening: Song? get() = songs.firstOrNull { it.uri == openingUri }
    val closing: Song? get() = songs.firstOrNull { it.uri == closingUri }

    /** With [song] added, or told anew if it was there. The first one kept both begins and ends a prayer. */
    fun with(song: Song): SongBook = when {
        songs.any { it.uri == song.uri } -> copy(songs = songs.map { if (it.uri == song.uri) song else it })
        songs.isEmpty() -> SongBook(listOf(song), song.uri, song.uri)
        else -> copy(songs = songs + song)
    }

    fun without(uri: String) = SongBook(
        songs.filter { it.uri != uri },
        openingUri.takeIf { it != uri },
        closingUri.takeIf { it != uri },
    )
}

/** Everything about a centering prayer that can be set, except its songs. */
@Serializable
data class Rule(
    /** The silence between the two songs. */
    val minutes: Int = 20,
    /** How many seconds of the opening song are played; 0 is all of it. */
    val openingSeconds: Int = 0,
    val closingSeconds: Int = 0,
    val swell: Swell = Swell(),
)

/** How the songs lead into the silence and out of it: the opening one dies away, the closing one swells. */
@Serializable
data class Swell(
    /** How loud the closing song begins, in percent of its full volume. */
    val from: Int = 35,
    /** How long it takes to come up to its full volume. */
    val seconds: Int = 30,
    /** How long the opening song takes to die away; the closing one too, if it is cut short. */
    val outSeconds: Int = 10,
    /** Their full volume, in percent of the loudest the phone goes; 0 is whatever the phone is set to. */
    val full: Int = 0,
) {
    /** For the opening song: at its full volume from the start. */
    val opening: Swell get() = copy(from = 100)

    /** How far up it is, 0 to 1, [elapsed] ms into a song that dies away by [cut], if it does. */
    fun at(elapsed: Long, cut: Long? = null): Float {
        val start = from / 100f
        val along = if (seconds <= 0) 1f else (elapsed / (seconds * 1000f)).coerceIn(0f, 1f)
        val up = start + (1 - start) * along
        if (cut == null || outSeconds <= 0) return up
        return minOf(up, ((cut - elapsed) / (outSeconds * 1000f)).coerceIn(0f, 1f))
    }

    /**
     * The phone's volume step [elapsed] ms into the song, for a full volume of [target]. The steps
     * are evenly spaced: each is about as much louder to the ear as the last.
     */
    fun stepAt(elapsed: Long, target: Int, cut: Long? = null): Int =
        ceil(at(elapsed, cut) * target - 0.001f).toInt().coerceIn(0, target)

    /** How loud a file is played [elapsed] ms in, 0 to 1: squared, so that it sounds even to the ear. */
    fun gainAt(elapsed: Long, cut: Long? = null): Float = at(elapsed, cut).let { it * it }

    /**
     * The volume step it ends up at, on a phone that goes up to [max] and is at [now]. Left to the
     * phone, it is still never so low that the end of the prayer would be missed.
     */
    fun fullStep(now: Int, max: Int): Int =
        if (full > 0) ceil(max * full / 100f).toInt().coerceIn(1, max) else now.coerceAtLeast(max / 3)
}

/** Where a song [length] ms long is cut to play only [seconds] of it, or null if it plays to its end. */
fun cutAt(length: Long, seconds: Int): Long? = (seconds * 1000L).takeIf { seconds > 0 && (length <= 0 || it < length) }
