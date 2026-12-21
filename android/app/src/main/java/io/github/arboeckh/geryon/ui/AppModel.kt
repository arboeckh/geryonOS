package io.github.arboeckh.geryon.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.arboeckh.geryon.block.BlockRepository
import io.github.arboeckh.geryon.block.Defaults
import io.github.arboeckh.geryon.block.ScanOutcome
import io.github.arboeckh.geryon.block.TagAction
import io.github.arboeckh.geryon.key.HardwareKey
import io.github.arboeckh.geryon.key.HardwareKeyStore
import io.github.arboeckh.geryon.key.KeyProof
import io.github.arboeckh.geryon.key.Fido
import io.github.arboeckh.geryon.key.KeyException
import io.github.arboeckh.geryon.key.NotAKeyException
import io.github.arboeckh.geryon.key.WrongPinException
import io.github.arboeckh.geryon.nfc.TagScan

enum class NfcStatus { Unavailable, Off, Ready }

/** Everywhere the app can be. Home is in the light; the rest are pushed on top of it. */
sealed interface Screen {
    /** The light and the two tiers below it; where the app opens, and the phone's home screen. */
    data object Home : Screen

    /** The way down from the wood, circle by circle, to what is held. Only an unlock tag opens it. */
    data object Descent : Screen

    /** Say the prayer to open [targetId] for [minutes]. */
    data class Pray(val targetId: String, val minutes: Int) : Screen

    /** The centering prayer being kept. */
    data object Vigil : Screen

    /** Everything about it that can be set. */
    data object VigilRule : Screen

    /** What guards the phone, and the two tags. */
    data object Wards : Screen

    /** Waiting for a tag to be held to the phone, to make it the tag with id [tagId]. */
    data class WriteTag(val tagId: String) : Screen

    /** Waiting for a hardware key to be held to the phone, to make it the one that is needed. */
    data object SetKey : Screen

    /** Waiting for the hardware key that was set to be held to the phone, to stop needing it. */
    data object ReleaseKey : Screen

    /** The hardware key was held to the phone: type its PIN and hold it again to open the way down. */
    data object OpenWithKey : Screen
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val top: Screen get() = stack.last()

    fun push(screen: Screen) {
        stack += screen
    }

    fun replaceTop(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun home() {
        stack.clear()
        stack += Screen.Home
    }

    /** Takes down the descent and any prayer said in it: they are only ever there because a tag was tapped. */
    fun closeDescent() {
        stack.removeAll { it is Screen.Descent || it is Screen.Pray }
    }

    /** Returns false when there's nowhere to go back to (let the system finish the activity). */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}

data class OutcomeMessage(val text: String, val at: Long = System.currentTimeMillis())

/**
 * UI state that outlives recomposition and rotation: where we are, and what the last tag did.
 * The activity feeds it NFC events; screens read it.
 */
class AppModel : ViewModel() {
    val nav = Navigator()

    var nfcStatus by mutableStateOf(NfcStatus.Unavailable)

    /** The apps of the first two tiers, once read; kept so that coming home doesn't show an empty page first. */
    var homeApps by mutableStateOf<List<HomeApp>?>(null)

    /** How far down the home screen is: [AtLight], [FirstTier] or [SecondTier]. */
    var layer by mutableIntStateOf(AtLight)
        private set

    /** The cross has been signed and the second tier is open, until home is come back to the light. */
    var secondOpen by mutableStateOf(false)
        private set

    /** Goes up each time the home screen is put back in the light, so that its pages start afresh. */
    var homecomings by mutableIntStateOf(0)
        private set

    /** Whether pressing Home brings up geryon. */
    var isHomeApp by mutableStateOf(false)

    /** Bumped in onResume so screens re-check things like enforcer status. */
    var resumeCount by mutableIntStateOf(0)
        private set

    /** What the last scanned tag did, shown on the page for a moment. */
    var lastOutcome by mutableStateOf<OutcomeMessage?>(null)
        private set

    /** The unlock tag that called up the circle: it limits what is offered and for how long. */
    var tagGrant by mutableStateOf<ScanOutcome.PickGrant?>(null)

    /** How far the wheel of the descent has been turned, in degrees. Kept while the prayer is said. */
    val descentTurn = mutableFloatStateOf(0f)

    /** A restore tag was just tapped: show the circle breaking until this is dismissed. */
    var restored by mutableStateOf(false)

    /** On the write screen: the tag was written. */
    var written by mutableStateOf(false)
        private set

    /** On the write screen: why the last try failed. */
    var writeError by mutableStateOf<String?>(null)
        private set

    /** The id the next tag held to the phone should be given, while the write screen is up. */
    val writing: String? get() = (nav.top as? Screen.WriteTag)?.tagId?.takeUnless { written }

