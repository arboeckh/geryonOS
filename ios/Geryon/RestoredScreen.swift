import GeryonCore
import SwiftUI

// When things happen, in milliseconds from the tag being tapped.
private let firstFall = 450.0
private let fall = 950.0
private let light = 2_700.0
private let white = 3_700.0
private let clear = 4_950.0

/// Where Christ stands in Doré's plate, as a share of its width and height.
private let figure = CGPoint(x: 0.515, y: 0.16)

/// How much taller than wide the arch the plate is shown in is.
private let archAspect = 0.64

/// The limb takes the outside tenth of the plate, as in the way down.
private let plateShare = 0.9
/// Where on a circle what is held stands, as in the way down.
private let ledge = (1 + Descent.shrink) / 2

/// After a restore tag, or at the end of setup: the way down itself, the same plate and wheel the
/// unlock tag opens. Everything held stands round the wood; the wheel turns by itself, the way it
/// is turned to go down, faster and faster, and each one is carried down to its own circle, the
/// red draining out of whatever was up. Then the eye follows them down, light breaks out of the
/// bottom and takes the whole page, and as it clears Christ transfigured (Doré) stands in an
/// arch, the light still coming off him. Tap to leave.
struct RestoredScreen: View {
    var tiles: [HeldTile]
    /// Those that were up when the tag was tapped: they go down red.
    var wereUp: Set<String> = []
    var onDone: () -> Void

    @State private var start = Date()

    /// How long after the first one each one after it falls: all are down before the light.
    private var gap: Double { min(150, (light - firstFall - fall - 150) / Double(max(tiles.count - 1, 1))) }

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            let archHeight = min(h * 0.56, w * 0.82 / archAspect)
            // The arch and the words under it sit in the middle of the page.
            let archTop = max((h - archHeight - 150) / 2, 56)
            let side = min(w - 40, 440)
            let icon = min(58, side * 0.155)
            let centre = CGPoint(x: w / 2, y: h / 2)

