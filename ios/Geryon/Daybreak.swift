import SwiftUI

/// The look of everything above the pit: daylight round a cross. The further down, the dimmer
/// the page; the way down itself keeps the engraved look of `Engraved`. The same colours as
/// Android's ui/Daybreak.kt.
enum Daybreak {
    static let ink = Color(hex: 0x2A1F0E)
    static let muted = Color(hex: 0x6E5F42)
    /// The gold-brown the symbols are cut in.
    static let bronze = Color(hex: 0x664A14)
    static let gold = Color(hex: 0xB0842A)
    static let page = Color(hex: 0xFBF6EA)
    static let alarm = Color(hex: 0x9A3412)

    /// Ink on the darker pages, and the light on them.
    static let duskInk = Color(hex: 0x241908)
    static let duskBronze = Color(hex: 0x43300C)
    static let glow = Color(hex: 0xFFFDF6)

    /// Home: the brightest page.
    static let morning = LinearGradient(colors: [Color(hex: 0xFDFBF6), Color(hex: 0xF8F0DE)], startPoint: .top, endPoint: .bottom)
}

/// The phone's own faces: the hour and labels in the system sans, headings in its serif.
enum DayType {
    static func sans(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font { .system(size: size, weight: weight) }
    static func serif(_ size: CGFloat) -> Font { .system(size: size, design: .serif) }

    static let hour = sans(64, .light)
    static let headline = serif(26)
    static let title = sans(17, .medium)
    static let body = sans(15)
    static let small = sans(13)
    static let label = sans(15, .medium)
}

// MARK: - The cross in its circle of light

/// The colours of the light: full on the bright pages, spent a little on the darker ones.
struct Light {
    var aura: RGBA
    var auraAlpha: Double
    var ray: RGBA
    var rayAlpha: Double
    var ring: RGBA
    /// The circle, from its middle out: how far along, and what colour.
    var disc: [(Double, RGBA)]
    var cross: RGBA
    var edge: RGBA

    static let day = Light(
        aura: RGBA(0xDEAA46), auraAlpha: 0.42,
        ray: RGBA(0xCD962D), rayAlpha: 0.22,
        ring: RGBA(0xB08024),
        disc: [(0, RGBA(0xFFE9AC)), (0.30, RGBA(0xEDBE5A)), (0.56, RGBA(0xDDA640)), (0.78, RGBA(0xEFC769)), (1, RGBA(0xEFC769, 0))],
        cross: RGBA(0xFFFFFF), edge: RGBA(0x784B05, 0.6)
    )
    static let dusk = Light(
        aura: RGBA(0xFFE096), auraAlpha: 0.34,
        ray: RGBA(0xFFE8AF), rayAlpha: 0.19,
        ring: RGBA(0xFFE8B4),
        disc: [(0, RGBA(0xEBCB84)), (0.34, RGBA(0xC99E4E)), (0.58, RGBA(0xAD8238)), (0.78, RGBA(0xC6A15C)), (1, RGBA(0xC6A15C, 0))],
        cross: RGBA(0xFFF8E6), edge: RGBA(0x462A00, 0.8)
    )

    /// Part way from `a` to `b`.
    static func between(_ a: Light, _ b: Light, _ f: Double) -> Light {
        if f <= 0 { return a }
        if f >= 1 { return b }
        return Light(
            aura: a.aura.mix(b.aura, f), auraAlpha: mix(a.auraAlpha, b.auraAlpha, f),
            ray: a.ray.mix(b.ray, f), rayAlpha: mix(a.rayAlpha, b.rayAlpha, f),
            ring: a.ring.mix(b.ring, f),
            disc: zip(a.disc, b.disc).map { (mix($0.0, $1.0, f), $0.1.mix($1.1, f)) },
            cross: a.cross.mix(b.cross, f), edge: a.edge.mix(b.edge, f)
        )
    }
}

/// A colour that can be mixed with another, which SwiftUI's can't on iOS 17.
struct RGBA {
    var r, g, b, a: Double
    init(_ hex: UInt32, _ alpha: Double = 1) {
        r = Double((hex >> 16) & 0xFF) / 255
        g = Double((hex >> 8) & 0xFF) / 255
        b = Double(hex & 0xFF) / 255
        a = alpha
    }
    init(r: Double, g: Double, b: Double, a: Double) { self.r = r; self.g = g; self.b = b; self.a = a }

