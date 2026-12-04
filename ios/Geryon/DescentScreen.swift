import GeryonCore
import SwiftUI

/// Where on a circle its apps stand: half way across it, as a share of its outer radius.
private let ledge = (1 + Descent.shrink) / 2
/// The limb takes the outside tenth of the square; the plate is everything inside it.
private let plateShare = 0.9

/// The way down. You come in at the dark wood, standing over the mouth of the pit, and the only
/// way on is to turn the wheel: clockwise, and each circle comes up round you in turn, with what
/// is held there standing on it; the worse a thing is, the further you turn to reach it. Tapping
/// one brings the light down for the prayer; tapping a risen one casts it down. Android's
/// ui/DescentScreen.kt.
///
/// The turn belongs to the model, so that the place is kept while the prayer is said.
struct DescentScreen: View {
    var tiles: [LockTile]
    @Binding var turn: Double
    var minutes: Int
    var now: Millis
    var onMinutes: (Int) -> Void
    var onPray: (Target) -> Void
    var onLockAgain: (Target) -> Void
    var onLeave: () -> Void

    @State private var arrival = 0.0
    /// When the light began to come down, after a held one was tapped.
    @State private var lightStart: Date?

    private var here: HellCircle { Descent.nearest(turn) }
    private var standing: [HellCircle: [LockTile]] { Dictionary(grouping: tiles) { circleOf($0.target) } }

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                VStack(spacing: 0) {
                    header.opacity(lightStart == nil ? 1 : 0)
                    Spacer(minLength: 0)
                    DescentWheel(
                        turn: turn,
                        standing: standing,
                        now: now,
                        onTurn: { turn = $0 },
                        onSettle: { to in withAnimation(.spring(response: 0.7, dampingFraction: 0.8)) { turn = to } },
                        onPray: answer,
                        onLockAgain: onLockAgain
                    )
                    .frame(maxWidth: 440)
                    .padding(.vertical, 10)
                    Spacer(minLength: 0)
                    footer.opacity(lightStart == nil ? 1 : 0)
                }
                .padding(.horizontal, 20)
                .frame(minHeight: geo.size.height)
                .opacity(arrival)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDisabled(true)
        }
        .background {
            ZStack {
                PaperBackground(tone: Engraved.pitch)
                // What comes up out of the pit lights the whole page a little.
                GeometryReader { geo in
                    let glow = glowAt(Descent.depth(turn))
                    RadialGradient(colors: [glow.color, glow.alpha(0)], center: .center, startRadius: 0, endRadius: geo.size.width * 0.95)
                        .opacity(arrival)
                }
                .ignoresSafeArea()
            }
        }
        .overlay {
            if let lightStart { LightComingDown(start: lightStart).ignoresSafeArea() }
        }
        .onAppear { withAnimation(.easeOut(duration: 0.9)) { arrival = 1 } }
        // Each new circle is felt as it comes up.
        .onChange(of: here) { Haptics.confirm() }
        .preferredColorScheme(.dark)
    }

    private func answer(_ target: Target) {
        guard lightStart == nil else { return }
        Haptics.click()
        lightStart = Date()
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(1_050))
            onPray(target)
            try? await Task.sleep(for: .milliseconds(600))
            lightStart = nil
        }
    }

    private var header: some View {
        VStack(spacing: 0) {
            Spacer().frame(height: 14)
            VStack(spacing: 0) {
                Text(here == .wood ? "The way down" : "Circle \(here.numeral)").engraved(.labelMedium, color: ember)
                Text(here.title).engraved(.displaySmall, color: Engraved.bone).multilineTextAlignment(.center)
                OrnamentRule(color: Engraved.bone, mark: ember).frame(maxWidth: 260).padding(.top, 6).padding(.bottom, 10)
                Text(here.line)
                    .engraved(.bodyMedium, italic: true, color: Engraved.bone.opacity(0.72))
                    .multilineTextAlignment(.center)
            }
            .id(here)
            .transition(.opacity)
            .animation(.easeInOut(duration: 0.35), value: here)
        }
        .frame(maxWidth: .infinity)
    }

    private var footer: some View {
        let held = standing[here] ?? []
        let risen = held.filter { $0.decision.layer == .grant }.min { ($0.decision.until ?? 0) < ($1.decision.until ?? 0) }
        let status: String = {
            if here == .wood { return "Turn the wheel to go down." }
            if let risen { return "\(risen.target.name) is risen · \(formatRemaining((risen.decision.until ?? now) - now)). Tap it to cast it down." }
            if !held.isEmpty { return "Tap one, and say the prayer." }
            if here == .treachery { return "Nothing here can be raised." }
            return "None of yours are held here. Go on down."
        }()
        return VStack(spacing: 0) {
            DepthMarks(here: here)
            Spacer().frame(height: 12)
            MinutesChoice(selected: minutes, onSelect: onMinutes, ink: Engraved.bone, faded: Engraved.bone.opacity(0.6), mark: ember)
            Spacer().frame(height: 12)
            Text(status)
                .engraved(.titleSmall, italic: true, color: risen != nil ? ember : Engraved.bone)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 52)
            QuietButton(text: "Return to the light", color: Engraved.bone.opacity(0.7), action: onLeave)
            Spacer().frame(height: 4)
        }
    }
}

