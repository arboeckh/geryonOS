import GeryonCore
import SwiftUI
import UIKit

/// The prayer is the light, set against what it holds down: a bright page under the cross, the
/// words written faintly on it. Saying them aloud inks them in, word by word, and the glory of
/// the cross grows with each one. When the last word is heard `onPrayed` lets the target up for
/// a time (returning why not, if it couldn't), and the cross that stood over the prayer stays
/// where it is, over it.
struct PrayerScreen: View {
    var target: Target
    var minutes: Int
    var onPrayed: () -> String?
    var onOpenTarget: () -> Void
    var onClose: () -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var follower = PrayerFollower()
    @State private var listener: PrayerListener?
    @State private var progress = 0
    @State private var level = 0.0
    @State private var listening = false
    @State private var error: String?
    @State private var granted = PrayerListener.permitted
    @State private var refused = false
    @State private var done = false
    @State private var failure: String?
    @State private var started = Date()
    @State private var veil = 1.0
    /// The glory animates between these, from when it last changed.
    @State private var glory = (from: 0.22, to: 0.22, at: Date())

    private var total: Int { JesusPrayer.spoken.count }

    var body: some View {
        GeometryReader { geo in
            // Everything hangs from the cross, so a short screen draws it all in.
            let unit = min(max(geo.size.height / 860, 0.72), 1)
            let crossAt = 150 * unit
            let drop = 162 * unit
            let medal = 150 * unit

            ZStack(alignment: .top) {
                // The cross: over the prayer while it is said, and afterwards over what is let up.
                TimelineView(.animation) { timeline in
                    let t = timeline.date
                    let g = done ? 1 : mix(glory.from, glory.to, easeInOut(phase(t.timeIntervalSince(glory.at) * 1000, 0, 1_100)))
                    Canvas { context, size in
                        drawCross(context, at: CGPoint(x: size.width / 2, y: crossAt), glory: g, turn: t.timeIntervalSince(started) * 0.8)
                    }
                }

                if done {
                    RisenView(target: target, minutes: minutes, error: failure, onOpen: onOpenTarget, onDone: onClose, top: crossAt + drop, medal: medal)
                        .transition(.opacity.animation(.easeInOut(duration: 0.7)))
                } else {
                    prayer(crossAt: crossAt, unit: unit)
                        .transition(.opacity.animation(.easeInOut(duration: 0.5)))
                }
            }
        }
        .paper(Engraved.bone)
        .overlay {
            // Arriving out of the light that came down over the pit. An animation rather than a
            // timeline, so it still clears if starting the microphone holds up the first frames.
            Engraved.bone.opacity(veil).ignoresSafeArea().allowsHitTesting(false)
        }
        .onAppear { withAnimation(.easeInOut(duration: 0.7)) { veil = 0 } }
        .task { await begin() }
        .onChange(of: scenePhase) { _, phase in
            // The permission may have been given in Settings while we were away.
            if phase == .active, !done, listener == nil { Task { await begin() } }
            if phase != .active { stopListening() }
        }
        .onChange(of: progress) { old, new in
            glory = (from: 0.22 + 0.78 * Double(old) / Double(total), to: 0.22 + 0.78 * Double(new) / Double(total), at: Date())
            if new > old { Haptics.tick() }
            if new >= total, !done { finish() }
        }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
            stopListening()
        }
    }

    private func prayer(crossAt: CGFloat, unit: CGFloat) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button(action: onClose) {
                    Image(systemName: "xmark")
                        .font(.system(size: 18))
                        .foregroundStyle(Engraved.faded)
                        .frame(width: 48, height: 48)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Close")
                Spacer()
                Text("\(target.name) · \(formatMinutes(minutes))").engraved(.labelMedium, color: Engraved.faded)
                TargetIcon(target: target, size: 26, dimmed: true)
            }
            .padding(.trailing, 12)
            .frame(height: 48)
            // Room for the cross and its light.
            Spacer().frame(height: max(crossAt + 96 * unit - 56, 0))
            PrayerText(progress: progress)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                #if targetEnvironment(simulator)
                // The simulator can't recognise speech on the device: tapping says the next word.
                .contentShape(Rectangle())
                .onTapGesture { sayNextWord() }
                #endif

            Group {
                if !granted {
                    Caption(text: refused
                        ? "geryon needs the microphone and speech recognition to hear the prayer. They are only used on this screen, and nothing leaves the phone."
                        : "Waiting for the microphone…")
                    if refused {
                        QuietButton(text: "Open settings", color: Engraved.red) {
                            UIApplication.shared.open(URL(string: UIApplication.openSettingsURLString)!)
                        }
                    }
                } else if let error {
                    Caption(text: error)
                    QuietButton(text: "Try again", color: Engraved.red) { Task { await begin() } }
                } else {
                    VoiceLight(level: level, listening: listening)
                    Caption(text: progress >= total ? "Amen" : !listening ? "Preparing…" : progress == 0 ? "Say it aloud" : "Listening")
                }
            }
            Spacer().frame(height: 20)
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 8)
    }

    private func begin() async {
        guard !done, listener == nil else { return }
        if !PrayerListener.permitted {
            if PrayerListener.refused {
                refused = true
                granted = false
                return
            }
            granted = await PrayerListener.askPermission()
            refused = !granted
            guard granted else { return }
        }
        granted = true
        error = nil
        let l = PrayerListener(follower: follower)
        l.onHearing = { p, lvl in
            listening = true
            level = lvl
            if p > progress { progress = p }
        }
        do {
            try l.start()
            listener = l
        } catch {
            #if targetEnvironment(simulator)
            self.error = "The simulator can't hear the prayer. Tap its words to say them."
            #else
            self.error = error.localizedDescription
            #endif
        }
    }

    #if targetEnvironment(simulator)
    private func sayNextWord() {
        guard progress < total else { return }
        follower.onFinal(JesusPrayer.spoken[progress])
        progress = follower.progress
    }
    #endif

    private func stopListening() {
        listener?.stop()
        listener = nil
        listening = false
        level = 0
    }

    private func finish() {
        stopListening()
        Haptics.confirm()
        Task { @MainActor in
            // Let the last word finish being written before the screen changes.
            try? await Task.sleep(for: .milliseconds(1_300))
            failure = onPrayed()
            withAnimation { done = true }
        }
    }
}

