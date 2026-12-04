import GeryonCore
import SwiftUI

/// Hell seen from over its mouth: every circle a ring, each inside the one above, down to the
/// dark at the bottom. Going down is flying into it: the ring you stand on fills the plate, the
/// ones you have passed slide out past its edge, and the ones below come up out of the middle.
/// The same drawing as Android's ui/DescentArt.kt.
///
/// Each circle is drawn once, in a ring whose outer edge is at radius 1 and whose inner edge is
/// at `Descent.shrink`; after that it is only scaled and turned.
struct CircleArt {
    /// The floor of the circle.
    var ground: Color
    /// Its engraving, stroked.
    var lines: Path
    var line: Color = Engraved.bone
    /// Anything drawn solid in the line colour.
    var solid: Path?
    /// What burns, bleeds or freezes there: filled in `accent`.
    var marked: Path?
    var markedEvenOdd = false
    var accent: Color = ember
}

/// Red that still reads as red against the dark.
let ember = Color(hex: 0xB4281C)
let ice = Color(hex: 0xBCD2DC)

private let inner = Descent.shrink
private let tau = 2 * Double.pi

private func at(_ r: Double, _ a: Double) -> CGPoint { CGPoint(x: r * cos(a), y: r * sin(a)) }

private extension Path {
    mutating func from(_ r: Double, _ a: Double) { move(to: at(r, a)) }
    mutating func to(_ r: Double, _ a: Double) { addLine(to: at(r, a)) }
    mutating func dot(_ r: Double, _ a: Double, _ size: Double) {
        let c = at(r, a)
        addEllipse(in: CGRect(x: c.x - size, y: c.y - size, width: size * 2, height: size * 2))
    }
    mutating func oval(_ c: CGPoint, _ r: Double) {
        addEllipse(in: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2))
    }
    mutating func ring(_ r: Double) { oval(.zero, r) }

    /// A closed curve round the centre whose radius is `radius` of the angle.
    mutating func loop(_ steps: Int = 240, _ radius: (Double) -> Double) {
        for i in 0...steps {
            let a = Double(i) * tau / Double(steps)
            if i == 0 { from(radius(a), a) } else { to(radius(a), a) }
        }
        closeSubpath()
    }
}

extension SeededRandom {
    mutating func unit() -> Double { Double(next() >> 11) / Double(1 << 53) }
    mutating func coin() -> Bool { next() & 1 == 0 }
}

/// The art of every circle, outermost first; under the last of them is the pit.
let circleArts: [CircleArt] = [wood(), limbo(), lust(), gluttony(), greed(), wrath(), heresy(), violence(), fraud(), treachery()]

/// The dark wood: firs standing round the mouth, their tops towards the middle.
private func wood() -> CircleArt {
    var random = SeededRandom(seed: 1300)
    var p = Path()
    let trees = 46
    for i in 0..<trees {
        let a = (Double(i) + random.unit() * 0.5) * tau / Double(trees)
        let foot = 0.985
        let tall = 0.13 + 0.2 * random.unit()
        p.from(foot, a); p.to(foot - tall, a)
        // Boughs, shorter towards the top.
        let boughs = 5
        for b in 1...boughs {
            let r = foot - tall * Double(b) / (Double(boughs) + 0.6)
            let reach = tall * 0.24 * (1 - Double(b) / (Double(boughs) + 1.5))
            let spread = reach / r
            p.from(r + reach * 0.9, a - spread); p.to(r, a); p.to(r + reach * 0.9, a + spread)
        }
    }
    return CircleArt(ground: Color(hex: 0x2A2820), lines: p)
}

/// Limbo: still air and a few lights, far apart.
private func limbo() -> CircleArt {
    var random = SeededRandom(seed: 4)
    var p = Path()
    for (k, r) in [0.70, 0.81, 0.92].enumerated() {
        let dashes = 30 + 8 * k
        for i in 0..<dashes {
            let a = (Double(i) + Double(k) * 0.4) * tau / Double(dashes)
            let sweep = tau / Double(dashes) * 0.55
            for s in 0...6 { if s == 0 { p.from(r, a) } else { p.to(r, a + sweep * Double(s) / 6) } }
        }
    }
    var lights = Path()
    for _ in 0..<34 { lights.dot(inner + 0.04 + 0.3 * random.unit(), random.unit() * tau, 0.006) }
    return CircleArt(ground: Color(hex: 0x38342C), lines: p, solid: lights)
}

