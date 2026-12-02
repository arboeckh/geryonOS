import GeryonCore
import SwiftUI

/// One app or site in the pit, with what the policy says about it now.
struct LockTile: Identifiable {
    var target: Target
    var decision: Decision
    var grantStarted: Millis?
    var id: String { target.id }
}

/// The whole app, nearly: everything that can be locked, standing round the pit. Tapping a held
/// one brings the light down for the prayer; tapping a risen (unlocked) one casts it down again.
/// Nothing is opened here. `summons` goes up each time a tag calls the circle: it then turns in
/// from far off.
struct UnlockScreen: View {
    var tiles: [LockTile]
    var minutes: Int
    var now: Millis
    var onMinutes: (Int) -> Void
    var onPray: (Target) -> Void
    var onLockAgain: (Target) -> Void
    var onWards: () -> Void
    var onReadTag: (() -> Void)?
    var summons = 0
    /// Something that should be guarding the phone isn't.
    var wardsDown = false
    /// What the last tag did, shown for a moment.
    var notice: String?
    /// Set when a tag that offers only some of the apps opened this screen.
    var tagName: String?
    var onShowAll: () -> Void = {}

    /// When the light began to come down, after a held one was tapped.
    @State private var lightStart: Date?

    private var risen: [LockTile] {
        tiles.filter { $0.decision.layer == .grant }.sorted { ($0.decision.until ?? 0) < ($1.decision.until ?? 0) }
    }

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                VStack(spacing: 0) {
                    header.opacity(lightStart == nil ? 1 : 0)
                    Spacer(minLength: 0)
                    PitView(tiles: tiles, now: now, summons: summons, onPray: answer, onLockAgain: onLockAgain)
                        .frame(maxWidth: 440)
                        .padding(.vertical, 12)
                    Spacer(minLength: 0)
                    footer.opacity(lightStart == nil ? 1 : 0)
                }
                .padding(.horizontal, 20)
                .frame(minHeight: geo.size.height)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .paper()
        .overlay {
            // The prayer is light: it comes down over the pit and covers it, and is said in that light.
            if let lightStart { LightComingDown(start: lightStart).ignoresSafeArea() }
        }
    }

    private func answer(_ target: Target) {
        guard lightStart == nil else { return }
        Haptics.click()
        withAnimation(.easeIn(duration: 0.5)) { lightStart = Date() }
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(1_050))
            onPray(target)
            try? await Task.sleep(for: .milliseconds(600))
            lightStart = nil
        }
    }

    private var header: some View {
        VStack(spacing: 0) {
            Spacer().frame(height: 18)
            Text("Malebolge").engraved(.displaySmall)
            OrnamentRule().frame(maxWidth: 260).padding(.top, 6).padding(.bottom, 10)
            Text("Choose what you would raise from the pit.")
                .engraved(.bodyMedium, italic: true, color: Engraved.faded)
                .multilineTextAlignment(.center)
            if let tagName {
                Button(action: onShowAll) {
                    Text("By the tag “\(tagName)”. Show all").engraved(.bodySmall, color: Engraved.red).padding(8)
                }
                .buttonStyle(.plain)
                .accessibilityHint("Shows all apps")
            }
        }
    }

    private var footer: some View {
        VStack(spacing: 0) {
            MinutesChoice(selected: minutes, onSelect: onMinutes)
            Spacer().frame(height: 14)
            let status = statusLine
            ZStack {
                Text(status.text ?? "All are held below.")
                    .engraved(.titleMedium, italic: true, color: status.text == nil ? Engraved.ink : Engraved.red)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                    .id(status.subject ?? "-")
                    .transition(.opacity)
            }
            // The countdown changes every second; only a change of subject is animated.
            .animation(.easeInOut(duration: 0.4), value: status.subject)
            Text(risen.count > 1 ? "and \(risen.count - 1) more. Tap a red one to cast it down."
                 : risen.isEmpty ? "Tap one, and say the prayer." : "Tap it to cast it down.")
                .engraved(.bodySmall, color: Engraved.faded)
                .multilineTextAlignment(.center)
            Spacer().frame(height: 10)
            WardsLink(down: wardsDown, onWards: onWards, onReadTag: onReadTag)
            Spacer().frame(height: 4)
        }
    }

    private var statusLine: (subject: String?, text: String?) {
        if let notice { return (notice, notice) }
        if let first = risen.first {
            return (first.target.id, "\(first.target.name) is risen · \(formatRemaining((first.decision.until ?? now) - now))")
        }
        return (nil, nil)
    }
}

/// The way out of the circle: to the wards and the tags, red when something is down. iOS only
/// reads tags while asked to, so reading one starts here too.
private struct WardsLink: View {
    var down: Bool
    var onWards: () -> Void
    var onReadTag: (() -> Void)?

