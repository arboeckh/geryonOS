package io.github.arboeckh.geryon

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import io.github.arboeckh.geryon.key.KeyProof
import io.github.arboeckh.geryon.key.createKey
import io.github.arboeckh.geryon.key.proveKey
import io.github.arboeckh.geryon.nfc.TagScan
import io.github.arboeckh.geryon.nfc.firstUri
import io.github.arboeckh.geryon.nfc.geryonIdFrom
import io.github.arboeckh.geryon.nfc.readTag
import io.github.arboeckh.geryon.nfc.toHex
import io.github.arboeckh.geryon.nfc.writeGeryonTag
import io.github.arboeckh.geryon.ui.AppModel
import io.github.arboeckh.geryon.ui.GeryonRoot
import io.github.arboeckh.geryon.ui.GeryonTheme
import io.github.arboeckh.geryon.ui.NfcStatus
import io.github.arboeckh.geryon.ui.isHomeApp
import io.github.arboeckh.geryon.vigil.spotifyTrackIn

class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private var nfcAdapter: NfcAdapter? = null
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        // Only on a fresh launch: after rotation the same intent would run the tag action twice.
        if (savedInstanceState == null) {
            handleTagIntent(intent)
            handleShared(intent)
        }

        setContent {
            GeryonTheme { GeryonRoot(model) }
        }
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter
        model.nfcStatus = when {
            adapter == null -> NfcStatus.Unavailable
            !adapter.isEnabled -> NfcStatus.Off
            else -> NfcStatus.Ready
        }
        model.isHomeApp = isHomeApp(this)
        onScreen = true
        model.onResumed()
        // While geryon is in the foreground it reads every tag itself instead of
        // letting Android dispatch intents to other apps.
        adapter?.enableReaderMode(this, this, READER_FLAGS, null)
    }

    override fun onPause() {
        super.onPause()
        onScreen = false
        nfcAdapter?.disableReaderMode(this)
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone stops the activity too, but nobody has left.
        if (!isChangingConfigurations) model.onLeftForeground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The Home button, when geryon is the home screen.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) model.goHome()
        handleTagIntent(intent)
        handleShared(intent)
    }

    /** A song was shared to geryon from Spotify: keep it for the prayer. */
    private fun handleShared(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val track = intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::spotifyTrackIn)
        if (track == null) {
            model.report("That is not a song from Spotify.")
            return
        }
        geryon.songs.keepTrack(track)
        model.openVigilRule()
    }

    /** The app was launched (or brought forward) by tapping a geryon tag. */
    private fun handleTagIntent(intent: Intent?) {
        if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return
        val tag = IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)
        val ndef = IntentCompat.getParcelableArrayExtra(intent, NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            ?.firstOrNull() as? NdefMessage
        val uri = intent.data ?: firstUri(ndef)
        val scan = TagScan(
            uid = tag?.id?.toHex() ?: "unknown",
            geryonId = geryonIdFrom(uri),
            uri = uri?.toString(),
            source = TagScan.Source.LaunchedApp,
        )
        model.onTagRead(scan, geryon.blocks, geryon.hardwareKey.isSet)
    }

    /**
     * Called on a binder thread for every tag tapped while the app is in the foreground.
     * While the write screen is open the tag is given that screen's id, whatever it held before
     * (the tag is only connected during this callback, so the write has to happen here). The same
     * goes for talking to a hardware key: making it the key on the set-key screen, and, while one
     * is set, asking anything that isn't a geryon tag to prove it is that key, with the PIN typed.
     */
    override fun onTagDiscovered(tag: Tag) {
        val id = model.writing
        val keys = geryon.hardwareKey
        val key = keys.key.value
        when {
            id != null -> {
                val result = writeGeryonTag(tag, packageName, id)
                runOnUiThread { model.onTagWritten(result) }
            }
            model.settingKey -> {
                // First tap: make the credential. Second tap: see the key answer for it with its PIN.
                val pin = model.keyPin
                val made = model.madeKey
                when {
                    model.pinProblem() != null -> runOnUiThread { model.onKeyWithoutPin() }
                    made == null -> {
                        val result = createKey(tag, pin)
                        runOnUiThread { model.onKeyMade(result) }
                    }
                    else -> {
                        val proof = proveKey(tag, made, pin)
                        runOnUiThread { model.onMadeKeyProof(proof, keys) }
                    }
                }
            }
            else -> {
                val scan = readTag(tag)
                val proof = if (key != null && scan.geryonId == null) proveKey(tag, key, model.pinForKey) else KeyProof.NotAKey
                runOnUiThread {
                    if (proof == KeyProof.NotAKey) model.onTagRead(scan, geryon.blocks, keys.isSet)
                    else model.onKeyProof(proof, keys, geryon.blocks)
                }
            }
        }
    }

    companion object {
        /** Whether geryon is what is being looked at. */
        var onScreen = false
            private set

        private const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
    }
}
