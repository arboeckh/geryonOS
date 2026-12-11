import SwiftUI
import UIKit

/// The look of everything above the pit: limewashed stone, charcoal and one gold, round a cross
/// pattée. The way down itself keeps the engraved look of `Engraved`. The same colours as
/// Android's ui/Daybreak.kt.
enum Daybreak {
    static let ink = Color(hex: 0x2E2B27)
    /// Names under symbols: quieter than `ink`, still easy to read.
    static let quiet = Color(hex: 0x5F5A52)
    static let muted = Color(hex: 0x8C867C)
    /// The gold, dark enough to read as words.
    static let bronze = Color(hex: 0x7D6A45)
    /// The gold of the rings round the cross.
    static let gold = Color(hex: 0xB49A68)
    static let page = Color(hex: 0xF1EDE5)
    /// A shade darker than the page, for what sits in it.
    static let well = Color(hex: 0xE4DDD0)
    /// A shade lighter than the page: cards and buttons.
    static let card = Color(hex: 0xF7F4EE)
    static let alarm = Color(hex: 0x9A3412)
    /// The fine line round a symbol, a card or a button.
    static let hairline = Color(hex: 0x2E2B27, alpha: 0x29 / 255.0)

    /// Ink on the darker stone, and the light on it.
    static let duskInk = Color(hex: 0x2A2723)
    static let duskBronze = Color(hex: 0x4A443B)
    static let glow = Color(hex: 0xFBF8F2)

    /// Home: the page, flat.
    static let morning = page
}

/// Jost, one variable font cut at the weights the pages use, as on Android.
enum DayType {
    static func sans(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font { Font(jost(size, weight)) }
    /// The large, light lines: the hour, headings.
    static func light(_ size: CGFloat) -> Font { sans(size, .light) }

    static let hour = light(44)
    static let headline = light(25)
    static let title = sans(17, .medium)
    static let body = sans(15)
    static let small = sans(13)
    static let label = sans(15, .medium)

    /// Jost at `weight`, set on the font's weight axis; the system's sans if it isn't there.
    static func jost(_ size: CGFloat, _ weight: Font.Weight) -> UIFont {
        let w: Int = switch weight {
        case .ultraLight: 200
        case .thin: 100
        case .light: 300
        case .medium: 500
        case .semibold: 600
        case .bold: 700
        case .heavy: 800
        case .black: 900
        default: 400
        }
        guard let base = UIFont(name: "Jost-Regular", size: size) else {
            return .systemFont(ofSize: size, weight: uiWeight(w))
        }
        let axis = 0x7767_6874 // 'wght'
        let descriptor = base.fontDescriptor.addingAttributes([
            UIFontDescriptor.AttributeName(rawValue: kCTFontVariationAttribute as String): [axis: w],
        ])
        return UIFont(descriptor: descriptor, size: size)
    }

    private static func uiWeight(_ w: Int) -> UIFont.Weight {
        switch w {
        case ..<250: .thin
        case ..<350: .light
        case ..<450: .regular
        case ..<550: .medium
        default: .semibold
        }
    }
}

// MARK: - The cross pattée in its double ring

/// The colours of the cross and its rings: charcoal and gold on stone, pale on darker stone.
struct Light {
    var cross: RGBA
    var ring: RGBA

    static let day = Light(cross: RGBA(0x2E2B27, 0.88), ring: RGBA(0xB49A68))
    /// Where the stone is darkest.
    static let dusk = Light(cross: RGBA(0xF4EFE5), ring: RGBA(0xDCC9A0))
    /// On the darker stone.
    static let evening = Light(cross: RGBA(0x2A2723, 0.85), ring: RGBA(0x94794A))

