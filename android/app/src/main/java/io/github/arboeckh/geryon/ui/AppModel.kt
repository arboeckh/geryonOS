package io.github.arboeckh.geryon.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.arboeckh.geryon.block.BlockRepository
import io.github.arboeckh.geryon.block.ScanOutcome
import io.github.arboeckh.geryon.block.TagAction
import io.github.arboeckh.geryon.nfc.TagScan

enum class NfcStatus { Unavailable, Off, Ready }

/** Everywhere the app can be. The pit is home; the rest are pushed on top of it. */
sealed interface Screen {
    /** The circle of lockable apps; where the app opens. */
    data object Pit : Screen

    /** Say the prayer to open [targetId] for [minutes]. */
    data class Pray(val targetId: String, val minutes: Int) : Screen

    /** What guards the phone, and the two tags. */
    data object Wards : Screen

    /** Waiting for a tag to be held to the phone, to make it the tag with id [tagId]. */
    data class WriteTag(val tagId: String) : Screen
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Pit)
    val top: Screen get() = stack.last()

    fun push(screen: Screen) {
        stack += screen
    }

    fun replaceTop(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun home() {
        stack.clear()
        stack += Screen.Pit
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

    /** Bumped in onResume so screens re-check things like enforcer status. */
    var resumeCount by mutableIntStateOf(0)
        private set

    /** What the last scanned tag did, shown under the pit for a moment. */
    var lastOutcome by mutableStateOf<OutcomeMessage?>(null)
        private set

    /** The unlock tag that called up the circle: it limits what is offered and for how long. */
    var tagGrant by mutableStateOf<ScanOutcome.PickGrant?>(null)

    /** Goes up each time an unlock tag is tapped; the circle turns in again. */
    var summons by mutableIntStateOf(0)
        private set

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

    fun onResumed() {
        resumeCount++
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

    /** A tag was read, either in the foreground or because it launched the app. Main thread. */
    fun onTagRead(scan: TagScan, blocks: BlockRepository) {
        val id = scan.geryonId
        if (id == null) {
            report("That is not a geryon tag.")
            return
        }
        when (val outcome = blocks.onTagScanned(id)) {
            is ScanOutcome.Unbound -> report("That tag does nothing yet. Write it again under Wards & tags.")
            is ScanOutcome.Applied -> {
                // Restoring the block also puts away an unlock tag's offer.
                if (outcome.binding.action is TagAction.Lockdown) {
                    tagGrant = null
                    nav.home()
                    restored = true
                } else {
                    report(outcome.message)
                }
            }
            is ScanOutcome.PickGrant -> {
                tagGrant = outcome
                restored = false
                nav.home()
                summons++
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
