// Renders the shield icon: the cross in its circle of light, transparent background.
// Usage: swift design/launcher/render_shield_mark.swift <out.png> [size=360]
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let args = CommandLine.arguments
guard args.count >= 2 else { print("usage: render_shield_mark.swift <out.png> [size]"); exit(1) }
let size = args.count > 2 ? Int(args[2]) ?? 360 : 360
let S = CGFloat(size)
let space = CGColorSpaceCreateDeviceRGB()
let ctx = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0, space: space,
                    bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
// Flip to y-down so the cross is upright.
ctx.translateBy(x: 0, y: S)
ctx.scaleBy(x: 1, y: -1)

func rgb(_ hex: UInt32, _ a: CGFloat = 1) -> CGColor {
    CGColor(red: CGFloat((hex >> 16) & 255) / 255, green: CGFloat((hex >> 8) & 255) / 255,
            blue: CGFloat(hex & 255) / 255, alpha: a)
}
func radial(_ stops: [(CGFloat, CGColor)], radius: CGFloat) {
    let g = CGGradient(colorsSpace: space, colors: stops.map { $0.1 } as CFArray, locations: stops.map { $0.0 })!
    ctx.drawRadialGradient(g, startCenter: CGPoint(x: S / 2, y: S / 2), startRadius: 0,
                           endCenter: CGPoint(x: S / 2, y: S / 2), endRadius: radius, options: [])
}

// Aura
radial([(0, rgb(0xDEAA46, 0.42)), (1, rgb(0xDEAA46, 0))], radius: S / 2 * 0.9)
// Disc
let discD = S * 0.5
radial([(0, rgb(0xFFE9AC)), (0.30, rgb(0xEDBE5A)), (0.56, rgb(0xDDA640)), (0.78, rgb(0xEFC769)), (1, rgb(0xEFC769, 0))],
       radius: discD / 2)

// Cross
let pts: [(CGFloat, CGFloat)] = [(45.4, 16), (54.6, 16), (53, 34.6), (70, 32.8), (70, 42.2), (53, 40.4),
                                 (55, 85), (45, 85), (47, 40.4), (30, 42.2), (30, 32.8), (47, 34.6)]
let k = discD / 100
let path = CGMutablePath()
for (i, p) in pts.enumerated() {
    let pt = CGPoint(x: S / 2 + (p.0 - 50) * k, y: S / 2 + (p.1 - 50) * k)
    i == 0 ? path.move(to: pt) : path.addLine(to: pt)
}
path.closeSubpath()
ctx.setLineJoin(.round)
// Glow
for (w, a) in [(14.0, 0.06), (9.0, 0.09), (5.0, 0.14)] as [(CGFloat, CGFloat)] {
    ctx.addPath(path); ctx.setStrokeColor(CGColor(red: 1, green: 1, blue: 1, alpha: a))
    ctx.setLineWidth(w * k); ctx.strokePath()
}
// Edge
ctx.addPath(path); ctx.setStrokeColor(rgb(0x784B05, 0.6)); ctx.setLineWidth(2.2 * k); ctx.strokePath()
// Fill
ctx.addPath(path); ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1)); ctx.fillPath()

let url = URL(fileURLWithPath: args[1]) as CFURL
let dest = CGImageDestinationCreateWithURL(url, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(dest, ctx.makeImage()!, nil)
CGImageDestinationFinalize(dest)