private struct Caption: View {
    var text: String
    var body: some View {
        Text(text).engraved(.bodyMedium, italic: true, color: Engraved.faded).multilineTextAlignment(.center)
    }
}

/// The whole prayer, faint; each word is inked over once it has been said.
private struct PrayerText: View {
    var progress: Int
    /// Where the words being written now began: words that arrive together are written one after the other.
    @State private var from = 0

    var body: some View {
        TimelineView(.animation) { timeline in
            let breath = (sin(timeline.date.timeIntervalSinceReferenceDate * .pi / 1.4) + 1) / 2
            VStack(spacing: 10) {
                ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                    HStack(spacing: 10) {
                        ForEach(line, id: \.index) { word in
                            Word(
                                word: word.text,
                                said: word.index < progress,
                                delay: Double(max(word.index - from, 0)) * 0.14,
                                faint: word.index == progress ? 0.34 + 0.2 * breath : 0.2
                            )
                        }
                    }
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Lord Jesus Christ, Son of God, have mercy on me, a sinner.")
        .onChange(of: progress) { old, _ in from = old }
    }

    private var lines: [[(index: Int, text: String)]] {
        var i = 0
        return JesusPrayer.lines.map { line in line.map { w in defer { i += 1 }; return (i, w) } }
    }
}

private struct Word: View {
    var word: String
    var said: Bool
    var delay: Double
    var faint: Double
    @State private var ink = 0.0
    @State private var wet = 1.0

    var body: some View {
        ZStack {
            Text(word).engraved(.prayer, color: Engraved.ink.opacity(faint))
            // Written in red, drying to black, revealed from left to right as if being written.
            ZStack {
                Text(word).engraved(.prayer, color: Engraved.ink)
                Text(word).engraved(.prayer, color: Engraved.red).opacity(wet)
            }
            .mask(alignment: .leading) {
                Rectangle().padding(-40).scaleEffect(x: ink, y: 1, anchor: .leading)
            }
        }
        .onChange(of: said, initial: true) { _, isSaid in
            guard isSaid, ink == 0 else { return }
            withAnimation(.linear(duration: 0.38).delay(delay)) { ink = 1 }
            withAnimation(.easeOut(duration: 1.2).delay(delay + 0.38)) { wet = 0 }
        }
    }
}

/// A drop of red ink that answers the voice, so it's clear the phone is listening.
private struct VoiceLight: View {
    var level: Double
    var listening: Bool

    var body: some View {
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let c = CGPoint(x: size.width / 2, y: size.height / 2)
                let core = 6 + level * 5
                if listening {
                    // Rings going out from it, further the louder the voice.
                    for i in 0..<3 {
                        let p = (timeline.date.timeIntervalSinceReferenceDate / 2.2 + Double(i) / 3).truncatingRemainder(dividingBy: 1)
                        let reach = core + (14 + level * 30) * p
                        context.stroke(Path(ellipseIn: CGRect(x: c.x - reach, y: c.y - reach, width: reach * 2, height: reach * 2)),
                                       with: .color(Engraved.red.opacity((1 - p) * (0.3 + 0.6 * level))), lineWidth: 1)
                    }
                }
                context.fill(Path(ellipseIn: CGRect(x: c.x - core, y: c.y - core, width: core * 2, height: core * 2)),
                             with: .color(listening ? Engraved.red : Engraved.faded.opacity(0.4)))
            }
        }
        .frame(width: 104, height: 104)
    }
}

