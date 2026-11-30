package io.github.arboeckh.geryon.prayer

/** The Jesus Prayer, laid out the way the screen shows it. */
object JesusPrayer {
    val lines: List<List<String>> = listOf(
        listOf("Lord", "Jesus", "Christ,"),
        listOf("Son", "of", "God,"),
        listOf("have", "mercy", "on", "me,"),
        listOf("a", "sinner."),
    )

    /** The same words as the recogniser reports them. */
    val spoken: List<String> = lines.flatten().map { word -> word.lowercase().filter { it.isLetter() } }

    /**
     * What the recogniser is allowed to hear: the phrases someone might pause between, and
     * "[unk]" for everything else, so other talk isn't forced into prayer words.
     *
     * The whole sentence is deliberately not listed. With it, the recogniser predicted words
     * nobody had said: leaving off "sinner" still came out as the complete prayer.
     */
    val grammar: List<String> = listOf(
        "lord jesus christ",
        "son of god",
        "the son of god",
        "have mercy on me",
        "a sinner",
        "[unk]",
    )
}

/**
 * Follows someone through the prayer. The recogniser reports each utterance as a growing
 * (and sometimes revised) partial text, then once more as a final text. Words count only in
 * order; small words the recogniser often swallows ("of", "on", "me", "a") may be skipped,
 * every other word has to be heard.
 */
class PrayerFollower(private val words: List<String> = JesusPrayer.spoken) {

    /** Words settled by finished utterances. */
    private var settled = 0

    /** How many words have been said so far, counting the utterance in progress. */
    var progress: Int = 0
        private set

    val complete: Boolean get() = progress >= words.size

    /** A partial result for the utterance in progress. Progress never moves backwards. */
    fun onPartial(text: String): Int {
        progress = maxOf(progress, advance(settled, text))
        return progress
    }

    /** The utterance ended. */
    fun onFinal(text: String): Int {
        progress = maxOf(progress, advance(settled, text))
        settled = progress
        return progress
    }

    private fun advance(from: Int, text: String): Int {
        var at = from
        for (heard in text.lowercase().split(' ')) {
            if (at >= words.size) break
            if (heard.isEmpty()) continue
            // Look past any skippable words for the one that was heard.
            var next = at
            while (next < words.size - 1 && words[next] != heard && words[next] in Skippable) next++
            if (words[next] == heard) at = next + 1
        }
        return at
    }

    private companion object {
        val Skippable = setOf("of", "on", "me", "a")
    }
}
