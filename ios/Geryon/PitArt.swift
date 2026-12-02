import SwiftUI

/// Malebolge seen from above, as an engraver would cut it: a graduated limb round the outside,
/// a bare rim where the apps stand, and inside it ledge after ledge of slanted strokes that
/// crowd together until the well at the bottom is solid black. Every radius is a share of the
/// pit's half-width. The same drawing as Android's ui/PitArt.kt.
enum PitShape {
    /// Where the apps stand.
    static let rim = 0.775
    /// The lip of the funnel.
    static let mouth = 0.56
    static let ledges = 7
    /// Strokes in each ledge. The pattern repeats every `step` degrees.
    static let strokes = 96
    static let step = 360.0 / Double(strokes)

    /// Each ledge is narrower than the one above it, as a funnel looks from over its mouth.
    static let edges: [Double] = (0..<ledges).reduce(into: [mouth]) { e, _ in e.append(e.last! * 0.84) }
    static let well = edges[ledges]

    /// How many strokes each ledge moves on while the outermost moves one: deeper turns faster.
    static let drift = [1, 2, 2, 3, 3, 4, 5]
}

/// The pit's strokes for one size, built once and then only turned. All centred on (0, 0).
final class PitPaths {
    let radius: CGFloat
    let ledges: [Path]
    let ledgeWidths: [CGFloat]
    let fineTicks: Path
    let midTicks: Path
    let longTicks: Path

    init(radius: CGFloat) {
        self.radius = radius
        ledges = (0..<PitShape.ledges).map { k in
            let outer = PitShape.edges[k] * radius
            let inner = PitShape.edges[k + 1] * radius
            // Slanted about 40° off the radius, so the ledges read as one spiral going down.
            let lean = tan(40 * .pi / 180) * (outer - inner) / ((outer + inner) / 2)
            var p = Path()
            for i in 0..<PitShape.strokes {
                let a = Double(i) * 2 * .pi / Double(PitShape.strokes) + Double(k) * 0.37
                p.move(to: CGPoint(x: outer * cos(a), y: outer * sin(a)))
                p.addLine(to: CGPoint(x: inner * cos(a + lean), y: inner * sin(a + lean)))
            }
            return p
        }
        ledgeWidths = (0..<PitShape.ledges).map { radius * (0.0045 + 0.0009 * CGFloat($0)) }

        func ticks(_ pick: (Int) -> Bool, to: CGFloat) -> Path {
            var p = Path()
            for i in 0..<180 where pick(i) {
                let a = Double(i) * 2 * .pi / 180
                p.move(to: CGPoint(x: radius * 0.952 * cos(a), y: radius * 0.952 * sin(a)))
                p.addLine(to: CGPoint(x: radius * to * cos(a), y: radius * to * sin(a)))
            }
            return p
        }
        fineTicks = ticks({ $0 % 5 != 0 }, to: 0.972)
        midTicks = ticks({ $0 % 5 == 0 && $0 % 15 != 0 }, to: 0.982)
        longTicks = ticks({ $0 % 15 == 0 }, to: 0.994)
    }

    /// One set per size, reused across frames.
    private static var cache: [CGFloat: PitPaths] = [:]
    static func of(radius: CGFloat) -> PitPaths {
        if let p = cache[radius] { return p }
        if cache.count > 8 { cache.removeAll() }
        let p = PitPaths(radius: radius)
        cache[radius] = p
        return p
    }
}

private func circle(_ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: -r, y: -r, width: r * 2, height: r * 2)) }

/// Draws the pit at `at`. `limbTurn` and `ledgeTurn` are in degrees; `ink` scales how strongly
/// it is printed, so it can fade without a layer.
func drawPit(
    _ context: GraphicsContext,
    paths: PitPaths,
    at: CGPoint,
    limbTurn: Double = 0,
    ink: Double = 1,
    ledgeTurn: (Int) -> Double = { _ in 0 }
) {
    guard ink > 0 else { return }
    let r = paths.radius
    let tone = Engraved.ink.opacity(ink)
    var c = context
    c.translateBy(x: at.x, y: at.y)

    // The limb: two circles and the divisions between them.
    c.stroke(circle(r - r * 0.006), with: .color(tone), lineWidth: r * 0.012)
    c.stroke(circle(r * 0.952), with: .color(tone), lineWidth: r * 0.004)
    var limb = c
    limb.rotate(by: .degrees(limbTurn))
    limb.stroke(paths.fineTicks, with: .color(tone), lineWidth: r * 0.003)
    limb.stroke(paths.midTicks, with: .color(tone), lineWidth: r * 0.004)
    limb.stroke(paths.longTicks, with: .color(tone), lineWidth: r * 0.007)

    // The lip.
    c.stroke(circle(r * 0.60), with: .color(tone), lineWidth: r * 0.004)
    c.stroke(circle(r * 0.585), with: .color(Engraved.ink.opacity(ink * 0.6)), lineWidth: r * 0.002)

    // The ledges, each turned on its own.
    for k in 0..<PitShape.ledges {
        var ledge = c
        ledge.rotate(by: .degrees(ledgeTurn(k)))
        ledge.stroke(paths.ledges[k], with: .color(tone), lineWidth: paths.ledgeWidths[k])
        c.stroke(circle(PitShape.edges[k] * r), with: .color(tone), lineWidth: r * (k == 0 ? 0.008 : 0.005))
    }

    // Light falls from the upper left: that wall is in shadow, the far one catches it.
    let mouth = PitShape.mouth * r
    let d = mouth * 0.7071
    c.fill(circle(mouth), with: .linearGradient(
        Gradient(stops: [
            .init(color: Engraved.ink.opacity(0.35 * ink), location: 0.2),
            .init(color: Engraved.ink.opacity(0), location: 0.5),
            .init(color: Engraved.paper.opacity(0), location: 0.5),
            .init(color: Engraved.paper.opacity(0.45 * ink), location: 0.85),
        ]),
        startPoint: CGPoint(x: -d, y: -d), endPoint: CGPoint(x: d, y: d)
    ))
    // And it gets darker all the way down.
    c.fill(circle(mouth), with: .radialGradient(
        Gradient(stops: [
            .init(color: Engraved.ink.opacity(0.85 * ink), location: 0.28),
            .init(color: Engraved.ink.opacity(0.25 * ink), location: 0.6),
            .init(color: Engraved.ink.opacity(0), location: 1),
        ]),
        center: .zero, startRadius: 0, endRadius: mouth
    ))

    // The well.
    let well = PitShape.well * r
    c.fill(circle(well), with: .color(Engraved.pitch.opacity(ink)))
    c.stroke(circle(well), with: .color(tone), lineWidth: r * 0.006)
    c.stroke(circle(well * 0.72), with: .color(Engraved.bone.opacity(0.3 * ink)), lineWidth: r * 0.003)
}

/// The slow turning of the pit while nothing else is happening, for a time in seconds. The value
/// runs through one stroke's width and starts again, which cannot be seen: every ledge has moved
/// on by a whole number of strokes.
func pitDrift(_ seconds: Double) -> Double {
    (seconds / 5).truncatingRemainder(dividingBy: 1) * PitShape.step
}

/// The turn of ledge `k` for a `drift` from `pitDrift`.
func driftTurn(_ k: Int, _ drift: Double) -> Double { drift * Double(PitShape.drift[k]) }