    var body: some View {
        VStack(spacing: 0) {
            if down {
                Text("The wards are down: apps aren't being locked.")
                    .engraved(.bodySmall, italic: true, color: Engraved.red)
                    .multilineTextAlignment(.center)
            }
            HStack(spacing: 4) {
                if let onReadTag {
                    QuietButton(text: "Read a tag", action: onReadTag)
                    Canvas { c, s in drawLozenge(c, at: CGPoint(x: s.width / 2, y: s.height / 2), half: 2, color: Engraved.faded) }
                        .frame(width: 6, height: 6)
                }
                QuietButton(text: down ? "Raise them" : "Wards & tags", color: down ? Engraved.red : Engraved.faded, action: onWards)
            }
        }
    }
}

/// 5 · 10 · 20 · 30: the chosen length is inked, with a red mark that slides under it.
private struct MinutesChoice: View {
    var selected: Int
    var onSelect: (Int) -> Void
    private let cell: CGFloat = 52

    var body: some View {
        // A tag may ask for a length that is not one of the usual ones.
        let choices = Array(Set(unlockChoices + [selected])).sorted()
        let at = CGFloat(choices.firstIndex(of: selected) ?? 0)
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(choices, id: \.self) { choice in
                    let on = choice == selected
                    Button { onSelect(choice) } label: {
                        Text("\(choice)")
                            .engraved(.headlineSmall, color: Engraved.ink.opacity(on ? 1 : 0.42))
                            .frame(width: cell, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(choice) minutes")
                    .accessibilityAddTraits(on ? .isSelected : [])
                    .animation(.easeInOut(duration: 0.25), value: on)
                }
            }
            Canvas { c, s in drawLozenge(c, at: CGPoint(x: s.width / 2, y: s.height / 2), half: 3.5, color: Engraved.red) }
                .frame(width: cell, height: 8)
                .offset(x: cell * at)
                .frame(width: cell * CGFloat(choices.count), alignment: .leading)
                .animation(.spring(response: 0.4, dampingFraction: 0.7), value: selected)
            Text("minutes").engraved(.labelSmall, color: Engraved.faded)
        }
    }
}

/// The engraved funnel, slowly turning, with the icons standing round its rim.
private struct PitView: View {
    var tiles: [LockTile]
    var now: Millis
    var summons: Int
    var onPray: (Target) -> Void
    var onLockAgain: (Target) -> Void

    @State private var arrivalStart = Date()

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let slots = pitSlots(tiles.count, rim: PitShape.rim / 2)
            let rimCount = max(min(tiles.count, pitRim), 1)
            let icon = min(60, side * (2 * .pi * PitShape.rim / 2 / Double(rimCount) * 0.8))
            let called = summons > 0

            TimelineView(.animation) { timeline in
                // 0 → 1 as the circle arrives. A tag turns it in from far off; opening the app just settles it.
                let arrival = phase(elapsedMs(since: arrivalStart, at: timeline.date), 0, called ? 2_600 : 1_500)
                // The body of the circle is in place by two thirds of the way; the rest is the icons.
                let body = easeOut(phase(arrival, 0, 0.68), 4)
                let drift = pitDrift(timeline.date.timeIntervalSinceReferenceDate)

                ZStack {
                    Canvas { context, size in
                        let paths = PitPaths.of(radius: min(size.width, size.height) / 2)
                        // Each ledge winds in from further round than the one above it, and they
                        // come to rest one after another, outermost first.
                        let wind = called ? 1.0 : 0.3
                        drawPit(
                            context, paths: paths, at: CGPoint(x: size.width / 2, y: size.height / 2),
                            limbTurn: 120 * wind * (1 - easeOut(phase(arrival, 0, 0.6), 3)),
                            ledgeTurn: { k in
                                let settle = easeOut(phase(arrival, 0, 0.62 + 0.05 * Double(k)), 3)
                                return driftTurn(k, drift) - (140 + 70 * Double(k)) * wind * (1 - settle)
                            }
                        )
                    }

                    ForEach(Array(tiles.enumerated()), id: \.element.id) { i, tile in
                        // They climb out of the well and round onto the rim, one after another.
                        let from = called ? 0.46 : 0.3
                        let p = phase(arrival, from + Double(i) * 0.022, from + 0.26 + Double(i) * 0.022)
                        let climb = easeOut(p, 3)
                        let slot = slots[i]
                        let r = side * mix(PitShape.well / 2, slot.radius, climb)
                        let angle = slot.angle - 1.1 * (1 - climb)
                        Soul(tile: tile, now: now, onPray: onPray, onLockAgain: onLockAgain)
                            .frame(width: icon, height: icon)
                            .scaleEffect(p <= 0 ? 0.001 : mix(0.3, 1, overshoot(p)))
                            .opacity(phase(p, 0, 0.4))
                            .offset(x: r * cos(angle), y: r * sin(angle))
                    }
                }
                .frame(width: side, height: side)
                // Lying flat and far away, a summoned circle spins up to face you and slows to a stop.
                .rotation3DEffect(.degrees(called ? 64 * (1 - body) : 0), axis: (x: 1, y: 0, z: 0), perspective: 0.5)
                .rotationEffect(.degrees(called ? -250 * (1 - body) : -30 * (1 - body)))
                .offset(y: called ? side * 0.22 * (1 - body) : 0)
                .scaleEffect(mix(called ? 0.42 : 0.9, 1, body))
                .opacity(phase(arrival, 0, called ? 0.14 : 0.25))
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .aspectRatio(1, contentMode: .fit)
        .onChange(of: summons) {
            arrivalStart = Date()
            Task {
                try? await Task.sleep(for: .milliseconds(2_600))
                Haptics.confirm()
            }
        }
    }
}

