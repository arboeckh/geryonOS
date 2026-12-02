import SwiftUI

// MARK: - The page itself: rag paper with grain, darkening towards its edges.

/// Specks of ink and bone scattered over a transparent tile. Seeded, so it never shimmers.
private let paperGrain: Image = {
    let side = 192
    var random = SeededRandom(seed: 1320)
    var pixels = [UInt8](repeating: 0, count: side * side * 4)
    let dark: (UInt8, UInt8, UInt8) = (0x17, 0x13, 0x0F)
    let light: (UInt8, UInt8, UInt8) = (0xF5, 0xEF, 0xE0)
    for i in 0..<(side * side) {
        let alpha = UInt8(random.next() % 34)
        let tone = random.next() % 2 == 0 ? dark : light
        // Premultiplied RGBA.
        let a = Double(alpha) / 255
        pixels[i * 4] = UInt8(Double(tone.0) * a)
        pixels[i * 4 + 1] = UInt8(Double(tone.1) * a)
        pixels[i * 4 + 2] = UInt8(Double(tone.2) * a)
        pixels[i * 4 + 3] = alpha
    }
    let provider = CGDataProvider(data: Data(pixels) as CFData)!
    let image = CGImage(
        width: side, height: side, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: side * 4,
        space: CGColorSpaceCreateDeviceRGB(),
        bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
        provider: provider, decode: nil, shouldInterpolate: false, intent: .defaultIntent
    )!
    return Image(decorative: image, scale: 2)
}()

/// A small, fast generator, so the grain comes out the same every time.
struct SeededRandom {
    private var state: UInt64
    init(seed: UInt64) { state = seed &* 0x9E3779B97F4A7C15 | 1 }
    mutating func next() -> UInt64 {
        state ^= state << 13
        state ^= state >> 7
        state ^= state << 17
        return state
    }
}

/// Draws the page: `tone`, its grain, and the shadow old paper gathers at the edges.
func drawPaper(_ context: GraphicsContext, _ size: CGSize, tone: Color = Engraved.paper) {
    let rect = Path(CGRect(origin: .zero, size: size))
    context.fill(rect, with: .color(tone))
    context.fill(rect, with: .tiledImage(paperGrain, scale: 1))
    let center = CGPoint(x: size.width / 2, y: size.height / 2)
    context.fill(rect, with: .radialGradient(
        Gradient(stops: [.init(color: .clear, location: 0.55), .init(color: Engraved.ink.opacity(0.17), location: 1)]),
        center: center, startRadius: 0, endRadius: hypot(size.width, size.height) / 2
    ))
}

struct PaperBackground: View {
    var tone: Color = Engraved.paper
    var body: some View {
        Canvas { context, size in drawPaper(context, size, tone: tone) }
            .ignoresSafeArea()
    }
}

extension View {
    func paper(_ tone: Color = Engraved.paper) -> some View { background(PaperBackground(tone: tone)) }
}

// MARK: - Ornaments

/// A rule that thins out to nothing at both ends, with a red lozenge at its middle.
struct OrnamentRule: View {
    var color: Color = Engraved.ink
    var mark: Color = Engraved.red
    var body: some View {
        Canvas { context, size in
            let y = size.height / 2, mid = size.width / 2, gap: CGFloat = 9
            let line = GraphicsContext.Shading.linearGradient(
                Gradient(stops: [.init(color: .clear, location: 0), .init(color: color, location: 0.3), .init(color: color, location: 0.7), .init(color: .clear, location: 1)]),
                startPoint: .zero, endPoint: CGPoint(x: size.width, y: 0)
            )
            var left = Path(); left.move(to: CGPoint(x: 0, y: y)); left.addLine(to: CGPoint(x: mid - gap, y: y))
            var right = Path(); right.move(to: CGPoint(x: mid + gap, y: y)); right.addLine(to: CGPoint(x: size.width, y: y))
            context.stroke(left, with: line, lineWidth: 1)
            context.stroke(right, with: line, lineWidth: 1)
            drawLozenge(context, at: CGPoint(x: mid, y: y), half: 3.5, color: mark)
            drawLozenge(context, at: CGPoint(x: mid - gap - 5, y: y), half: 1.5, color: color)
            drawLozenge(context, at: CGPoint(x: mid + gap + 5, y: y), half: 1.5, color: color)
        }
        .frame(height: 9)
    }
}

/// A hairline that fades at both ends, between rows.
struct FadingRule: View {
    var color: Color = Engraved.ink.opacity(0.45)
    var body: some View {
        LinearGradient(stops: [.init(color: .clear, location: 0), .init(color: color, location: 0.15), .init(color: color, location: 0.85), .init(color: .clear, location: 1)],
                       startPoint: .leading, endPoint: .trailing)
            .frame(height: 1)
    }
}