/// After the prayer: what was asked for is let up out of the pit, but only so far. It stops under
/// the cross, which stays over it for its time. With `error` nothing is let up; the page gives the reason.
struct RisenView: View {
    var target: Target
    var minutes: Int
    var error: String?
    var onOpen: () -> Void
    var onDone: () -> Void
    var top: CGFloat = 312
    var medal: CGFloat = 150

    @State private var start = Date()

    var body: some View {
        TimelineView(.animation) { timeline in
            let t = elapsedMs(since: start, at: timeline.date)
            VStack(spacing: 0) {
                Spacer().frame(height: top)
                Medallion(blood: error == nil ? 1 : 0, timeLeft: error == nil ? 1 : 0) { size in
                    TargetIcon(target: target, size: size * 0.64, dimmed: error != nil)
                }
                .frame(width: medal, height: medal)
                // Up from below, slowing, and no higher than under the cross.
                .offset(y: (1 - easeOut(phase(t, 450, 1_450), 3)) * 260)
                .opacity(phase(t, 450, 800))
                Spacer().frame(height: 24)
                let words = easeOut(phase(t, 1_400, 2_100), 3)
                VStack(spacing: 0) {
                    Text(error ?? "\(target.name) is risen").engraved(.headlineMedium).multilineTextAlignment(.center)
                    if error == nil {
                        OrnamentRule().frame(maxWidth: 200).padding(.vertical, 10)
                        Text("for \(formatMinutes(minutes)), and no longer").engraved(.titleMedium, italic: true, color: Engraved.red)
                    }
                }
                .opacity(words)
                .offset(y: (1 - words) * 14)
                Spacer()
                VStack(spacing: 0) {
                    if error == nil { InkButton(text: "Open \(target.name)", action: onOpen) }
                    QuietButton(text: "Done", action: onDone)
                }
                .opacity(phase(t, 1_900, 2_500))
            }
            .padding(.horizontal, 28)
            .padding(.bottom, 12)
        }
        .task {
            guard error == nil else { return }
            // Felt at the moment it comes to rest under the cross.
            try? await Task.sleep(for: .milliseconds(1_350))
            Haptics.confirm()
        }
    }
}
