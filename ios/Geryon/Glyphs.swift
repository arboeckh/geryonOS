import SwiftUI

/// One of geryon's own symbols: simple fine lines on a grid of 24, tinted wherever it is used.
struct Glyph {
    let path: Path

    /// From SVG path data, the same strings as Android's ui/Glyphs.kt.
    init(_ data: String...) {
        var p = Path()
        for d in data { SVGPath.append(d, to: &p) }
        path = p
    }
}

/// A glyph stroked at `size` points, as Android draws them: round ends, a line of 1.5 in 24.
struct GlyphView: View {
    var glyph: Glyph
    var size: CGFloat
    var color: Color

    var body: some View {
        Canvas { context, _ in
            var c = context
            c.scaleBy(x: size / 24, y: size / 24)
            c.stroke(glyph.path, with: .color(color), style: StrokeStyle(lineWidth: 1.5, lineCap: .round, lineJoin: .round))
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

enum Glyphs {
    // The three places at home.
    static let candle = Glyph("M10 11h4v8.5h-4z", "M12 8.6c-1.3 0-1.7-1.4 0-4 1.7 2.6 1.3 4 0 4zM8 19.5h8")
    static let father = Glyph(circle(12, 8.8, 2.4), circle(12, 8.6, 4.7), "M6.5 19.5c.6-3.3 2.8-5 5.5-5s4.9 1.7 5.5 5")
    static let bible = Glyph("M6.5 5.5A1.5 1.5 0 0 1 8 4h10v14H8a1.5 1.5 0 0 0-1.5 1.5z", "M6.5 19.5A1.5 1.5 0 0 0 8 21h10M12 7.5v6M9.8 9.6h4.4")

    // The page's own.
    static let down = Glyph("M8 10.5l4 4 4-4")
    static let close = Glyph("M7 7l10 10M17 7L7 17")
    static let back = Glyph("M19 12H5.5M11 6.5L5.5 12l5.5 5.5")
    static let search = Glyph(circle(11, 11, 6), "M15.5 15.5l4 4")
    static let wards = Glyph("M12 4l6 2.5V11c0 4.2-2.6 7.2-6 8.5-3.4-1.3-6-4.3-6-8.5V6.5z")
    static let microphone = Glyph("M12 4a2.5 2.5 0 0 1 2.5 2.5V11a2.5 2.5 0 0 1-5 0V6.5A2.5 2.5 0 0 1 12 4z", "M6.5 11a5.5 5.5 0 0 0 11 0M12 16.5V20")
    /// A tag giving off its signal: the iPhone only reads one when asked.
    static let tag = Glyph(circle(6, 12, 1.2), "M10 8.5a5 5 0 0 1 0 7M13 6a8.5 8.5 0 0 1 0 12M16 3.5a12 12 0 0 1 0 17")
    /// A key: the hardware key that, once set, opens the way down in place of the unlock tag.
    static let key = Glyph(circle(8, 12, 3.5), "M11.5 12H20M17 12v3M20 12v2.5")
}

private func circle(_ x: Double, _ y: Double, _ r: Double) -> String {
    "M\(x - r) \(y)a\(r) \(r) 0 1 0 \(r * 2) 0a\(r) \(r) 0 1 0 \(-r * 2) 0z"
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
