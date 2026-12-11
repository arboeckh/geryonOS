package io.github.arboeckh.geryon.key

import android.content.Context
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.util.Log
import androidx.core.util.AtomicFile
import io.github.arboeckh.geryon.block.GeryonJson
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The hardware key set on this phone, if any, kept only in the app's own files. While one is set the
 * unlock tag no longer opens the way down: only the key does, and only the key can be released.
 */
class HardwareKeyStore(context: Context) {
    private val file = AtomicFile(File(File(context.filesDir, "key").apply { mkdirs() }, "key.json"))
    private val _key = MutableStateFlow(read())

    val key: StateFlow<HardwareKey?> = _key.asStateFlow()

    val isSet: Boolean get() = _key.value != null

    /** Keeps [key] as the one that is needed from now on. A key already set can't be swapped for another. */
    @Synchronized
    fun set(key: HardwareKey) {
        check(_key.value == null) { "A key is already set." }
        write(GeryonJson.encodeToString(HardwareKey.serializer(), key))
        _key.value = key
    }

    /**
     * Stops needing the key. Only call this once [proof] shows the set key itself was just held to
     * the phone; there is deliberately no other way.
     */
    @Synchronized
    fun release(proof: KeyProof) {
        if (proof != KeyProof.Verified) return
        file.delete()
        _key.value = null
    }

    private fun read(): HardwareKey? {
        if (!file.baseFile.exists()) return null
        return runCatching { GeryonJson.decodeFromString(HardwareKey.serializer(), file.readFully().decodeToString()) }
            // Unreadable is not the same as unset: keep needing a key nobody can answer for rather than
            // quietly let the unlock tag back in. Only clearing the app's data gets past that.
            .onFailure { Log.e(TAG, "Couldn't read the hardware key", it) }
            .getOrElse { HardwareKey(keyHandle = "", publicKey = "", setAt = 0) }
    }

    private fun write(json: String) {
        val out = file.startWrite()
        try {
            out.write(json.encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    private companion object {
        const val TAG = "HardwareKeyStore"
    }
}

/** Talks to a security key held to the phone, during the reader callback. Null if it can't speak ISO 7816. */
private fun <T> withIsoDep(tag: Tag, block: (ApduChannel) -> T): T? {
    val iso = IsoDep.get(tag) ?: return null
    return iso.use {
        it.connect()
        // Making a credential takes the key a moment.
        it.timeout = 5_000
        block(ApduChannel(it::transceive))
    }
}

/** Makes a credential, behind [pin], on the security key held to the phone; not to be kept until it is proven. Binder thread. */
fun createKey(tag: Tag, pin: String, now: Long = System.currentTimeMillis()): Result<HardwareKey> =
    runCatching { withIsoDep(tag) { Fido.create(it, pin, now) } ?: Result.failure(NotAKeyException()) }
        .getOrElse { Result.failure(it) }

/** Asks whatever was held to the phone to prove, with [pin], that it is [key]. Binder thread. */
fun proveKey(tag: Tag, key: HardwareKey, pin: String?): KeyProof =
    runCatching { withIsoDep(tag) { Fido.prove(it, key, pin) } ?: KeyProof.NotAKey }
        .getOrElse { KeyProof.Failed("Couldn't read the key (${it.message ?: it.javaClass.simpleName}). Hold it still and try again.") }