    /// Part way from `a` to `b`.
    static func between(_ a: Light, _ b: Light, _ f: Double) -> Light {
        if f <= 0 { return a }
        if f >= 1 { return b }
        return Light(cross: a.cross.mix(b.cross, f), ring: a.ring.mix(b.ring, f))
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

/// A point of the upward arm, turned a quarter at a time about the middle of the square.
private func turned(_ x: CGFloat, _ y: CGFloat, _ quarters: Int) -> CGPoint {
    var dx = x - 50, dy = y - 50
    for _ in 0..<quarters { (dx, dy) = (-dy, dx) }
    return CGPoint(x: 50 + dx, y: 50 + dy)
}

/// The cross pattée, cut in a square 100 on a side: four arms curving out from a small square in
/// the middle to broad flat ends. One outline goes all the way round, so there are no seams in
/// it. The same curves as Android's ui/Cross.kt.
let crossPath: Path = {
    var p = Path()
    p.move(to: turned(47, 47, 0))
    for q in 0..<4 {
        func to(_ ax: CGFloat, _ ay: CGFloat, _ bx: CGFloat, _ by: CGFloat) {
            p.addQuadCurve(to: turned(bx, by, q), control: turned(ax, ay, q))
        }
        to(45.5, 31, 37.5, 19)
        to(50, 15.5, 62.5, 19)
        to(54.5, 31, 53, 47)
    }
    p.closeSubpath()
    return p
}()

/// How much of `disc` the outer ring takes across: the cross fits in a box this share of it.
let crossReach: CGFloat = 0.8

private func ring(_ c: CGPoint, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)) }

/// The cross in its double ring, centred on `at`; the outer ring is a little narrower than
/// `disc`. It holds still.
func drawCross(_ context: GraphicsContext, at: CGPoint, disc: CGFloat, light: Light = .day) {
    guard disc > 0 else { return }
    let fine = min(max(disc / 150, 0.8), 1.4)
    context.stroke(ring(at, disc * 0.39), with: .color(light.ring.color), lineWidth: fine * 1.3)
    context.stroke(ring(at, disc * 0.36), with: .color(light.ring.alpha(0.6)), lineWidth: fine * 0.75)
    var c = context
    c.translateBy(x: at.x - disc / 2, y: at.y - disc / 2)
    c.scaleBy(x: disc / 100, y: disc / 100)
    c.fill(crossPath, with: .color(light.cross.color))
}

/// The cross, centred in whatever room it is given. `disc` is how wide it is drawn, or less if
/// the room is too small for its rings.
struct Cross: View {
    var disc: CGFloat
    var light: Light = .day

    var body: some View {
        Canvas { context, size in
            let fits = min(disc, min(size.width, size.height) / crossReach)
            drawCross(context, at: CGPoint(x: size.width / 2, y: size.height / 2), disc: fits, light: light)
        }
        .accessibilityLabel("Cross")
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

/// One of geryon's symbols in a hairline circle, with no fill or shadow; the ring goes gold when
/// `done`.
struct RingedGlyph: View {
    var glyph: Glyph
    var size: CGFloat = 72
    var color: Color = Daybreak.ink
    var done = false

    var body: some View {
        Circle()
            .strokeBorder(done ? Daybreak.gold : Daybreak.hairline, lineWidth: done ? 1.5 : 1)
            .overlay(GlyphView(glyph: glyph, size: size / 2, color: color))
            .frame(width: size, height: size)
            .animation(.easeInOut, value: done)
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

/// A card a shade lighter than the stone, edged with a hairline, for rows of entries.
struct DayCard<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        VStack(spacing: 0) { content }
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity)
            .background(Daybreak.card, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Daybreak.hairline, lineWidth: 1))
    }
}

/// A daybreak button: a pale capsule edged with a hairline, or, `prominent`, charcoal with the
/// stone showing through in its words. The thing to do on a page.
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
                    Capsule().fill(Daybreak.card).overlay(Capsule().strokeBorder(Daybreak.hairline, lineWidth: 1))
                }
            }
            .contentShape(Capsule())
        }
        .buttonStyle(PressStyle(scale: 0.97))
    }
}
