package io.github.arboeckh.geryon.prayer

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.math.sqrt

/** One update from the microphone: how far into the prayer, and how loud it is right now (0..1). */
data class Hearing(val progress: Int, val level: Float)

/**
 * Listens on the microphone until [follower] has heard the whole prayer. The mic is open only
 * while the flow is being collected; audio is recognised in memory and never stored.
 * The caller must hold RECORD_AUDIO. Fails if the microphone can't be opened or read.
 */
@SuppressLint("MissingPermission")
fun listenForPrayer(context: Context, follower: PrayerFollower): Flow<Hearing> = flow {
    val model = SpeechModel.load(context)
    val rate = SpeechModel.SAMPLE_RATE
    val buffer = ShortArray(rate / 10) // 100 ms
    val minBytes = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)

    SpeechModel.recognizer(model).use { recognizer ->
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            rate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBytes, buffer.size * 4),
        )
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "Couldn't open the microphone" }
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "The microphone is in use" }
            emit(Hearing(follower.progress, 0f))

            while (!follower.complete) {
                currentCoroutineContext().ensureActive()
                val n = record.read(buffer, 0, buffer.size)
                check(n >= 0) { "Lost the microphone" }
                SpeechModel.feed(recognizer, follower, buffer, n)
                emit(Hearing(follower.progress, loudness(buffer, n)))
            }
        } finally {
            record.release()
        }
    }
}.flowOn(Dispatchers.IO)

private fun loudness(samples: ShortArray, count: Int): Float {
    if (count <= 0) return 0f
    var sum = 0.0
    for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
    // Square root again so quiet speech still visibly moves the light.
    return sqrt(sqrt(sum / count) / 6_000).toFloat().coerceIn(0f, 1f)
}
