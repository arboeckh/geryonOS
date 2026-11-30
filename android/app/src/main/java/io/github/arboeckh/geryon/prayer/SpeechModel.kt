package io.github.arboeckh.geryon.prayer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/** The offline speech model bundled with the app. Loaded once per process and kept. */
object SpeechModel {
    const val SAMPLE_RATE = 16_000

    private const val ASSET_DIR = "speech-model"

    /** Bump when the bundled model changes, so it is unpacked again. */
    private const val VERSION = "small-en-us-0.15"

    private val lock = Mutex()
    private var model: Model? = null

    /** Takes a second or two the first time (unpack, then load). */
    suspend fun load(context: Context): Model = lock.withLock {
        // Kept inside the IO block, so leaving the screen mid-load doesn't throw the model away.
        model ?: withContext(Dispatchers.IO) { Model(unpack(context.applicationContext).path).also { model = it } }
    }

    /** A recogniser that listens for the prayer. Close it when done. */
    fun recognizer(model: Model): Recognizer =
        Recognizer(model, SAMPLE_RATE.toFloat(), JSONArray(JesusPrayer.grammar).toString())

    /** Feeds one buffer of 16-bit mono audio through [recognizer] into [follower]. */
    fun feed(recognizer: Recognizer, follower: PrayerFollower, samples: ShortArray, count: Int) {
        if (recognizer.acceptWaveForm(samples, count)) {
            follower.onFinal(JSONObject(recognizer.result).optString("text"))
        } else {
            follower.onPartial(JSONObject(recognizer.partialResult).optString("partial"))
        }
    }

    /** Vosk reads plain files, so the model is copied out of the APK once. */
    private fun unpack(context: Context): File {
        val dir = File(context.noBackupFilesDir, ASSET_DIR)
        val marker = File(dir, ".version")
        if (marker.exists() && marker.readText() == VERSION) return dir

        dir.deleteRecursively()
        copy(context, ASSET_DIR, dir)
        marker.writeText(VERSION)
        return dir
    }

    private fun copy(context: Context, asset: String, target: File) {
        val children = context.assets.list(asset).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(asset).use { input -> target.outputStream().use { input.copyTo(it) } }
        } else {
            children.forEach { copy(context, "$asset/$it", File(target, it)) }
        }
    }
}