    func mix(_ o: RGBA, _ f: Double) -> RGBA {
        RGBA(r: lerpValue(r, o.r, f), g: lerpValue(g, o.g, f), b: lerpValue(b, o.b, f), a: lerpValue(a, o.a, f))
    }
    func alpha(_ x: Double) -> Color { Color(.sRGB, red: r, green: g, blue: b, opacity: a * x) }
    var color: Color { alpha(1) }
}

/// A plain `mix`, under a name `RGBA.mix` does not shadow.
@inline(__always) private func lerpValue(_ a: Double, _ b: Double, _ f: Double) -> Double { a + (b - a) * f }

/// The cross, cut in a square 100 on a side, its arms flaring a little at their ends.
let crossPath: Path = {
    var p = Path()
    let pts: [(CGFloat, CGFloat)] = [
        (45.4, 16), (54.6, 16), (53, 34.6), (70, 32.8), (70, 42.2), (53, 40.4), (55, 85), (45, 85),
        (47, 40.4), (30, 42.2), (30, 32.8), (47, 34.6),
    ]
    p.move(to: CGPoint(x: pts[0].0, y: pts[0].1))
    for q in pts.dropFirst() { p.addLine(to: CGPoint(x: q.0, y: q.1)) }
    p.closeSubpath()
    return p
}()

/// 0 → 1 → 0, smoothly, once every `period` milliseconds.
private func breath(_ t: Double, _ period: Double) -> Double { 0.5 - 0.5 * cos(t / period * 2 * .pi) }

private func disc(_ c: CGPoint, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)) }

/// The cross in its circle of light, centred on `at`; the circle is `disc` across. `t` is time in
/// milliseconds: the aura and the circle breathe, rings go out from it and the rays turn, all
/// slowly. It draws well beyond the circle, to about three times its width.
func drawSunCross(_ context: GraphicsContext, at: CGPoint, disc size: CGFloat, light: Light, t: Double) {
    guard size > 0 else { return }
    // The aura.
    let slow = breath(t, 9_000)
    let reach = size * 1.5 * (0.94 + 0.12 * slow)
    let strength = light.auraAlpha * (0.82 + 0.18 * slow)
    context.fill(disc(at, reach), with: .radialGradient(
        Gradient(stops: [
            .init(color: light.aura.alpha(strength), location: 0),
            .init(color: light.aura.alpha(strength * 0.4), location: 0.44),
            .init(color: light.aura.alpha(0.04), location: 0.76),
            .init(color: light.aura.alpha(0), location: 1),
        ]),
        center: at, startRadius: 0, endRadius: reach
    ))

    // The rays: two dozen fine wedges, one turn in four minutes.
    let long = size * 1.2
    let fade = GraphicsContext.Shading.radialGradient(
        Gradient(stops: [
            .init(color: light.ray.alpha(light.rayAlpha), location: 0.3),
            .init(color: light.ray.alpha(light.rayAlpha * 0.5), location: 0.6),
            .init(color: light.ray.alpha(0), location: 1),
        ]),
        center: at, startRadius: 0, endRadius: long
    )
    let half = 1.7 * .pi / 180
    var rays = Path()
    let spin = t * 0.0015 * .pi / 180
    for i in 0..<24 {
        let a = spin + Double(i) * 15 * .pi / 180 - .pi / 2
        let l = CGPoint(x: at.x + long * cos(a - half), y: at.y + long * sin(a - half))
        let r = CGPoint(x: at.x + long * cos(a + half), y: at.y + long * sin(a + half))
        rays.move(to: at); rays.addLine(to: l); rays.addLine(to: r); rays.closeSubpath()
    }
    context.fill(rays, with: fade)

    // Rings going out, one after the other.
    for i in 0..<2 {
        let p = (t / 11_000 + Double(i) * 0.5).truncatingRemainder(dividingBy: 1)
        let seen = p < 0.15 ? p / 0.15 : 1 - (p - 0.15) / 0.85
        context.stroke(disc(at, size * 0.875 * (0.45 + 0.9 * p)), with: .color(light.ring.alpha(0.36 * seen)), lineWidth: 1)
    }
    context.stroke(disc(at, size * 0.6), with: .color(light.ring.alpha(0.38)), lineWidth: 1)

    // The circle itself.
    let pulse = breath(t, 6_000)
    let grow = 0.95 + 0.1 * pulse
    let halo = size * 0.78 * grow
    context.fill(disc(at, halo), with: .radialGradient(
        Gradient(stops: [.init(color: light.aura.alpha(0.4), location: 0.5), .init(color: light.aura.alpha(0), location: 1)]),
        center: at, startRadius: 0, endRadius: halo
    ))
    let centre = CGPoint(x: at.x, y: at.y - size * 0.08 * grow)
    context.fill(disc(at, size / 2 * grow), with: .radialGradient(
        Gradient(stops: light.disc.map { .init(color: $0.1.color, location: $0.0) }),
        center: centre, startRadius: 0, endRadius: size * 0.56 * grow
    ))

    // The cross, which holds still: its glow, a dark edge to cut it out of the gold, and its face.
    var c = context
    let unit = size / 100
    c.translateBy(x: at.x - size / 2, y: at.y - size / 2)
    c.scaleBy(x: unit, y: unit)
    // Many faint strokes, each narrower than the last, so that the glow has no steps in it.
    for w in stride(from: 16, through: 4, by: -2) {
        c.stroke(crossPath, with: .color(.white.opacity(0.045 + 0.015 * pulse)), style: StrokeStyle(lineWidth: CGFloat(w), lineJoin: .round))
    }
    c.stroke(crossPath, with: .color(light.edge.color), style: StrokeStyle(lineWidth: 2.2, lineJoin: .round))
    c.fill(crossPath, with: .color(light.cross.color))
    c.stroke(crossPath, with: .color(light.cross.color), style: StrokeStyle(lineWidth: 1.2, lineJoin: .round))
}

