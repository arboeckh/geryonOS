package io.github.arboeckh.geryon.vigil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongTest {
    private val id = "21aOLjTFH10qpcgy6vvvXP"
    private val a = Song("spotify:track:$id", "O Euchari")
    private val b = Song("content://files/1", "Salve Regina")

    @Test fun `a track is found in whatever Spotify shares`() {
        val uri = "spotify:track:$id"
        assertEquals(uri, spotifyTrackIn("https://open.spotify.com/track/$id?si=abc123"))
        assertEquals(uri, spotifyTrackIn("https://open.spotify.com/intl-de/track/$id"))
        assertEquals(uri, spotifyTrackIn("Listen to this: https://open.spotify.com/track/$id"))
        assertEquals(uri, spotifyTrackIn(uri))
    }

    @Test fun `an album, a playlist or another site is not a track`() {
        assertNull(spotifyTrackIn("https://open.spotify.com/album/$id"))
        assertNull(spotifyTrackIn("https://example.com/track/$id"))
        assertNull(spotifyTrackIn("https://open.spotify.com/track/short"))
    }

    @Test fun `the first song kept begins and ends a prayer until another is chosen`() {
        val book = SongBook().with(a).with(b)
        assertEquals(a to a, book.opening to book.closing)
        assertEquals(a to b, book.copy(closingUri = b.uri).let { it.opening to it.closing })
    }

    @Test fun `keeping a song again renames it in place`() {
        val book = SongBook().with(a).with(b).with(a.copy(title = "O Euchari in leta via"))
        assertEquals(listOf("O Euchari in leta via", "Salve Regina"), book.songs.map { it.title })
    }

    @Test fun `a removed song no longer begins or ends a prayer`() {
        val book = SongBook().with(a).with(b).copy(closingUri = b.uri).without(a.uri)
        assertNull(book.opening)
        assertEquals(b, book.closing)
    }

    @Test fun `a song cut short dies away, and one played whole doesn't`() {
        val swell = Swell(from = 35, seconds = 30, outSeconds = 10)
        assertEquals(1f, swell.at(50_000, cut = 60_000), 0.001f)
        assertEquals(0.5f, swell.at(55_000, cut = 60_000), 0.001f)
        assertEquals(0f, swell.at(60_000, cut = 60_000), 0.001f)
        assertEquals(1f, swell.at(60_000, cut = null), 0.001f)
    }

    @Test fun `the opening song is at full from the start and gone at its end`() {
        val swell = Swell(from = 35, seconds = 30, outSeconds = 10).opening
        assertEquals(18, swell.stepAt(0, 18, cut = 60_000))
        assertEquals(18, swell.stepAt(49_000, 18, cut = 60_000))
        assertEquals(0, swell.stepAt(60_000, 18, cut = 60_000))
    }

    @Test fun `a song is cut only where it would have gone on`() {
        assertEquals(60_000L, cutAt(length = 200_000, seconds = 60))
        assertNull(cutAt(length = 200_000, seconds = 0))
        assertNull(cutAt(length = 45_000, seconds = 60))
    }

    @Test fun `the volume climbs one step at a time from where it begins to full`() {
        val swell = Swell(from = 35, seconds = 30)
        val steps = (0L..30_000L step 200).map { swell.stepAt(it, 18) }
        assertEquals((7..18).toList(), steps.distinct())
        assertEquals(18, swell.stepAt(300_000, 18))
    }

    @Test fun `it can begin in silence, or be at full at once`() {
        assertEquals(0, Swell(from = 0, seconds = 60).stepAt(0, 18))
        assertEquals(18, Swell(from = 0, seconds = 60).stepAt(60_000, 18))
        assertEquals(18, Swell(from = 0, seconds = 0).stepAt(0, 18))
        assertEquals(18, Swell(from = 100, seconds = 60).stepAt(0, 18))
    }

    @Test fun `a file is played softer than the steps say, and full at the end`() {
        val swell = Swell(from = 50, seconds = 30)
        assertEquals(0.25f, swell.gainAt(0), 0.001f)
        assertEquals(1f, swell.gainAt(30_000), 0.001f)
    }

    @Test fun `full is the phone's own volume unless it is set`() {
        assertEquals(18, Swell(full = 0).fullStep(now = 18, max = 25))
        assertEquals(8, Swell(full = 0).fullStep(now = 0, max = 25))
        assertEquals(15, Swell(full = 60).fullStep(now = 3, max = 25))
        assertEquals(1, Swell(full = 5).fullStep(now = 3, max = 7))
    }
}