    /** On a hardware key screen: the key was set, or released. */
    var keyDone by mutableStateOf(false)
        private set

    /** On a hardware key screen: why the last try failed. */
    var keyError by mutableStateOf<String?>(null)
        private set

    /**
     * The PIN typed on a hardware key screen, for the key to check when it is held to the phone.
     * Never kept: it is cleared after every try and whenever a key screen is left.
     */
    var keyPin by mutableStateOf("")

    private val onKeyScreen: Boolean
        get() = nav.top.let { it == Screen.SetKey || it == Screen.ReleaseKey || it == Screen.OpenWithKey }

    /**
     * On the set-key screen: the credential the key made on the first tap, not kept until a second
     * tap shows the key answering for it with its PIN.
     */
    var madeKey by mutableStateOf<HardwareKey?>(null)
        private set

    /** Whether the next thing held to the phone should be made the hardware key. */
    val settingKey: Boolean get() = nav.top == Screen.SetKey && !keyDone

    /** The PIN to send to a key held to the phone now, or null if none has been typed (or this isn't the place). */
    val pinForKey: String? get() = keyPin.takeIf { onKeyScreen && !keyDone && it.isNotEmpty() }

    fun onResumed() {
        resumeCount++
    }

    /** The home screen has come to rest on [page]. Back in the light, the second tier is shut again. */
    fun restAt(page: Int) {
        layer = page
        if (page == AtLight) secondOpen = false
    }

    /** The cross at the threshold has been signed. */
    fun openSecondTier() {
        secondOpen = true
    }

    private fun toTheLight() {
        restAt(AtLight)
        homecomings++
    }

    /** Home was pressed: whatever was open, it is the light again. */
    fun goHome() {
        nav.home()
        toTheLight()
    }

    /**
     * Something else has the screen. Nothing below the light stays open: not the second tier, and
     * not the way down, which takes another tap of the tag.
     */
    fun onLeftForeground() {
        keyPin = ""
        nav.closeDescent()
        tagGrant = null
        toTheLight()
    }

    fun openVigil() {
        if (nav.top != Screen.Vigil) nav.push(Screen.Vigil)
    }

    fun openVigilRule() {
        if (nav.top != Screen.VigilRule) nav.push(Screen.VigilRule)
    }

    fun report(text: String) {
        lastOutcome = OutcomeMessage(text)
    }

    /** Opens the prayer for a target, replacing one that is already up. */
    fun pray(targetId: String, minutes: Int) {
        val screen = Screen.Pray(targetId, minutes)
        if (nav.top is Screen.Pray) nav.replaceTop(screen) else nav.push(screen)
    }

    fun startWriting(tagId: String) {
        written = false
        writeError = null
        nav.push(Screen.WriteTag(tagId))
    }

    fun startSettingKey() = openKeyScreen(Screen.SetKey)

    fun startReleasingKey() = openKeyScreen(Screen.ReleaseKey)

    private fun openKeyScreen(screen: Screen) {
        keyDone = false
        keyError = null
        keyPin = ""
        madeKey = null
        nav.push(screen)
    }

    /** A key screen is gone: forget anything typed there. */
    fun leftKeyScreen() {
        if (!onKeyScreen) keyPin = ""
    }

    /** What to say instead of trying the key, if the PIN typed so far can't be right. Null when it may be. */
    fun pinProblem(): String? = when {
        keyPin.isEmpty() -> "Type the key's PIN first, then hold the key to the phone."
        keyPin.length < Fido.MIN_PIN_LENGTH -> "A key's PIN is at least ${Fido.MIN_PIN_LENGTH} characters."
        else -> null
    }

    /** The key was held to the phone on the set-key screen before a PIN could be sent with it. Main thread. */
    fun onKeyWithoutPin() {
        keyError = pinProblem()
    }

    /**
     * A tag was read, either in the foreground or because it launched the app. While a hardware key
     * is set ([keyRequired]) the unlock tag doesn't open the way down. Main thread.
     */
    fun onTagRead(scan: TagScan, blocks: BlockRepository, keyRequired: Boolean) {
        if ((nav.top == Screen.ReleaseKey || nav.top == Screen.OpenWithKey) && !keyDone) {
            keyError = "That is not the hardware key."
            return
        }
        val id = scan.geryonId
        if (id == null) {
            report("That is not a geryon tag.")
            return
        }
        val outcome = blocks.onTagScanned(id)
        if (outcome is ScanOutcome.PickGrant && keyRequired) {
            report("The unlock tag is not enough now. Hold the hardware key to the phone.")
            return
        }
        onOutcome(outcome)
    }

