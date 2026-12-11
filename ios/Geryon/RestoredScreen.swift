import GeryonCore
import SwiftUI
import UIKit

// When things happen, in milliseconds from the tag being tapped.
private let firstFall = 450.0
private let fall = 950.0
private let light = 2_700.0
private let white = 3_700.0
private let clear = 4_950.0

/// The limb takes the outside tenth of the plate, as in the way down.
private let plateShare = 0.9
/// Where on a circle what is held stands, as in the way down.
private let ledge = (1 + Descent.shrink) / 2

/// After a restore tag, or at the end of setup: the way down itself, the same plate and wheel the
/// unlock tag opens. Everything held stands round the wood; the wheel turns by itself, the way it
/// is turned to go down, faster and faster, and each one is carried down to its own circle, the
/// red draining out of whatever was up. Then the eye follows them down, light breaks out of the
/// bottom and takes the whole page, and as it clears the home page is under it, on the stone,
/// its cross coming to rest where it stands there. Tap to leave.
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
            let side = min(w - 40, 440)
            let icon = min(58, side * 0.155)
            let centre = CGPoint(x: w / 2, y: h / 2)
            // This page covers the whole screen, so the room the system keeps is asked of the window.
            let insets = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first?.safeAreaInsets ?? .zero

            TimelineView(.animation) { timeline in
                let t = elapsedMs(since: start, at: timeline.date)
                let turn = spin(t)
                // At the end the eye goes down after them.
                let depth = 2.4 * easeIn(phase(t, 2_200, white), 2.2)
                ZStack(alignment: .top) {
                    // Morning, under everything until the light has passed: the home page's own
                    // frame on the stone, its cross coming to rest where it stands there.
                    if t >= white {
                        let home = easeOut(phase(t, white, clear), 2)
                        let words = easeOut(phase(t, clear - 200, clear + 700), 3)
                        Daybreak.morning
                        HomeFrame {
                            HomeTop {}.opacity(home)
                        } cross: {
                            Cross(disc: HomeRooms.disc)
                                .scaleEffect(mix(1.15, 1, easeOut(phase(t, white, clear + 600), 3)))
                                .opacity(home)
                        } middle: {
                            VStack(spacing: 8) {
                                Text("The circle is broken")
                                    .font(DayType.headline)
                                    .foregroundStyle(Daybreak.ink)
                                Text("All is cast down, and held again.")
                                    .font(DayType.body)
                                    .foregroundStyle(Daybreak.muted)
                            }
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                            .opacity(words)
                            .offset(y: (1 - words) * 12)
                        } places: {
                            PlacesRow().opacity(home)
                        } foot: {
                            Text("Tap to go on")
                                .font(DayType.small)
                                .foregroundStyle(Daybreak.muted)
                                .opacity(phase(t, clear + 1_300, clear + 2_000))
                        }
                        // Taps go through all of it, to close.
                        .allowsHitTesting(false)
                        .padding(.top, insets.top)
                        .padding(.bottom, insets.bottom)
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
                            Spacer().frame(height: insets.top + 18)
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
                                drawRays(context, origin: centre, inner: r * 0.5, outer: r * 1.9, color: Daybreak.glow.opacity(0.9), count: 72, turn: t * 0.02, stroke: 2)
                                context.fill(Path(ellipseIn: CGRect(x: centre.x - r, y: centre.y - r, width: r * 2, height: r * 2)), with: .radialGradient(
                                    Gradient(stops: [.init(color: Daybreak.glow, location: 0), .init(color: Color(hex: 0xFFF3D2), location: 0.62), .init(color: Daybreak.glow.opacity(0), location: 1)]),
                                    center: centre, startRadius: 0, endRadius: max(r, 1)
                                ))
                                // By the end there is nothing else.
                                context.fill(full, with: .color(Daybreak.glow.opacity(easeIn(phase(p, 0.6, 1), 2))))
                            } else {
                                context.fill(full, with: .color(Daybreak.glow.opacity(1 - easeInOut(phase(t, white, clear)))))
                            }
                        }
                    }

                }
                .frame(width: w, height: h)
                .opacity(phase(t, 0, 220))
            }
        }
        .background(Daybreak.morning)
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
