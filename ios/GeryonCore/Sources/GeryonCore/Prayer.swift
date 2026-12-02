import Foundation

/// The Jesus Prayer, laid out the way the screen shows it.
public enum JesusPrayer {
    public static let lines: [[String]] = [
        ["Lord", "Jesus", "Christ,"],
        ["Son", "of", "God,"],
        ["have", "mercy", "on", "me,"],
        ["a", "sinner."],
    ]

    /// The same words as the recogniser reports them.
    public static let spoken: [String] = lines.flatMap { $0 }.map(normalize)

    /// Words the recogniser should expect.
    public static let hints: [String] = ["Lord Jesus Christ", "Son of God", "have mercy on me", "a sinner"]

    /// Lower case, letters only.
    public static func normalize(_ word: String) -> String {
        String(word.lowercased().unicodeScalars.filter(CharacterSet.letters.contains).map(Character.init))
    }
}

/// Follows someone through the prayer. The recogniser reports each utterance as a growing
/// (and sometimes revised) partial text, then once more as a final text. Words count only in
/// order; small words the recogniser often swallows ("of", "on", "me", "a") may be skipped,
/// every other word has to be heard.
public final class PrayerFollower {
    private let words: [String]
    private static let skippable: Set<String> = ["of", "on", "me", "a"]

    /// Words settled by finished utterances.
    private var settled = 0

    /// How many words have been said so far, counting the utterance in progress.
    public private(set) var progress = 0

    public var complete: Bool { progress >= words.count }

    public init(words: [String] = JesusPrayer.spoken) { self.words = words }

    /// A partial result for the utterance in progress. Progress never moves backwards.
    @discardableResult
    public func onPartial(_ text: String) -> Int {
        progress = max(progress, advance(from: settled, text))
        return progress
    }

    /// The utterance ended.
    @discardableResult
    public func onFinal(_ text: String) -> Int {
        progress = max(progress, advance(from: settled, text))
        settled = progress
        return progress
    }

    private func advance(from: Int, _ text: String) -> Int {
        var at = from
        for raw in text.split(separator: " ") {
            if at >= words.count { break }
            let heard = JesusPrayer.normalize(String(raw))
            if heard.isEmpty { continue }
            // Look past any skippable words for the one that was heard.
            var next = at
            while next < words.count - 1, words[next] != heard, Self.skippable.contains(words[next]) { next += 1 }
            if words[next] == heard { at = next + 1 }
        }
        return at
    }
}