    /**
     * Something that may be a security key was held to the phone while one is set, and answered
     * [proof]. The key opens the way down as the unlock tag would, or, on the release screen, stops
     * being needed. Main thread.
     */
    fun onKeyProof(proof: KeyProof, keys: HardwareKeyStore, blocks: BlockRepository) {
        val top = nav.top
        if (top == Screen.ReleaseKey || top == Screen.OpenWithKey) {
            if (keyDone) return
            // Whatever came of it, the PIN has been used: it is typed again for another try.
            if (proof != KeyProof.PinNeeded) keyPin = ""
            when (proof) {
                KeyProof.Verified -> {
                    keyError = null
                    if (top == Screen.ReleaseKey) {
                        keys.release(proof)
                        keyDone = true
                    } else {
                        onOutcome(blocks.onTagScanned(Defaults.GRANT_TAG_ID))
                    }
                }
                KeyProof.PinNeeded -> keyError = pinProblem()
                else -> keyError = proof.complaint()
            }
            return
        }
        when (proof) {
            // The key alone isn't enough: ask for its PIN, then for it again.
            KeyProof.PinNeeded -> openKeyScreen(Screen.OpenWithKey)
            KeyProof.Verified -> onOutcome(blocks.onTagScanned(Defaults.GRANT_TAG_ID))
            else -> report(proof.complaint())
        }
    }

    /** A hardware key was held to the phone on the set-key screen, and made the one needed (or not). Main thread. */
    fun onKeyMade(result: Result<HardwareKey>) {
        if (nav.top != Screen.SetKey || keyDone || madeKey != null) return
        result.onSuccess {
            // The PIN stays typed for the second tap.
            madeKey = it
            keyError = null
        }.onFailure {
            keyPin = ""
            keyError = when (it) {
                is WrongPinException -> wrongPin(it.retries)
                is NotAKeyException, is KeyException -> it.message
                else -> "Couldn't set the key (${it.message ?: it.javaClass.simpleName}). Hold it still and try again."
            }
        }
    }

    /** The key was held to the phone again on the set-key screen, and answered [proof] for the credential it made. Main thread. */
    fun onMadeKeyProof(proof: KeyProof, keys: HardwareKeyStore) {
        val made = madeKey
        if (nav.top != Screen.SetKey || keyDone || made == null) return
        when (proof) {
            KeyProof.Verified -> {
                keyPin = ""
                runCatching { keys.set(made) }.onSuccess {
                    keyError = null
                    keyDone = true
                }.onFailure {
                    keyError = "Couldn't set the key: ${it.message}"
                }
            }
            KeyProof.WrongKey -> keyError = "That is another key. Hold the one you just set up."
            is KeyProof.WrongPin -> {
                keyPin = ""
                keyError = wrongPin(proof.retries)
            }
            else -> keyError = proof.complaint()
        }
    }

    private fun KeyProof.complaint(): String = when (this) {
        KeyProof.Verified -> ""
        KeyProof.PinNeeded -> "Type the key's PIN first, then hold the key to the phone."
        is KeyProof.WrongPin -> wrongPin(retries)
        KeyProof.WrongKey -> "That is not the hardware key that was set."
        KeyProof.NotAKey -> "That is not the hardware key."
        is KeyProof.Failed -> reason
    }

    /** Past its last try the key blocks its PIN, and with it the credential geryon needs, for good. */
    private fun wrongPin(retries: Int?): String = when {
        retries == null -> "Wrong PIN."
        retries <= 3 -> "Wrong PIN. $retries ${if (retries == 1) "try" else "tries"} left; after that the key blocks its PIN and only resetting it clears that."
        else -> "Wrong PIN. $retries tries left."
    }

    private fun onOutcome(outcome: ScanOutcome) {
        when (outcome) {
            is ScanOutcome.Unbound -> report("That tag does nothing yet. Write it again under Wards & tags.")
            is ScanOutcome.Applied -> {
                // Restoring the block also puts away an unlock tag's offer.
                if (outcome.binding.action is TagAction.Lockdown) {
                    tagGrant = null
                    goHome()
                    restored = true
                } else {
                    report(outcome.message)
                }
            }
            is ScanOutcome.PickGrant -> {
                tagGrant = outcome
                restored = false
                goHome()
                // In at the wood, always from the top.
                descentTurn.floatValue = 0f
                nav.push(Screen.Descent)
            }
        }
    }

    /** A tag was held to the phone while the write screen was up, and written (or not). Main thread. */
    fun onTagWritten(result: Result<TagScan>) {
        if (nav.top !is Screen.WriteTag) return
        result.onSuccess {
            writeError = null
            written = true
        }.onFailure {
            writeError = "Couldn't write the tag: ${it.message ?: it.javaClass.simpleName}. Hold it still and try again."
        }
    }
}
