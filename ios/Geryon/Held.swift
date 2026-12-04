import FamilyControls
import GeryonCore
import SwiftUI

// What the held things are made of, wherever they are shown.

/// One thing held below, with where it is held and whether it is up just now.
struct HeldTile: Identifiable, Hashable {
    var thing: HeldThing
    var circle: HellCircle
    /// While a prayer has it up: when that began and when it ends.
    var started: Millis?
    var until: Millis?
    var id: String { thing.id }
    var risen: Bool { until != nil }

    /// How much of its time is left, 1 → 0.
    func left(_ now: Millis) -> Double {
        guard let until else { return 0 }
        let total = max(until - (started ?? now), 1)
        return min(max(Double(until - now) / Double(total), 0), 1)
    }
}

/// A held thing's name as words, where geryon knows it: only stand-ins have one. iOS keeps an
/// app's name to itself and only draws it (`HeldName`).
func spokenName(_ thing: HeldThing) -> String? {
    thing.standIn.flatMap { id in Catalog.bundled.targets.first { $0.id == id }?.name }
}

/// A held thing's icon, `size` across: the app's own, drawn by Screen Time (which only draws it
/// small, so it is scaled up), or for a stand-in geryon's.
struct HeldIcon: View {
    var thing: HeldThing
    var size: CGFloat
    var dimmed = false

    var body: some View {
        Group {
            switch thing.token {
            case .app(let t): Label(t).labelStyle(.iconOnly).scaleEffect(size / 26)
            case .category(let t): Label(t).labelStyle(.iconOnly).scaleEffect(size / 26)
            case .web(let t): Label(t).labelStyle(.iconOnly).scaleEffect(size / 26)
            case nil:
                if let target = thing.standIn.flatMap({ id in Catalog.bundled.targets.first { $0.id == id } }) {
                    TargetIcon(target: target, size: size, dimmed: dimmed)
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.23, style: .continuous))
        .saturation(dimmed ? 0 : 1)
        .accessibilityHidden(true)
    }
}

/// A held thing's name, as Screen Time draws it (in its own type: it can't be restyled).
struct HeldName: View {
    var thing: HeldThing

    var body: some View {
        switch thing.token {
        case .app(let t): Label(t).labelStyle(.titleOnly)
        case .category(let t): Label(t).labelStyle(.titleOnly)
        case .web(let t): Label(t).labelStyle(.titleOnly)
        case nil: Text(spokenName(thing) ?? "Held")
        }
    }
}

/// 5 · 10 · 20 · 30: the chosen length is inked, with a red mark that slides under it.
struct MinutesChoice: View {
    var selected: Int
    var onSelect: (Int) -> Void
    var ink: Color = Engraved.ink
    var faded: Color = Engraved.faded
    var mark: Color = Engraved.red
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
                            .engraved(.headlineSmall, color: ink.opacity(on ? 1 : 0.42))
                            .frame(width: cell, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(choice) minutes")
                    .accessibilityAddTraits(on ? .isSelected : [])
                    .animation(.easeInOut(duration: 0.25), value: on)
                }
            }
            Canvas { c, s in drawLozenge(c, at: CGPoint(x: s.width / 2, y: s.height / 2), half: 3.5, color: mark) }
                .frame(width: cell, height: 8)
                .offset(x: cell * at)
                .frame(width: cell * CGFloat(choices.count), alignment: .leading)
                .animation(.spring(response: 0.4, dampingFraction: 0.7), value: selected)
            Text("minutes").engraved(.labelSmall, color: faded)
        }
    }
}

/// The light coming down over everything, over a little more than a second.
struct LightComingDown: View {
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
