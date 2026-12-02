import GeryonCore
import SwiftUI

// When things happen, in milliseconds from the tag being tapped.
private let firstFall = 350.0
private let fallGap = 90.0
private let fall = 850.0
private let light = 1_750.0
private let white = 2_750.0
private let clear = 4_000.0

/// Where Christ stands in Doré's plate, as a share of its width and height.
private let figure = CGPoint(x: 0.515, y: 0.16)

/// How much taller than wide the arch the plate is shown in is.
private let archAspect = 0.64

/// After a restore tag. The circle spins up and the apps are cast down into it, one after
/// another; then light breaks out of the well and takes the whole page. As the eye recovers,
/// Christ transfigured (Doré) stands in an arch, the light still coming off him. Tap to leave.
struct RestoredScreen: View {
    var targets: [Target]
    var onDone: () -> Void

    @State private var start = Date()
    private var shown: [Target] { Array(targets.prefix(pitRim)) }

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            let archHeight = min(h * 0.56, w * 0.82 / archAspect)
            // The arch and the words under it sit in the middle of the page.
            let archTop = max((h - archHeight - 150) / 2, 56)
            let side = min(w, h) * 0.9
            let icon = min(56, side * (2 * .pi * PitShape.rim / 2 / Double(max(shown.count, 1)) * 0.8))

            TimelineView(.animation) { timeline in
                let t = elapsedMs(since: start, at: timeline.date)
                ZStack(alignment: .top) {
                    // The plate, under everything until the light has passed.
                    if t >= white {
                        Canvas { context, size in
                            let ah = archHeight, aw = ah * archAspect
                            drawPlate(context, arch: CGRect(x: (size.width - aw) / 2, y: archTop, width: aw, height: ah), since: t - white)
                        }
                        .accessibilityLabel("Christ transfigured in light, engraved by Gustave Doré")
                    }

                    // The circle, turning faster and faster.
                    if t < white {
                        let angle = spin(t)
                        ZStack {
                            Canvas { context, size in
                                let paths = PitPaths.of(radius: min(size.width, size.height) / 2)
                                var c = context
                                c.translateBy(x: size.width / 2, y: size.height / 2)
                                c.rotate(by: .degrees(angle))
                                drawPit(c, paths: paths, at: .zero, limbTurn: -1.5 * angle, ink: 1 - phase(t, 2_150, 2_650),
                                        ledgeTurn: { k in 0.15 * Double(k) * angle })
                            }
                            ForEach(Array(shown.enumerated()), id: \.element.id) { i, target in
                                // Round with the circle, then in and down the well.
                                let f = easeIn(phase(t, firstFall + Double(i) * fallGap, firstFall + Double(i) * fallGap + fall), 2.2)
                                let a = Double(i) * 2 * .pi / Double(shown.count) - .pi / 2 + (angle + 110 * f) * .pi / 180
                                let r = side * PitShape.rim / 2 * (1 - f)
                                Medallion(blood: 0) { s in TargetIcon(target: target, size: s * 0.68, dimmed: true) }
                                    .frame(width: icon, height: icon)
                                    .scaleEffect(1 - 0.85 * f)
                                    .opacity(1 - phase(f, 0.72, 1))
                                    .offset(x: r * cos(a), y: r * sin(a))
                            }
                        }
                        .frame(width: side, height: side)
                        .scaleEffect(1 + 0.55 * easeIn(phase(t, 1_400, white), 2))
                        .frame(width: w, height: h)
                    }

                    // The light: out of the well until it is everything, then slowly bearable.
                    if t >= light && t <= clear {
                        Canvas { context, size in
                            let full = Path(CGRect(origin: .zero, size: size))
                            if t < white {
                                let c = CGPoint(x: size.width / 2, y: size.height / 2)
                                let p = phase(t, light, white)
                                let r = hypot(size.width, size.height) * 0.75 * easeIn(p, 2.2)
                                drawRays(context, origin: c, inner: r * 0.5, outer: r * 1.9, color: Engraved.bone.opacity(0.9), count: 72, turn: t * 0.02, stroke: 2)
                                context.fill(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)), with: .radialGradient(
                                    Gradient(stops: [.init(color: Engraved.bone, location: 0), .init(color: Engraved.bone, location: 0.62), .init(color: Engraved.bone.opacity(0), location: 1)]),
                                    center: c, startRadius: 0, endRadius: max(r, 1)
                                ))
                                // By the end there is nothing else.
                                context.fill(full, with: .color(Engraved.bone.opacity(easeIn(phase(p, 0.6, 1), 2))))
                            } else {
                                context.fill(full, with: .color(Engraved.bone.opacity(1 - easeInOut(phase(t, white, clear)))))
                            }
                        }
                    }