/// One app's medallion on the rim.
private struct Soul: View {
    var tile: LockTile
    var now: Millis
    var onPray: (Target) -> Void
    var onLockAgain: (Target) -> Void

    var body: some View {
        let risen = tile.decision.layer == .grant
        let locked = tile.decision.blocked
        let hard = tile.decision.layer == .hard
        let until = tile.decision.until ?? now
        let total = max(until - (tile.grantStarted ?? now), 1)
        let left = risen ? min(max(Double(until - now) / Double(total), 0), 1) : 0
        let state = risen ? "unlocked, \(formatRemaining(until - now)) left" : hard ? "always locked" : locked ? "locked" : "not blocked"

        Button { locked ? onPray(tile.target) : onLockAgain(tile.target) } label: {
            // The red comes up through the paper when it rises, and drains out when it is cast down.
            Medallion(blood: risen ? 1 : 0, timeLeft: left) { size in
                TargetIcon(target: tile.target, size: size * 0.68, dimmed: locked)
            }
            .animation(.easeInOut(duration: 0.7), value: risen)
        }
        .buttonStyle(PressStyle())
        // Something no rule covers has nothing to unlock and nothing to lock again.
        .disabled(hard || !(locked || risen))
        .accessibilityLabel("\(tile.target.name), \(state)")
        .accessibilityHint(locked ? "Pray to unlock \(tile.target.name)" : "Lock \(tile.target.name) again")
    }
}

/// The light coming down over everything, over a little more than a second.
private struct LightComingDown: View {
    var start: Date

    var body: some View {
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let d = cubicBezier(0.5, 0, 0.7, 1, phase(elapsedMs(since: start, at: timeline.date), 0, 1_050))
                guard d > 0 else { return }
                let from = CGPoint(x: size.width / 2, y: -size.height * 0.12)
                let reach = hypot(size.width / 2, size.height * 1.12) * 1.3 * d
                drawRays(context, origin: from, inner: reach * 0.5, outer: reach * 1.6, color: Engraved.bone, count: 96, turn: 3 * d, stroke: 2)
                context.fill(
                    Path(ellipseIn: CGRect(x: from.x - reach, y: from.y - reach, width: reach * 2, height: reach * 2)),
                    with: .radialGradient(
                        Gradient(stops: [.init(color: Engraved.bone, location: 0), .init(color: Engraved.bone, location: 0.66), .init(color: Engraved.bone.opacity(0), location: 1)]),
                        center: from, startRadius: 0, endRadius: max(reach, 1)
                    )
                )
                // By the end there is nothing else.
                context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Engraved.bone.opacity(easeIn(phase(d, 0.7, 1), 2))))
            }
        }
        .contentShape(Rectangle())
    }
}

/// CSS-style cubic Bézier easing through (x1, y1) and (x2, y2), at `t` in 0...1.
func cubicBezier(_ x1: Double, _ y1: Double, _ x2: Double, _ y2: Double, _ t: Double) -> Double {
    func curve(_ a: Double, _ b: Double, _ s: Double) -> Double { 3 * a * s * (1 - s) * (1 - s) + 3 * b * s * s * (1 - s) + s * s * s }
    // Find s with x(s) = t by bisection; it is monotonic for these curves.
    var lo = 0.0, hi = 1.0, s = t
    for _ in 0..<24 {
        s = (lo + hi) / 2
        if curve(x1, x2, s) < t { lo = s } else { hi = s }
    }
    return curve(y1, y2, s)
}