func drawLozenge(_ context: GraphicsContext, at p: CGPoint, half: CGFloat, color: Color) {
    var path = Path()
    path.move(to: CGPoint(x: p.x, y: p.y - half))
    path.addLine(to: CGPoint(x: p.x + half, y: p.y))
    path.addLine(to: CGPoint(x: p.x, y: p.y + half))
    path.addLine(to: CGPoint(x: p.x - half, y: p.y))
    path.closeSubpath()
    context.fill(path, with: .color(color))
}

/// Engraved light: fine rays from `origin`, every other one shorter, fading as they go.
/// `reach` (0...1) is how far they have grown; `turn` is in degrees.
func drawRays(
    _ context: GraphicsContext,
    origin: CGPoint,
    inner: CGFloat,
    outer: CGFloat,
    color: Color,
    count: Int = 96,
    turn: Double = 0,
    reach: Double = 1,
    stroke: CGFloat = 1
) {
    guard reach > 0, outer > inner else { return }
    let fade = GraphicsContext.Shading.radialGradient(
        Gradient(stops: [
            .init(color: color, location: 0),
            .init(color: color, location: min(max(inner / outer, 0), 0.98)),
            .init(color: color.opacity(0), location: 1),
        ]),
        center: origin, startRadius: 0, endRadius: outer
    )
    let start = turn * .pi / 180
    var long = Path(), short = Path()
    for i in 0..<count {
        let a = start + Double(i) * 2 * .pi / Double(count)
        let dir = CGPoint(x: cos(a), y: sin(a))
        let share: Double = switch i % 4 { case 0: 1; case 2: 0.72; default: 0.46 }
        let length = (outer - inner) * reach * share
        let from = CGPoint(x: origin.x + dir.x * inner, y: origin.y + dir.y * inner)
        let to = CGPoint(x: origin.x + dir.x * (inner + length), y: origin.y + dir.y * (inner + length))
        if i % 4 == 0 { long.move(to: from); long.addLine(to: to) } else { short.move(to: from); short.addLine(to: to) }
    }
    context.stroke(long, with: fade, lineWidth: stroke * 1.4)
    context.stroke(short, with: fade, lineWidth: stroke)
}

/// The cross, in the light that comes off it. `glory` (0...1) is how far its rays have spread and
/// `turn` their slow turning, in degrees.
func drawCross(_ context: GraphicsContext, at p: CGPoint, glory: Double, turn: Double = 0) {
    let glow: CGFloat = 170
    context.fill(Path(ellipseIn: CGRect(x: p.x - glow, y: p.y - glow, width: glow * 2, height: glow * 2)), with: .radialGradient(
        Gradient(colors: [.white.opacity(0.85), .white.opacity(0)]), center: p, startRadius: 0, endRadius: glow
    ))
    drawRays(context, origin: p, inner: 31, outer: 128, color: Engraved.ink.opacity(0.5), count: 96, turn: turn, reach: glory)
    var cross = Path()
    cross.move(to: CGPoint(x: p.x, y: p.y - 15)); cross.addLine(to: CGPoint(x: p.x, y: p.y + 19))
    cross.move(to: CGPoint(x: p.x - 10, y: p.y - 5)); cross.addLine(to: CGPoint(x: p.x + 10, y: p.y - 5))
    context.stroke(cross, with: .color(Engraved.ink), lineWidth: 2)
}

/// An arch-topped window: straight sides, a half-circle above.
func archPath(_ r: CGRect) -> Path {
    var path = Path()
    let radius = r.width / 2
    path.move(to: CGPoint(x: r.minX, y: r.maxY))
    path.addLine(to: CGPoint(x: r.minX, y: r.minY + radius))
    path.addArc(center: CGPoint(x: r.midX, y: r.minY + radius), radius: radius, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false)
    path.addLine(to: CGPoint(x: r.maxX, y: r.maxY))
    path.closeSubpath()
    return path
}

// MARK: - Time

/// How far `t` is through `start...end`, held at 0 before and 1 after.
func phase(_ t: Double, _ start: Double, _ end: Double) -> Double { min(max((t - start) / (end - start), 0), 1) }

func easeInOut(_ x: Double) -> Double { x * x * (3 - 2 * x) }

/// Arrives fast and settles slowly, like something heavy coming to rest.
func easeOut(_ x: Double, _ power: Double = 4) -> Double { 1 - pow(1 - x, power) }

func easeIn(_ x: Double, _ power: Double = 3) -> Double { pow(x, power) }

/// Runs a little past the end and comes back.
func overshoot(_ x: Double, tension: Double = 1.6) -> Double {
    let t = x - 1
    return t * t * ((tension + 1) * t + tension) + 1
}

func mix(_ from: Double, _ to: Double, _ amount: Double) -> Double { from + (to - from) * amount }

/// Milliseconds since `start`, for scenes driven by a TimelineView.
func elapsedMs(since start: Date, at date: Date) -> Double { max(date.timeIntervalSince(start) * 1000, 0) }