/// The lustful: the wind, and nothing in it holding still.
private func lust() -> CircleArt {
    var p = Path()
    let streaks = 54
    for i in 0..<streaks {
        let a = Double(i) * tau / Double(streaks)
        let long = i % 3 != 0
        let start = long ? 0.985 : 0.9
        let end = long ? inner + 0.02 : 0.74
        let sweep = long ? 1.15 : 0.6
        for s in 0...14 {
            let t = Double(s) / 14
            // The wind falls inwards slowly at first and then is pulled round.
            let r = start + (end - start) * t
            let turn = a + sweep * t * t
            if s == 0 { p.from(r, turn) } else { p.to(r, turn) }
        }
    }
    return CircleArt(ground: Color(hex: 0x2B2622), lines: p)
}

/// The gluttons: rain, on mud.
private func gluttony() -> CircleArt {
    var random = SeededRandom(seed: 33)
    var p = Path()
    for _ in 0..<260 {
        let r = inner + 0.03 + 0.33 * random.unit()
        let a = random.unit() * tau
        p.from(r, a); p.to(r - 0.032, a + 0.012)
    }
    p.loop { inner + 0.045 + 0.008 * sin(9 * $0) }
    p.loop { inner + 0.1 + 0.01 * sin(7 * $0 + 1) }
    return CircleArt(ground: Color(hex: 0x24211C), lines: p)
}

/// The hoarders and the wasters: great weights, rolled round and round a worn track.
private func greed() -> CircleArt {
    var p = Path()
    p.ring(0.905); p.ring(0.715)
    let weights = 14
    for i in 0..<weights {
        let a = Double(i) * tau / Double(weights)
        let c = at(0.81, a)
        p.oval(c, 0.062)
        // The cut of the stone.
        for s in 0...5 where s % 2 == 0 {
            let t = -0.5 + Double(s) / 5
            let from = CGPoint(x: c.x + cos(a + 1.2) * 0.045 * t * 2, y: c.y + sin(a + 1.2) * 0.045 * t * 2)
            let to = CGPoint(x: from.x + cos(a - 0.4) * 0.025, y: from.y + sin(a - 0.4) * 0.025)
            p.move(to: from); p.addLine(to: to)
        }
    }
    return CircleArt(ground: Color(hex: 0x201D19), lines: p)
}

/// The wrathful: the black water of Styx.
private func wrath() -> CircleArt {
    var p = Path()
    for k in 0..<7 {
        let r = inner + 0.035 + Double(k) * 0.048
        p.loop(300) { r + 0.011 * sin(13 * $0 + Double(k) * 1.7) + 0.005 * sin(29 * $0 + Double(k)) }
    }
    return CircleArt(ground: Color(hex: 0x1B1917), lines: p)
}

/// The heretics: the wall of Dis, and inside it the open tombs with their fire.
private func heresy() -> CircleArt {
    let tombs = 16
    var p = Path()
    p.ring(0.955)
    // Battlements.
    for i in 0..<72 where i % 2 == 0 {
        let a = Double(i) * tau / 72, b = Double(i + 1) * tau / 72
        p.from(0.955, a); p.to(0.985, a); p.to(0.985, b); p.to(0.955, b)
    }
    for i in 0..<tombs {
        let a = Double(i) * tau / Double(tombs)
        let half = 0.052
        p.from(0.87, a - half / 0.87); p.to(0.87, a + half / 0.87)
        p.to(0.72, a + half / 0.72); p.to(0.72, a - half / 0.72); p.closeSubpath()
    }
    var fire = Path()
    for i in 0..<tombs {
        let a = Double(i) * tau / Double(tombs)
        // A flame: wide at the foot, leaning as it rises towards the middle.
        fire.from(0.845, a - 0.036)
        fire.to(0.78, a - 0.018); fire.to(0.80, a - 0.004); fire.to(0.735, a + 0.012)
        fire.to(0.79, a + 0.02); fire.to(0.775, a + 0.03); fire.to(0.845, a + 0.036)
        fire.closeSubpath()
    }
    return CircleArt(ground: Color(hex: 0x241411), lines: p, marked: fire)
}