/// How far down you are: a mark for the wood and one for each circle, the one you stand on in red.
private struct DepthMarks: View, Animatable {
    var here: HellCircle
    var body: some View {
        Marks(at: Double(here.rawValue), here: here.rawValue)
            .animation(.spring(response: 0.5, dampingFraction: 0.75), value: here)
            .frame(width: 200, height: 12)
            .accessibilityLabel(here == .wood ? "At the top" : "Circle \(here.rawValue) of \(Descent.bottom)")
    }

    private struct Marks: View, Animatable {
        var at: Double
        var here: Int
        var animatableData: Double {
            get { at }
            set { at = newValue }
        }
        var body: some View {
            Canvas { c, size in
                // Room at both ends for the red mark.
                let pad: CGFloat = 5
                let step = (size.width - 2 * pad) / CGFloat(Descent.bottom)
                for i in 0...Descent.bottom {
                    drawLozenge(c, at: CGPoint(x: pad + CGFloat(i) * step, y: size.height / 2), half: 2.5, color: Engraved.bone.opacity(i <= here ? 0.85 : 0.28))
                }
                drawLozenge(c, at: CGPoint(x: pad + at * step, y: size.height / 2), half: 4.5, color: ember)
            }
        }
    }
}

/// The plate and its divided limb, with what is held standing on its circles. Dragging round it
/// turns it; letting go, it comes to rest on a circle. Animatable, so that everything on it is
/// carried round while it settles.
private struct DescentWheel: View, Animatable {
    var turn: Double
    var standing: [HellCircle: [LockTile]]
    var now: Millis
    var onTurn: (Double) -> Void
    var onSettle: (Double) -> Void
    var onPray: (Target) -> Void
    var onLockAgain: (Target) -> Void

    var animatableData: Double {
        get { turn }
        set { turn = newValue }
    }

    @State private var start = Date()
    @State private var last: CGPoint?

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let centre = CGPoint(x: side / 2, y: side / 2)
            let depth = Descent.depth(turn)
            let icon = min(58, side * 0.155)

