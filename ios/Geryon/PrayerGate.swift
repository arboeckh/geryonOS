import GeryonCore
import SwiftUI

/// The threshold of the second tier: the Jesus Prayer under the cross. Each word comes into the
/// light as it is said, and when the last has been heard `onPrayed` opens what is below. Words are
/// only shown for what can't be seen otherwise: a microphone that is missing or won't open.
///
/// It listens only while `active`, that is, while this is the page in view. Android's ui/PrayerGate.kt.
struct PrayerGate: View {
    var active: Bool
    var onPrayed: () -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var hearing = PrayerHearing()

    var body: some View {
        VStack(spacing: 0) {
            Spacer().frame(height: HomeMetrics.layerHeader)
            PrayerWords(progress: hearing.progress)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture { hearing.sayNextWord() }
            Group {
                if !hearing.granted && hearing.refused {
                    Mend(words: "Allow the microphone and speech recognition") { PrayerHearing.openSettings() }
                } else if let error = hearing.error {
                    Mend(words: error) { Task { await hearing.begin() } }
                } else {
                    Voice(level: hearing.level, listening: hearing.listening)
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 132)
        }
        .padding(.horizontal, 20)
        .onChange(of: active, initial: true) { _, on in
            if on { Task { await hearing.begin() } } else { hearing.stop() }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active, active { Task { await hearing.begin() } }
            if phase != .active { hearing.stop() }
        }
        .onChange(of: hearing.complete) { _, done in
            guard done, active else { return }
            Haptics.confirm()
            Task { @MainActor in
                // Let the last word come fully into the light.
                try? await Task.sleep(for: .milliseconds(1_100))
                onPrayed()
            }
        }
        .onDisappear { hearing.stop() }
    }
}

/// What stands in the voice's place when there is no listening: a microphone to tap.
private struct Mend: View {
    var words: String
    var action: () -> Void
    var body: some View {
        VStack(spacing: 0) {
            RoundButton(glyph: Glyphs.microphone, label: "Microphone", tint: Daybreak.glow, action: action)
            Text(words).font(DayType.body).foregroundStyle(Daybreak.glow).multilineTextAlignment(.center)
        }
    }
}

private struct PrayerWords: View {
    var progress: Int

    var body: some View {
        VStack(spacing: 6) {
            ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                HStack(spacing: 10) {
                    ForEach(line, id: \.index) { word in
                        let said = word.index < progress
                        Text(word.text)
                            .font(DayType.serif(38))
                            .foregroundStyle(said ? Daybreak.glow : Daybreak.glow.opacity(0.46))
                            .shadow(color: said ? Color(hex: 0xFFE296) : Color(hex: 0x785008, alpha: 0.45), radius: said ? 15 : 4, y: said ? 0 : 2)
                            .animation(.easeInOut(duration: 0.6), value: said)
                    }
                }
            }
        }
        .minimumScaleFactor(0.6)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Lord Jesus Christ, Son of God, have mercy on me, a sinner.")
    }

    private var lines: [[(index: Int, text: String)]] {
        var i = 0
        return JesusPrayer.lines.map { line in line.map { w in defer { i += 1 }; return (i, w) } }
    }
}

/// Seven strokes of light that stir with the voice, so it's clear the phone is listening.
private struct Voice: View {
    var level: Double
    var listening: Bool
    private let heights: [CGFloat] = [10, 18, 28, 36, 26, 16, 9]

    var body: some View {
        TimelineView(.animation) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate * 1000
            Canvas { context, size in
                let wide: CGFloat = 3, gap: CGFloat = 6
                var x = (size.width - CGFloat(heights.count) * wide - CGFloat(heights.count - 1) * gap) / 2
                for (i, full) in heights.enumerated() {
                    // At rest they only stir; the voice draws them out.
                    let stir = abs(sin(t / 420 + Double(i) * 0.9))
                    let tall = full * (listening ? 0.25 + 0.15 * stir + 0.9 * level : 0.2)
                    let rect = CGRect(x: x, y: size.height / 2 - tall / 2, width: wide, height: tall)
                    context.fill(Path(roundedRect: rect, cornerRadius: wide / 2), with: .color(Color(hex: 0xFFF0C8).opacity(listening ? 1 : 0.5)))
                    x += wide + gap
                }
            }
        }
        .frame(width: 80, height: 56)
        .accessibilityLabel(listening ? "Listening" : "Preparing to listen")
    }
}
