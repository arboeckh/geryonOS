import SwiftUI

/// One of geryon's own symbols: fine lines on a grid of 24, tinted wherever it is used.
struct Glyph {
    let path: Path

    /// From SVG path data, the same strings as Android's ui/Glyphs.kt.
    init(_ data: String...) {
        var p = Path()
        for d in data { SVGPath.append(d, to: &p) }
        path = p
    }
}

/// A glyph stroked at `size` points, as Android draws them: round ends, a line of 1.35 in 24.
struct GlyphView: View {
    var glyph: Glyph
    var size: CGFloat
    var color: Color

    var body: some View {
        Canvas { context, _ in
            var c = context
            c.scaleBy(x: size / 24, y: size / 24)
            c.stroke(glyph.path, with: .color(color), style: StrokeStyle(lineWidth: 1.35, lineCap: .round, lineJoin: .round))
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

enum Glyphs {
    // What a phone is for.
    static let phone = Glyph("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2")
    static let messages = Glyph("M4 5h16v11H9l-5 4z", "M8 9h8M8 12h5")
    static let calendar = Glyph("M4 7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M4 10h16M8 3v4M16 3v4")
    static let camera = Glyph("M4 8h3l2-3h6l2 3h3v11H4z", circle(12, 13, 3.5))
    static let photos = Glyph("M4 6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M4 17l5-5 4 4 3-3 4 4", circle(15, 9, 1.5))
    static let maps = Glyph("M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z", circle(12, 9.5, 2.5))
    static let contacts = Glyph(circle(9, 8, 3.5), "M3 20c0-4 2.5-6 6-6s6 2 6 6M16 5a3.5 3.5 0 0 1 0 7M18 15c2 1 3 2.5 3 5")
    static let clock = Glyph(circle(12, 12, 8.5), "M12 7v5l3.5 2")
    static let calculator = Glyph("M5 5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z", "M8 7h8M8.5 12h.1M12 12h.1M15.5 12h.1M8.5 16h.1M12 16h.1M15.5 16h.1")
    static let settings = Glyph(circle(12, 12, 3), "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1")

    // Errands.
    static let mail = Glyph("M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M3 7l9 7 9-7")
    static let store = Glyph("M5 8h14l-1 12H6z", "M9 8a3 3 0 0 1 6 0M10.5 11.5l4 2.5-4 2.5z")
    static let browser = Glyph(circle(12, 12, 8.5), "M3.5 12h17M12 3.5c3 3 3 14 0 17M12 3.5c-3 3-3 14 0 17")
    // iPhone's other errands, cut to match.
    static let notes = Glyph("M6 3h12v18H6z", "M9 8h6M9 12h6M9 16h3.5")
    static let music = Glyph("M9 18V6l11-2v12", circle(6.5, 18, 2.5), circle(17.5, 16, 2.5))
    static let files = Glyph("M3 7a1 1 0 0 1 1-1h5l2 2h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z")

    // The three at home.
    static let candle = Glyph("M9 11h6v10H9zM7 21h10", "M12 8c-2 0-2.5-2.2 0-6 2.5 3.8 2 6 0 6z")
    static let father = Glyph(dotted(12, 9, 7, 12), circle(12, 9, 3.2), "M6 21c0-4.5 2.5-7 6-7s6 2.5 6 7", "M9.8 11c.4 3 1.4 4.5 2.2 5 .8-.5 1.8-2 2.2-5")
    static let bible = Glyph("M6 3h13v18H7a2 2 0 0 1-2-2V4a1 1 0 0 1 1-1zM5 19a2 2 0 0 1 2-2h12", "M12 6v8M9 9h6")

    // The page's own.
    static let down = Glyph("M6 9l6 6 6-6")
    static let close = Glyph("M6 6l12 12M18 6L6 18")
    static let back = Glyph("M20 12H5M11 6l-6 6 6 6")
    static let search = Glyph(circle(10.5, 10.5, 6), "M15 15l5 5")
    static let wards = Glyph("M12 3l7 3v5c0 5-3 8.5-7 10-4-1.5-7-5-7-10V6z")
    static let microphone = Glyph("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3")
    /// A tag giving off its signal: the iPhone only reads one when asked.
    static let tag = Glyph(circle(6, 12, 1.2), "M10 8.5a5 5 0 0 1 0 7M13 6a8.5 8.5 0 0 1 0 12M16 3.5a12 12 0 0 1 0 17")
}

private func circle(_ x: Double, _ y: Double, _ r: Double) -> String {
    "M\(x - r) \(y)a\(r) \(r) 0 1 0 \(r * 2) 0a\(r) \(r) 0 1 0 \(-r * 2) 0z"
}

/// A circle broken into `dashes` short strokes: a halo.
private func dotted(_ x: Double, _ y: Double, _ r: Double, _ dashes: Int) -> String {
    (0..<dashes).map { i in
        let step = 2 * Double.pi / Double(dashes)
        let a = Double(i) * step, b = a + step * 0.22
        return "M\(x + r * cos(a)) \(y + r * sin(a))A\(r) \(r) 0 0 1 \(x + r * cos(b)) \(y + r * sin(b))"
    }.joined()
}

/// Just enough of SVG's path syntax for the glyphs: M L H V C S A Z, absolute and relative.
enum SVGPath {
    static func append(_ d: String, to path: inout Path) {
        var scanner = Tokens(Array(d.utf8))
        var current = CGPoint.zero, start = CGPoint.zero
        var lastControl: CGPoint?
        var command: UInt8 = 0
        while let next = scanner.command(or: command) {
            command = next
            let rel = command >= 97
            func pt() -> CGPoint? {
                guard let x = scanner.number(), let y = scanner.number() else { return nil }
                return rel ? CGPoint(x: current.x + x, y: current.y + y) : CGPoint(x: x, y: y)
            }
            var control: CGPoint?
            switch command | 0x20 {
            case UInt8(ascii: "m"):
                guard let p = pt() else { return }
                path.move(to: p); current = p; start = p
                // Further pairs after a move are lines.
                command = rel ? UInt8(ascii: "l") : UInt8(ascii: "L")
            case UInt8(ascii: "l"):
                guard let p = pt() else { return }
                path.addLine(to: p); current = p
            case UInt8(ascii: "h"):
                guard let x = scanner.number() else { return }
                current = CGPoint(x: rel ? current.x + x : x, y: current.y); path.addLine(to: current)
            case UInt8(ascii: "v"):
                guard let y = scanner.number() else { return }
                current = CGPoint(x: current.x, y: rel ? current.y + y : y); path.addLine(to: current)
            case UInt8(ascii: "c"):
                guard let c1 = pt(), let c2 = pt(), let p = pt() else { return }
                path.addCurve(to: p, control1: c1, control2: c2); current = p; control = c2
            case UInt8(ascii: "s"):
                let c1 = lastControl.map { CGPoint(x: 2 * current.x - $0.x, y: 2 * current.y - $0.y) } ?? current
                guard let c2 = pt(), let p = pt() else { return }
                path.addCurve(to: p, control1: c1, control2: c2); current = p; control = c2
            case UInt8(ascii: "a"):
                guard let rx = scanner.number(), let ry = scanner.number(), let rot = scanner.number(),
                      let large = scanner.flag(), let sweep = scanner.flag(), let p = pt() else { return }
                arc(&path, from: current, to: p, rx: rx, ry: ry, rotation: rot, large: large, sweep: sweep)
                current = p
            case UInt8(ascii: "z"):
                path.closeSubpath(); current = start
            default:
                return
            }
            lastControl = control
        }
    }

    /// An elliptical arc as cubic curves (the SVG spec's endpoint-to-centre conversion).
    private static func arc(_ path: inout Path, from p0: CGPoint, to p1: CGPoint, rx rx0: Double, ry ry0: Double,
                            rotation: Double, large: Bool, sweep: Bool) {
        var rx = abs(rx0), ry = abs(ry0)
        if rx == 0 || ry == 0 || p0 == p1 { path.addLine(to: p1); return }
        let phi = rotation * .pi / 180, cp = cos(phi), sp = sin(phi)
        let dx = (p0.x - p1.x) / 2, dy = (p0.y - p1.y) / 2
        let x1 = cp * dx + sp * dy, y1 = -sp * dx + cp * dy
        let scale = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
        if scale > 1 { rx *= sqrt(scale); ry *= sqrt(scale) }
        let num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
        let den = rx * rx * y1 * y1 + ry * ry * x1 * x1
        var k = sqrt(max(num / den, 0))
        if large == sweep { k = -k }
        let cx1 = k * rx * y1 / ry, cy1 = -k * ry * x1 / rx
        let cx = cp * cx1 - sp * cy1 + (p0.x + p1.x) / 2
        let cy = sp * cx1 + cp * cy1 + (p0.y + p1.y) / 2
        func angle(_ ux: Double, _ uy: Double, _ vx: Double, _ vy: Double) -> Double { atan2(ux * vy - uy * vx, ux * vx + uy * vy) }
        let theta = angle(1, 0, (x1 - cx1) / rx, (y1 - cy1) / ry)
        var delta = angle((x1 - cx1) / rx, (y1 - cy1) / ry, (-x1 - cx1) / rx, (-y1 - cy1) / ry)
        if !sweep && delta > 0 { delta -= 2 * .pi }
        if sweep && delta < 0 { delta += 2 * .pi }
        let pieces = max(Int(ceil(abs(delta) / (.pi / 2))), 1)
        let step = delta / Double(pieces)
        let t = 4.0 / 3 * tan(step / 4)
        func at(_ a: Double) -> CGPoint {
            CGPoint(x: cx + rx * cos(a) * cp - ry * sin(a) * sp, y: cy + rx * cos(a) * sp + ry * sin(a) * cp)
        }
        func slope(_ a: Double) -> CGPoint {
            CGPoint(x: -rx * sin(a) * cp - ry * cos(a) * sp, y: -rx * sin(a) * sp + ry * cos(a) * cp)
        }
        var a = theta
        for _ in 0..<pieces {
            let b = a + step
            let s = at(a), e = at(b), ds = slope(a), de = slope(b)
            path.addCurve(to: e, control1: CGPoint(x: s.x + t * ds.x, y: s.y + t * ds.y), control2: CGPoint(x: e.x - t * de.x, y: e.y - t * de.y))
            a = b
        }
    }

    private struct Tokens {
        let bytes: [UInt8]
        var i = 0
        init(_ b: [UInt8]) { bytes = b }

        mutating func skip() {
            while i < bytes.count, bytes[i] == 32 || bytes[i] == 44 || bytes[i] == 10 || bytes[i] == 9 { i += 1 }
        }

        /// The next command letter, or `last` again if numbers follow without one.
        mutating func command(or last: UInt8) -> UInt8? {
            skip()
            guard i < bytes.count else { return nil }
            let b = bytes[i]
            if (b >= 65 && b <= 90) || (b >= 97 && b <= 122) { i += 1; return b }
            return last == 0 ? nil : last
        }

        mutating func number() -> Double? {
            skip()
            let from = i
            if i < bytes.count, bytes[i] == 45 || bytes[i] == 43 { i += 1 }
            var dot = false
            while i < bytes.count {
                let b = bytes[i]
                if b >= 48 && b <= 57 { i += 1 } else if b == 46 && !dot { dot = true; i += 1 } else { break }
            }
            guard i > from else { return nil }
            return Double(String(decoding: bytes[from..<i], as: UTF8.self))
        }

        /// An arc's flag, which may be written with no space after it.
        mutating func flag() -> Bool? {
            skip()
            guard i < bytes.count, bytes[i] == 48 || bytes[i] == 49 else { return nil }
            defer { i += 1 }
            return bytes[i] == 49
        }
    }
}