            ZStack {
                TimelineView(.animation) { timeline in
                    let elapsed = elapsedMs(since: start, at: timeline.date)
                    Canvas { context, size in
                        let outer = side / 2
                        let radius = outer * plateShare
                        // Never quite still: the pit breathes round a little even when the wheel is let go.
                        drawDescent(context, center: centre, radius: radius, depth: depth, turn: turn + elapsed * 0.0012)
                        drawLimb(context, centre: centre, outer: outer, radius: radius, depth: depth, elapsed: elapsed)
                    }
                }

                ForEach(HellCircle.allCases, id: \.self) { circle in
                    let held = standing[circle] ?? []
                    ForEach(Array(held.enumerated()), id: \.element.id) { i, tile in
                        let size = Descent.scale(circle.rawValue, depth)
                        // They stand evenly round their circle, the first at the top when you
                        // arrive, and are carried round with the wheel as it turns.
                        let angle = (-90 + Double(i) * 360 / Double(held.count) + (turn - Double(circle.rawValue) * Descent.turnPerCircle)) * .pi / 180
                        let r = side / 2 * plateShare * ledge * size
                        // Gone as their circle slides out past the edge; dim while still far below.
                        let seen = size > 1 ? 1 - phase(size, 1.12, 1.3) : size < 0.12 ? 0 : 0.25 + 0.75 * phase(size, 0.3, 0.95)
                        HeldMedallion(
                            tile: tile,
                            circle: circle,
                            now: now,
                            reachable: Descent.withinReach(circle.rawValue, depth),
                            onPray: onPray,
                            onLockAgain: onLockAgain
                        )
                        .frame(width: icon, height: icon)
                        .scaleEffect(min(size, 1.35))
                        .opacity(seen)
                        .offset(x: r * cos(angle), y: r * sin(angle))
                        .allowsHitTesting(seen > 0.5)
                    }
                }
            }
            .frame(width: side, height: side)
            .contentShape(Circle())
            .simultaneousGesture(
                DragGesture(minimumDistance: 4)
                    .onChanged { value in
                        let now = value.location
                        defer { last = now }
                        guard let before = last else { return }
                        let b = CGPoint(x: before.x - centre.x, y: before.y - centre.y)
                        let a = CGPoint(x: now.x - centre.x, y: now.y - centre.y)
                        let dead = side * 0.07
                        // Too near the middle, a hair's movement is half a turn.
                        guard hypot(b.x, b.y) > dead, hypot(a.x, a.y) > dead else { return }
                        let swept = atan2(b.x * a.y - b.y * a.x, b.x * a.x + b.y * a.y)
                        let next = Descent.clamp(turn + swept * 180 / .pi)
                        // A tick under the thumb for every division of the limb that goes by.
                        if floor(turn / 15) != floor(next / 15) { Haptics.tick() }
                        onTurn(next)
                    }
                    .onEnded { _ in
                        last = nil
                        onSettle(Descent.restingTurn(turn))
                    }
            )
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("The wheel")
        .accessibilityAction(named: "Go down a circle") { onSettle(Descent.clamp(Descent.restingTurn(turn) + Descent.turnPerCircle)) }
        .accessibilityAction(named: "Go up a circle") { onSettle(Descent.clamp(Descent.restingTurn(turn) - Descent.turnPerCircle)) }
    }

    private func drawLimb(_ context: GraphicsContext, centre: CGPoint, outer: CGFloat, radius: CGFloat, depth: Double, elapsed: Double) {
        var c = context
        c.translateBy(x: centre.x, y: centre.y)
        func disc(_ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: -r, y: -r, width: r * 2, height: r * 2)) }
        let tone = Engraved.bone.opacity(0.8)
        c.stroke(disc(radius), with: .color(tone), lineWidth: 1.5)
        c.stroke(disc(radius * 1.02), with: .color(tone), lineWidth: 0.75)
        c.stroke(disc(outer - 1), with: .color(Engraved.bone.opacity(0.4)), lineWidth: 1)
        var limb = c
        limb.rotate(by: .degrees(turn))
        limb.scaleBy(x: radius, y: radius)
        limb.stroke(WheelPaths.fine, with: .color(Engraved.bone.opacity(0.36)), lineWidth: 0.75 / radius)
        limb.stroke(WheelPaths.mid, with: .color(Engraved.bone.opacity(0.56)), lineWidth: 1 / radius)
        limb.stroke(WheelPaths.long, with: .color(tone), lineWidth: 1.5 / radius)
        // The index the limb is read against.
        drawLozenge(c, at: CGPoint(x: 0, y: -radius * 1.055), half: 5, color: ember)

        // In the wood, a hand to show which way the wheel goes.
        let hint = min(max(1 - depth * 2.5, 0), 1)
        guard hint > 0 else { return }
        let sweep = elapsed.truncatingRemainder(dividingBy: 2_400) / 2_400
        let r = radius * 0.5
        let head = -90 + 30 + 80 * easeInOut(sweep)
        let fade = hint * sin(sweep * .pi)
        let ink = Engraved.bone.opacity(0.75 * fade)
        var arc = Path()
        arc.addArc(center: .zero, radius: r, startAngle: .degrees(head - 62), endAngle: .degrees(head), clockwise: false)
        c.stroke(arc, with: .color(ink), lineWidth: 2)
        let a = head * .pi / 180
        let tip = CGPoint(x: r * cos(a), y: r * sin(a))
        let along = CGPoint(x: -sin(a), y: cos(a)), out = CGPoint(x: cos(a), y: sin(a))
        let barb: CGFloat = 9
        var head2 = Path()
        head2.move(to: CGPoint(x: tip.x - along.x * barb + out.x * barb * 0.6, y: tip.y - along.y * barb + out.y * barb * 0.6))
        head2.addLine(to: tip)
        head2.addLine(to: CGPoint(x: tip.x - along.x * barb - out.x * barb * 0.6, y: tip.y - along.y * barb - out.y * barb * 0.6))
        c.stroke(head2, with: .color(ink), lineWidth: 2)
    }
}

/// One held app, standing on its circle. Only those on the circle you have come to can be touched.
private struct HeldMedallion: View {
    var tile: LockTile
    var circle: HellCircle
    var now: Millis
    var reachable: Bool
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

        Button {
            // What is still below you, or already behind, is out of reach.
            guard reachable else { return }
            if locked { onPray(tile.target) } else { onLockAgain(tile.target) }
        } label: {
            // The red comes up through the paper when it rises, and drains out when it is cast down.
            Medallion(blood: risen ? 1 : 0, timeLeft: left) { size in
                TargetIcon(target: tile.target, size: size * 0.68, dimmed: locked)
            }
            .animation(.easeInOut(duration: 0.7), value: risen)
        }
        .buttonStyle(PressStyle())
        // Something no rule covers has nothing to unlock and nothing to lock again.
        .disabled(hard || !(locked || risen))
        .accessibilityLabel("\(tile.target.name), \(state), in \(circle.title)")
        .accessibilityHint(locked ? "Pray to unlock \(tile.target.name)" : "Lock \(tile.target.name) again")
    }
}