/// The light, in whatever room it is given, centred there. `disc` is the width of the circle;
/// its aura spills well past the bounds.
struct SunCross: View {
    var disc: CGFloat
    var light: Light = .day
    @State private var start = Date()

    var body: some View {
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                drawSunCross(context, at: CGPoint(x: size.width / 2, y: size.height / 2), disc: disc, light: light,
                             t: elapsedMs(since: start, at: timeline.date))
            }
        }
        .accessibilityLabel("Cross")
    }
}

/// The light as a picture on a page: it takes `height` in the layout, but its aura is drawn well
/// beyond that, over whatever is round it, so it never shows the edge of its own canvas.
struct Glory: View {
    var disc: CGFloat
    var height: CGFloat

    var body: some View {
        Color.clear
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .overlay {
                SunCross(disc: disc)
                    .frame(width: disc * 3.3, height: disc * 3.3)
            }
            .allowsHitTesting(false)
            // Under whatever is beside it on the page.
            .zIndex(-1)
    }
}

// MARK: - Controls

/// A symbol that can be tapped, with room for a thumb round it.
struct RoundButton: View {
    var glyph: Glyph
    var label: String
    var tint: Color = Daybreak.ink
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            GlyphView(glyph: glyph, size: 26, color: tint)
                .frame(width: 56, height: 56)
                .contentShape(Circle())
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityLabel(label)
    }
}

/// A pushed daybreak page's heading: a round back button and the title beside it.
struct DayHeader: View {
    var title: String
    var onBack: () -> Void

    var body: some View {
        HStack(spacing: 6) {
            RoundButton(glyph: Glyphs.back, label: "Back", action: onBack)
            Text(title).font(DayType.headline).foregroundStyle(Daybreak.ink)
            Spacer()
        }
        .frame(minHeight: 72)
    }
}

/// A white card with a faint gold edge, for rows of entries.
struct DayCard<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        VStack(spacing: 0) { content }
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity)
            .background(.white, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Daybreak.gold.opacity(0.2), lineWidth: 1))
    }
}

/// A daybreak button: a white capsule with a faint gold edge, or, `prominent`, ink with the page
/// showing through in its words. The thing to do on a page.
struct DayButton: View {
    var title: String
    var glyph: Glyph? = nil
    var prominent = false
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if let glyph { GlyphView(glyph: glyph, size: 22, color: prominent ? Daybreak.page : Daybreak.bronze) }
                Text(title).font(DayType.label)
            }
            .foregroundStyle(prominent ? Daybreak.page : Daybreak.ink)
            .frame(maxWidth: .infinity, minHeight: 56)
            .background {
                if prominent {
                    Capsule().fill(Daybreak.ink)
                } else {
                    Capsule().fill(.white).overlay(Capsule().strokeBorder(Daybreak.gold.opacity(0.35), lineWidth: 1))
                }
            }
            .contentShape(Capsule())
        }
        .buttonStyle(PressStyle(scale: 0.97))
    }
}