            TimelineView(.animation) { timeline in
                let t = elapsedMs(since: start, at: timeline.date)
                let turn = spin(t)
                // At the end the eye goes down after them.
                let depth = 2.4 * easeIn(phase(t, 2_200, white), 2.2)
                ZStack(alignment: .top) {
                    // The plate, under everything until the light has passed.
                    if t >= white {
                        Canvas { context, size in
                            let ah = archHeight, aw = ah * archAspect
                            drawPlate(context, arch: CGRect(x: (size.width - aw) / 2, y: archTop, width: aw, height: ah), since: t - white)
                        }
                        .accessibilityLabel("Christ transfigured in light, engraved by Gustave Doré")
                    }

                    if t < white {
                        // The way down, as the unlock tag opens it, turning by itself.
                        PaperBackground(tone: Engraved.pitch)
                        let glow = glowAt(depth)
                        RadialGradient(colors: [glow.color, glow.alpha(0)], center: .center, startRadius: 0, endRadius: w * 0.95)
                        Canvas { context, size in
                            let outer = side / 2
                            drawDescent(context, center: centre, radius: outer * plateShare, depth: depth, turn: turn)
                            drawWheelLimb(context, centre: centre, outer: outer, radius: outer * plateShare, turn: turn, ink: 1 - phase(t, 2_300, 2_900))
                        }

                        ForEach(Array(tiles.enumerated()), id: \.element.id) { i, tile in
                            let f = easeInOut(phase(t, firstFall + Double(i) * gap, firstFall + Double(i) * gap + fall))
                            // From the wood to its own circle, at an even pace down.
                            let size = pow(Descent.shrink, Double(tile.circle.rawValue) * f - depth)
                            let angle = (mix(startAngle(i), endAngle(tile), f) + 140 * f + turn) * .pi / 180
                            let r = side / 2 * plateShare * ledge * size
                            let seen = phase(size, 0.03, 0.12) * (size > 1 ? 1 - phase(size, 1.12, 1.3) : 0.25 + 0.75 * phase(size, 0.3, 0.95))
                            Medallion(blood: wereUp.contains(tile.id) ? 1 - phase(f, 0.1, 0.7) : 0) { s in
                                HeldIcon(thing: tile.thing, size: s * 0.6, dimmed: true)
                            }
                            .frame(width: icon, height: icon)
                            .scaleEffect(min(size, 1.35))
                            .opacity(seen)
                            .position(x: centre.x + r * cos(angle), y: centre.y + r * sin(angle))
                        }

                        VStack(spacing: 0) {
                            Spacer().frame(height: geo.safeAreaInsets.top + 18)
                            Text("The restore").engraved(.labelMedium, color: ember)
                            Text("All is cast down").engraved(.displaySmall, color: Engraved.bone).multilineTextAlignment(.center)
                            OrnamentRule(color: Engraved.bone, mark: ember).frame(maxWidth: 260).padding(.top, 6).padding(.bottom, 10)
                            Text("Each to its own circle.").engraved(.bodyMedium, italic: true, color: Engraved.bone.opacity(0.72))
                        }
                        .padding(.horizontal, 24)
                        .opacity(phase(t, 150, 600) * (1 - phase(t, 2_100, 2_600)))
                    }

                    // The light: out of the bottom until it is everything, then slowly bearable.
                    if t >= light && t <= clear {
                        Canvas { context, size in
                            let full = Path(CGRect(origin: .zero, size: size))
                            if t < white {
                                let p = phase(t, light, white)
                                let r = hypot(size.width, size.height) * 0.75 * easeIn(p, 2.2)
                                drawRays(context, origin: centre, inner: r * 0.5, outer: r * 1.9, color: Engraved.bone.opacity(0.9), count: 72, turn: t * 0.02, stroke: 2)
                                context.fill(Path(ellipseIn: CGRect(x: centre.x - r, y: centre.y - r, width: r * 2, height: r * 2)), with: .radialGradient(
                                    Gradient(stops: [.init(color: Engraved.bone, location: 0), .init(color: Engraved.bone, location: 0.62), .init(color: Engraved.bone.opacity(0), location: 1)]),
                                    center: centre, startRadius: 0, endRadius: max(r, 1)
                                ))
                                // By the end there is nothing else.
                                context.fill(full, with: .color(Engraved.bone.opacity(easeIn(phase(p, 0.6, 1), 2))))
                            } else {
                                context.fill(full, with: .color(Engraved.bone.opacity(1 - easeInOut(phase(t, white, clear)))))
                            }
                        }
                    }

                    let words = easeOut(phase(t, 5_600, 6_500), 3)
                    VStack(spacing: 0) {
                        Text("The circle is broken").engraved(.titleLarge).multilineTextAlignment(.center)
                        OrnamentRule().frame(maxWidth: 220).padding(.vertical, 10)
                        Text("All is cast down, and locked again.")
                            .engraved(.titleMedium, italic: true, color: Engraved.red)
                            .multilineTextAlignment(.center)
                        Spacer().frame(height: 14)
                        Text("Tap to go on").engraved(.labelSmall, color: Engraved.faded).opacity(phase(t, 7_300, 8_100))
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
        .task { await feel() }
    }

    /// Where each one stands round the wood before it falls, as a turn of the wheel in degrees.
    private func startAngle(_ i: Int) -> Double { -90 + Double(i) * 360 / Double(max(tiles.count, 1)) }

    /// Where it ends up on its own circle, as the way down stands them there.
    private func endAngle(_ tile: HeldTile) -> Double {
        let mates = tiles.filter { $0.circle == tile.circle }
        let j = mates.firstIndex { $0.id == tile.id } ?? 0
        return -90 + Double(j) * 360 / Double(max(mates.count, 1)) - Double(tile.circle.rawValue) * Descent.turnPerCircle
    }

    /// As in the way down: a tick for every division of the limb that goes by (felt more sparsely
    /// once it is spinning), each one landing on its circle, and then the light.
    private func feel() async {
        let landings = tiles.indices.map { firstFall + Double($0) * gap + fall }
        var landed = 0
        var last = 0.0
        let begun = Date()
        while true {
            let t = Date().timeIntervalSince(begun) * 1000
            if t > light { break }
            let step = spin(t) < 180 ? 15.0 : 45.0
            if floor(spin(t) / step) != floor(last / step) { Haptics.tick() }
            last = spin(t)
            while landed < landings.count, landings[landed] <= t {
                Haptics.click()
                landed += 1
            }
            try? await Task.sleep(for: .milliseconds(16))
        }
        Haptics.confirm()
    }
}

/// How far the wheel has turned, in degrees: clockwise, as it is turned to go down, slowly at
/// first and then faster and faster.
private func spin(_ t: Double) -> Double { 900 * easeIn(phase(t, 150, 2_700), 2.2) + 0.78 * max(t - 2_700, 0) }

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
