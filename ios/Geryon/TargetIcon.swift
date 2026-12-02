import GeryonCore
import SwiftUI
import UIKit

/// geryon's own, slightly demonic, take on each catalogue app's icon (sources in design/icons),
/// or a lettered disc for targets it has none for. `dimmed` prints it in black and white, for
/// things that are held.
struct TargetIcon: View {
    var target: Target
    var size: CGFloat
    var dimmed = false

    var body: some View {
        Group {
            if UIImage(named: "app_\(target.id)") != nil {
                Image("app_\(target.id)")
                    .resizable()
                    .interpolation(.high)
                    .scaledToFit()
                    // Weighted towards red, so a dark red mark on black (Netflix) doesn't vanish.
                    .grayscale(dimmed ? 1 : 0)
                    .brightness(dimmed ? 0.05 : 0)
            } else {
                Circle()
                    .fill(dimmed ? Engraved.faded : Engraved.red)
                    .overlay {
                        Text(target.name.prefix(1).uppercased())
                            .font(.custom(Engraved.smallCaps, size: size * 0.52))
                            .foregroundStyle(Engraved.bone)
                    }
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// A struck disc: paper (or, `blood` = 1, red) inside an ink ring with a hairline within it.
/// `timeLeft` draws the ring outside that drains as a grant runs out.
struct Medallion<Content: View>: View {
    var blood: Double
    var timeLeft: Double = 0
    @ViewBuilder var content: (CGFloat) -> Content

    // Built from shapes rather than one canvas, so the red can come up through the paper (and
    // drain out) by an ordinary animation of `blood`.
    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            ZStack {
                Circle().fill(Engraved.paper)
                Circle().fill(Engraved.red).opacity(blood)
                Circle().inset(by: 1).stroke(Engraved.ink, lineWidth: 2)
                Circle().inset(by: 4.5).stroke((blood > 0.5 ? Engraved.bone : Engraved.ink).opacity(0.55), lineWidth: 0.75)
                if timeLeft > 0 {
                    Circle()
                        .trim(from: 0, to: timeLeft)
                        .stroke(Engraved.red, lineWidth: 2.5)
                        .rotationEffect(.degrees(-90))
                        .padding(-4)
                }
                content(side)
            }
            .frame(width: side, height: side)
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }
}