/// The violent: the river of blood round the outside, and the wood of thorns within it.
private func violence() -> CircleArt {
    var random = SeededRandom(seed: 7)
    var river = Path()
    river.loop { 0.975 + 0.008 * sin(11 * $0) }
    river.loop { 0.86 + 0.014 * sin(8 * $0 + 2) }
    var p = Path()
    for i in 0..<40 {
        let a = (Double(i) + random.unit() * 0.6) * tau / 40
        let foot = 0.83 - 0.05 * random.unit()
        let tall = 0.06 + 0.07 * random.unit()
        p.from(foot, a); p.to(foot - tall, a + 0.02)
        p.from(foot - tall * 0.45, a + 0.01); p.to(foot - tall * 0.8, a - 0.035)
        p.from(foot - tall * 0.6, a + 0.012); p.to(foot - tall * 0.95, a + 0.05)
    }
    return CircleArt(ground: Color(hex: 0x260F0C), lines: p, marked: river, markedEvenOdd: true, accent: Color(hex: 0x7E160F))
}

/// Malebolge: ditch inside ditch, and the bridges of rock that cross them all.
private func fraud() -> CircleArt {
    var p = Path()
    let ditches = 7
    let span = 0.98 - inner - 0.02
    for k in 0..<ditches {
        let outer = 0.98 - Double(k) * span / Double(ditches)
        let within = 0.98 - Double(k + 1) * span / Double(ditches)
        p.ring(outer)
        // The walls, cut slanting like the ledges of the old pit.
        let strokes = 84 - 6 * k
        if k % 2 == 0 {
            for i in 0..<strokes {
                let a = Double(i) * tau / Double(strokes) + Double(k) * 0.3
                p.from(outer, a); p.to(within, a + 0.05)
            }
        }
    }
    for i in 0..<10 {
        let a = Double(i) * tau / 10
        p.from(0.98, a - 0.012); p.to(inner + 0.02, a - 0.018)
        p.from(0.98, a + 0.012); p.to(inner + 0.02, a + 0.018)
    }
    return CircleArt(ground: Color(hex: 0x14110E), lines: p)
}

/// Cocytus: ice, cracked from edge to edge.
private func treachery() -> CircleArt {
    var random = SeededRandom(seed: 99)
    var p = Path()
    for i in 0..<22 {
        var a = (Double(i) + random.unit() * 0.4) * tau / 22
        var r = 0.985
        p.from(r, a)
        while r > inner + 0.04 {
            r -= 0.03 + 0.04 * random.unit()
            a += (random.unit() - 0.5) * 0.11
            p.to(max(r, inner + 0.01), a)
            // A crack off to one side.
            if random.unit() < 0.35 {
                let side = random.coin() ? 1.0 : -1.0
                p.to(r - 0.02, a + side * 0.07)
                p.from(r, a)
            }
        }
    }
    p.ring(0.82)
    return CircleArt(ground: Color(hex: 0x1A2126), lines: p, line: ice)
}

/// The plate's own strokes, at radius 1: the divided limb the wheel is turned by.
enum WheelPaths {
    private static func ticks(_ to: Double, _ pick: (Int) -> Bool) -> Path {
        var p = Path()
        for i in 0..<180 where pick(i) {
            let a = Double(i) * tau / 180
            p.from(1.02, a); p.to(to, a)
        }
        return p
    }

    static let fine = ticks(1.045) { $0 % 5 != 0 }
    static let mid = ticks(1.06) { $0 % 5 == 0 && $0 % 15 != 0 }
    static let long = ticks(1.085) { $0 % 15 == 0 }
}

private func disc(_ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: -r, y: -r, width: r * 2, height: r * 2)) }

