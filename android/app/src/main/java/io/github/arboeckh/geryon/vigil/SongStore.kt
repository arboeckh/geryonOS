package io.github.arboeckh.geryon.vigil

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/** The songs kept for a prayer, and everything else about it that the user has set. */
class SongStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("vigil", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _book = MutableStateFlow(
        prefs.getString(BOOK, null)?.let { runCatching { json.decodeFromString<SongBook>(it) }.getOrNull() } ?: SongBook(),
    )
    val book: StateFlow<SongBook> = _book.asStateFlow()

    private val _rule = MutableStateFlow(
        prefs.getString(RULE, null)?.let { runCatching { json.decodeFromString<Rule>(it) }.getOrNull() } ?: Rule(),
    )
    val rule: StateFlow<Rule> = _rule.asStateFlow()

    fun setRule(rule: Rule) {
        _rule.value = rule
        prefs.edit { putString(RULE, json.encodeToString(rule)) }
    }

    /** When the silence now being kept is over, for a service that Android has ended and brought back. */
    var silenceEnds: Long
        get() = prefs.getLong(ENDS, 0)
        set(value) = prefs.edit(commit = true) { putLong(ENDS, value) }

    private fun change(how: (SongBook) -> SongBook) {
        val next = _book.updateAndGet(how)
        prefs.edit { putString(BOOK, json.encodeToString(next)) }
    }

    fun keep(song: Song) = change { it.with(song) }

    /** Null for a prayer that begins in silence. */
    fun openWith(uri: String?) = change { it.copy(openingUri = uri) }

    fun closeWith(uri: String?) = change { it.copy(closingUri = uri) }

    fun remove(uri: String) {
        change { it.without(uri) }
        if (!uri.startsWith("spotify:")) {
            runCatching { context.contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    /** Says what a kept song is called, if it is still kept. */
    fun name(uri: String, title: String, by: String) = change { book ->
        if (book.songs.any { it.uri == uri }) book.with(Song(uri, title, by)) else book
    }

    /** Keeps a Spotify track, and asks Spotify's public page for its name. */
    fun keepTrack(uri: String) {
        if (_book.value.songs.any { it.uri == uri }) return
        keep(Song(uri, UNNAMED))
        scope.launch {
            // Without a network it stays unnamed until the first time it is loaded in Spotify.
            runCatching { lookUp(uri.substringAfterLast(':')) }
                .onFailure { Log.w("Vigil", "Couldn't look up $uri", it) }
                .getOrNull()?.let { (title, by) -> name(uri, title, by) }
        }
    }

    /** Keeps a sound file the user picked, and the right to read it from now on. */
    fun keepFile(uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        scope.launch {
            val tags = runCatching {
                MediaMetadataRetriever().use {
                    it.setDataSource(context, uri)
                    it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) to it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                }
            }.getOrNull()
            keep(Song(uri.toString(), tags?.first?.ifBlank { null } ?: fileName(uri) ?: "Sound file", tags?.second.orEmpty()))
        }
    }

    private fun fileName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull()

    /** A track's title and artists, from the page Spotify serves for showing it on websites. */
    private fun lookUp(id: String): Pair<String, String>? {
        val http = URL("https://open.spotify.com/embed/track/$id").openConnection() as HttpURLConnection
        http.connectTimeout = 10_000
        http.readTimeout = 10_000
        val page = try {
            http.inputStream.bufferedReader().use { it.readText() }
        } finally {
            http.disconnect()
        }
        val data = page.substringAfter("id=\"__NEXT_DATA__\"", "").substringAfter('>').substringBefore("</script>")
        val track = json.parseToJsonElement(data).find("entity") as? JsonObject ?: return null
        val title = track["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val by = (track["artists"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
        return title to by.joinToString(", ")
    }

    private fun JsonElement.find(key: String): JsonElement? = when (this) {
        is JsonObject -> this[key] ?: values.firstNotNullOfOrNull { it.find(key) }
        is JsonArray -> firstNotNullOfOrNull { it.find(key) }
        else -> null
    }

    private companion object {
        const val BOOK = "songs"
        const val RULE = "rule"
        const val ENDS = "silence-ends"
    }
}
