import Foundation

// The way down, and who is held where. The same as Android's ui/Circles.kt, with the same tests.

/// The stops on the way down: the wood where it starts, then Dante's nine circles. (Not `Circle`,
/// which SwiftUI already has.)
public enum HellCircle: Int, CaseIterable, Comparable, Sendable {
    case wood, limbo, lust, gluttony, greed, wrath, heresy, violence, fraud, treachery

    public static func < (a: HellCircle, b: HellCircle) -> Bool { a.rawValue < b.rawValue }

    public var numeral: String {
        ["", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"][rawValue]
    }

    public var title: String {
        switch self {
        case .wood: "The Dark Wood"
        case .limbo: "Limbo"
        case .lust: "The Lustful"
        case .gluttony: "The Gluttons"
        case .greed: "The Hoarders"
        case .wrath: "The Wrathful"
        case .heresy: "The Heretics"
        case .violence: "The Violent"
        case .fraud: "Malebolge"
        case .treachery: "Cocytus"
        }
    }

    public var line: String {
        switch self {
        case .wood: "The straight way is lost."
        case .limbo: "No torment here, only sighing without hope."
        case .lust: "Blown about for ever by a wind that never rests."
        case .gluttony: "Sunk in the mire, under a cold and endless rain."
        case .greed: "Rolling great weights against one another, to no end."
        case .wrath: "Tearing at one another in the marsh of Styx."
        case .heresy: "Shut in open tombs, with the fire inside."
        case .violence: "Sunk in the river of blood."
        case .fraud: "Ten ditches of stone, for those who deceive."
        case .treachery: "The lake of ice. What is held here is never let up."
        }
    }
}

/// Where each catalogue app is held: the worse it is, the further down. Anything the catalogue
/// gains that isn't placed here goes to `unplaced`.
private let held: [String: HellCircle] = [
    "linkedin": .limbo,
    "snapchat": .lust,
    "netflix": .gluttony,
    "youtube": .gluttony,
    "pinterest": .greed,
    "x": .wrath,
    "reddit": .wrath,
    "threads": .heresy,
    "facebook": .heresy,
    "twitch": .violence,
    "instagram": .fraud,
    "tiktok": .fraud,
]

/// Deep, so that something new is hard to reach until it has been given a place.
public let unplaced = HellCircle.fraud

public func circleOf(_ target: Target) -> HellCircle { held[target.id] ?? unplaced }

/// The wheel: turning it clockwise goes down, and everything is measured in degrees of turn.
public enum Descent {
    /// How far the wheel is turned to go down one circle.
    public static let turnPerCircle = 270.0

    /// Each circle is this much narrower than the one above it, seen from over the mouth.
    public static let shrink = 0.62

    public static let bottom = HellCircle.allCases.count - 1
    public static let maxTurn = Double(bottom) * turnPerCircle

    public static func clamp(_ turn: Double) -> Double { min(max(turn, 0), maxTurn) }

    /// 0 in the wood, 9 on the ice, and everything between while the wheel is turning.
    public static func depth(_ turn: Double) -> Double { clamp(turn) / turnPerCircle }

    /// The circle the wheel is nearest, which is where it comes to rest when let go.
    public static func nearest(_ turn: Double) -> HellCircle {
        HellCircle(rawValue: Int(depth(turn).rounded(.toNearestOrAwayFromZero)))!
    }

    public static func restingTurn(_ turn: Double) -> Double { Double(nearest(turn).rawValue) * turnPerCircle }

    /// How large circle `index` looks from `depth`: 1 when you stand on it, smaller below you,
    /// larger (and soon out of sight) once you have passed it.
    public static func scale(_ index: Int, _ depth: Double) -> Double { pow(shrink, Double(index) - depth) }

    /// Where the iPhone holds `count` things, given worst last: spread evenly from Limbo to
    /// Malebolge, so the worse a thing is the further the wheel turns to reach it. iOS never says
    /// which app a Screen Time token is, so the order the user puts them in stands for `circleOf`.
    public static func placement(count: Int) -> [HellCircle] {
        let room = Double(HellCircle.fraud.rawValue)
        return (0..<max(count, 0)).map { i in
            HellCircle(rawValue: 1 + Int((Double(i) + 0.5) * room / Double(count)))!
        }
    }

    /// Whether what stands on circle `index` can be touched from `depth`.
    public static func withinReach(_ index: Int, _ depth: Double) -> Bool { index > 0 && abs(Double(index) - depth) < 0.2 }
}