                    let words = easeOut(phase(t, 4_700, 5_600), 3)
                    VStack(spacing: 0) {
                        Text("The circle is broken").engraved(.titleLarge).multilineTextAlignment(.center)
                        OrnamentRule().frame(maxWidth: 220).padding(.vertical, 10)
                        Text("All is cast down, and locked again.")
                            .engraved(.titleMedium, italic: true, color: Engraved.red)
                            .multilineTextAlignment(.center)
                        Spacer().frame(height: 14)
                        Text("Tap to go on").engraved(.labelSmall, color: Engraved.faded).opacity(phase(t, 6_400, 7_200))
                    }
                    .padding(.horizontal, 24)
                    .opacity(words)
                    .offset(y: archTop + archHeight + 26 + (1 - words) * 16)
                }
                .frame(width: w, height: h)
                .opacity(phase(t, 0, 220))
            }
        }
        .paper()
        .contentShape(Rectangle())
        // Swallows touches meant for the screen underneath.
        .onTapGesture(perform: onDone)
        .accessibilityAddTraits(.isButton)
        .accessibilityHint("Closes")
        .task {
            // Each fall is felt, and so is the light.
            try? await Task.sleep(for: .milliseconds(Int(firstFall)))
            for _ in shown {
                Haptics.tick()
                try? await Task.sleep(for: .milliseconds(Int(fallGap)))
            }
            try? await Task.sleep(for: .milliseconds(Int(light - firstFall - fallGap * Double(shown.count))))
            Haptics.confirm()
        }
    }
}

/// How far round the circle has turned, in degrees: slowly at first, then it keeps its speed.
private func spin(_ t: Double) -> Double { 200 * easeIn(phase(t, 0, 2_200), 2) + 0.18 * max(t - 2_200, 0) }

/// Doré's plate, printed onto the page inside `arch`. It starts close on the figure and blown out
/// by the light (only the darkest masses show), then the tones come back as it draws away.
private func drawPlate(_ context: GraphicsContext, arch: CGRect, since: Double) {
    let window = archPath(arch)
    let frame = phase(since, 500, 1_500)
    let plate = context.resolve(Image("dore_transfiguration"))
    let plateSize = plate.size
    guard plateSize.width > 0 else { return }

    // Drawing back from the figure, and after that only breathing.
    let zoom = mix(1.75, 1, easeOut(phase(since, 0, 5_600), 3)) + 0.012 * sin(since / 4_200)
    let height = arch.height * zoom
    let width = height * plateSize.width / plateSize.height
    // The figure stays where it is in the arch; the plate's top never comes below the arch's.
    let at = CGPoint(x: arch.midX, y: arch.minY + min(figure.y * height, arch.height * 0.3))
    let rect = CGRect(x: at.x - figure.x * width, y: at.y - figure.y * height, width: width, height: height)

    // Light coming off him across the whole page, behind the arch: a glory round the head of the
    // arch, gone before it reaches the words under it.
    drawRays(context, origin: at, inner: arch.width * 0.3, outer: arch.width * 1.3, color: Engraved.ink.opacity(0.55),
             count: 144, turn: since / 1_000 * 0.9, reach: easeOut(phase(since, 300, 2_600), 3))

    context.fill(window, with: .color(Engraved.paper))
    var inside = context
    inside.clip(to: window)
    // Exposure: at first everything but the deepest black is burnt out to white. The filter goes
    // on a layer of its own, which is then multiplied into the page through the arch.
    let gain = 1 / mix(0.1, 1, easeOut(phase(since, 0, 2_400), 2))
    var m = ColorMatrix()
    m.r1 = Float(gain); m.g2 = Float(gain); m.b3 = Float(gain)
    var print = inside
    print.blendMode = .multiply
    print.drawLayer { layer in
        layer.addFilter(.colorMatrix(m))
        layer.draw(plate, in: rect)
    }

    // He is still the brightest thing in it: a glow that breathes, and rays that turn.
    let breath = 0.5 + 0.5 * sin(since / 1_500)
    let glow = arch.width * 0.42
    var shine = inside
    shine.blendMode = .screen
    shine.fill(Path(ellipseIn: CGRect(x: at.x - glow, y: at.y - glow, width: glow * 2, height: glow * 2)), with: .radialGradient(
        Gradient(colors: [Engraved.bone.opacity(0.2 + 0.12 * breath), Engraved.bone.opacity(0)]), center: at, startRadius: 0, endRadius: glow
    ))
    drawRays(inside, origin: at, inner: arch.width * 0.07, outer: arch.width * 0.62, color: Engraved.bone.opacity(0.16 + 0.08 * breath),
             count: 60, turn: -since / 1_000 * 1.6, stroke: 0.75)

    // The frame: a heavy line, a fine one outside it, and a lozenge at the crown.
    if frame > 0 {
        let line = Engraved.ink.opacity(frame)
        context.stroke(window, with: .color(line), lineWidth: 2.5)
        let out: CGFloat = 6
        context.stroke(archPath(arch.insetBy(dx: -out, dy: -out)), with: .color(line), lineWidth: 1)
        drawLozenge(context, at: CGPoint(x: arch.midX, y: arch.minY - out - 9), half: 4, color: Engraved.red.opacity(frame))
    }
}