/// The rim of the plate round the way down: two rules, the divided limb turned with the wheel,
/// and the red index it is read against at the top. The plate is `radius`; the rim reaches `outer`.
func drawWheelLimb(_ context: GraphicsContext, centre: CGPoint, outer: CGFloat, radius: CGFloat, turn: Double, ink: Double = 1) {
    var c = context
    c.translateBy(x: centre.x, y: centre.y)
    let tone = Engraved.bone.opacity(0.8 * ink)
    c.stroke(disc(radius), with: .color(tone), lineWidth: 1.5)
    c.stroke(disc(radius * 1.02), with: .color(tone), lineWidth: 0.75)
    c.stroke(disc(outer - 1), with: .color(Engraved.bone.opacity(0.4 * ink)), lineWidth: 1)
    var limb = c
    limb.rotate(by: .degrees(turn))
    limb.scaleBy(x: radius, y: radius)
    limb.stroke(WheelPaths.fine, with: .color(Engraved.bone.opacity(0.36 * ink)), lineWidth: 0.75 / radius)
    limb.stroke(WheelPaths.mid, with: .color(Engraved.bone.opacity(0.56 * ink)), lineWidth: 1 / radius)
    limb.stroke(WheelPaths.long, with: .color(tone), lineWidth: 1.5 / radius)
    drawLozenge(c, at: CGPoint(x: 0, y: -radius * 1.055), half: 5, color: ember.opacity(ink))
}

/// Draws the way down as it looks from `depth`, inside a plate of `radius` centred on `center`.
/// `turn` is how far the wheel has been turned, in degrees: everything turns with it.
func drawDescent(_ context: GraphicsContext, center: CGPoint, radius: CGFloat, depth: Double, turn: Double) {
    var c = context
    c.translateBy(x: center.x, y: center.y)
    c.clip(to: disc(radius))
    c.fill(disc(radius), with: .color(Engraved.pitch))
    let arts = circleArts
    for k in Int(depth)...arts.count {
        let size = Descent.scale(k, depth)
        // Too small to be more than a speck.
        if size < 0.03 { break }
        let r = radius * size
        if k == arts.count {
            // Under the last circle there is only the dark.
            c.fill(disc(r), with: .color(.black))
            c.stroke(disc(r * 0.985), with: .color(ice.opacity(0.35)), lineWidth: 1.2)
            break
        }
        let art = arts[k]
        c.fill(disc(r), with: .color(art.ground))
        // What is far below is only half seen.
        let seen = 0.3 + 0.7 * phase(size, 0.08, 0.62)
        var d = c
        d.rotate(by: .degrees(turn * (1 + 0.04 * Double(k))))
        d.scaleBy(x: r, y: r)
        if let marked = art.marked {
            d.fill(marked, with: .color(art.accent.opacity(seen)), style: FillStyle(eoFill: art.markedEvenOdd))
        }
        d.stroke(art.lines, with: .color(art.line.opacity(0.62 * seen)), lineWidth: (0.55 + 0.6 * min(size, 1)) / r)
        if let solid = art.solid { d.fill(solid, with: .color(art.line.opacity(0.8 * seen))) }
        // The lip of the drop to the next one.
        let lip = r * Descent.shrink
        c.stroke(disc(lip), with: .color(Engraved.bone.opacity(0.5 * seen)), lineWidth: 1.4)
        c.fill(disc(lip), with: .radialGradient(
            Gradient(stops: [.init(color: .black.opacity(0), location: 0.86), .init(color: .black.opacity(0.55), location: 1)]),
            center: .zero, startRadius: 0, endRadius: lip
        ))
    }
    // It is darker the further down you look, and the walls close in at the edge.
    c.fill(disc(radius), with: .radialGradient(
        Gradient(stops: [
            .init(color: .black.opacity(0.8), location: 0),
            .init(color: .black.opacity(0.3), location: 0.42),
            .init(color: .black.opacity(0), location: 0.7),
            .init(color: .black.opacity(0), location: 0.9),
            .init(color: .black.opacity(0.5), location: 1),
        ]),
        center: .zero, startRadius: 0, endRadius: radius
    ))
}

/// What the pit gives off at `depth`: nothing much, then fire, then the cold.
func glowAt(_ depth: Double) -> RGBA {
    let dim = RGBA(0xF5EFE0, 0.07)
    let fire = RGBA(0xB4281C, 0.34)
    let cold = RGBA(0xBCD2DC, 0.22)
    if depth < 4.5 { return dim }
    if depth < 7 { return dim.mix(fire, phase(depth, 4.5, 6.5)) }
    return fire.mix(cold, phase(depth, 8.1, 9))
}
