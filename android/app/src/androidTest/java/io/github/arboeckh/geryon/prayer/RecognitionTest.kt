package io.github.arboeckh.geryon.prayer

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs the bundled speech model on the device against synthesised speech (macOS `say`,
 * 16 kHz mono), in the same 100 ms pieces the microphone delivers.
 */
@RunWith(AndroidJUnit4::class)
class RecognitionTest {

    @Test fun hearsThePrayer() = assertEquals(12, wordsHeard("prayer.wav"))

    @Test fun hearsThePrayerSaidWithPauses() = assertEquals(12, wordsHeard("prayer_slow.wav"))

    @Test fun otherTalkDoesNotUnlock() {
        val heard = wordsHeard("other.wav")
        assertTrue("other talk advanced $heard words", heard <= 2)
    }

    @Test fun halfThePrayerStaysHalf() = assertEquals(6, wordsHeard("unfinished.wav"))

    /** The recogniser must not finish the sentence on the speaker's behalf. */
    @Test fun leavingOffTheLastWordDoesNotUnlock() {
        val heard = wordsHeard("no_last_word.wav")
        assertTrue("unsaid words were heard: $heard", heard < 12)
    }

    private fun wordsHeard(asset: String): Int = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val model = SpeechModel.load(instrumentation.targetContext)
        val samples = pcm(instrumentation.context.assets.open(asset).use { it.readBytes() })
        // A second of silence lets the recogniser close the last utterance.
        val audio = samples + ShortArray(SpeechModel.SAMPLE_RATE)

        val follower = PrayerFollower()
        SpeechModel.recognizer(model).use { recognizer ->
            audio.toList().chunked(SpeechModel.SAMPLE_RATE / 10).forEach { piece ->
                SpeechModel.feed(recognizer, follower, piece.toShortArray(), piece.size)
            }
        }
        Log.i("RecognitionTest", "$asset: ${follower.progress} words")
        follower.progress
    }

    /** The samples of a WAV file: whatever follows its "data" chunk header. */
    private fun pcm(wav: ByteArray): ShortArray {
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        while (at + 8 <= wav.size) {
            val id = String(wav, at, 4)
            val length = buffer.getInt(at + 4)
            if (id == "data") {
                val count = minOf(length, wav.size - at - 8) / 2
                return ShortArray(count) { buffer.getShort(at + 8 + it * 2) }
            }
            at += 8 + length + (length and 1)
        }
        error("No audio in WAV")
    }
}
