import Foundation

// Pure display helpers, kept here so they can be unit tested.

/// "4:05" under an hour, "1h 05m" above. Never negative.
public func formatRemaining(_ ms: Millis) -> String {
    let s = max(ms / 1000, 0)
    let h = s / 3600, m = (s % 3600) / 60, sec = s % 60
    return h > 0 ? String(format: "%dh %02dm", h, m) : String(format: "%d:%02d", m, sec)
}

public func formatMinutes(_ minutes: Int) -> String {
    if minutes >= 60 && minutes % 60 == 0 { return "\(minutes / 60) h" }
    if minutes > 60 { return "\(minutes / 60) h \(minutes % 60) min" }
    return "\(minutes) min"
}

/// How long the prayer opens something for.
public let unlockChoices = [5, 10, 20, 30]

/// How many icons the outer rim holds before a second, inner circle is started.
public let pitRim = 12

/// Where an icon stands: `radius` as a share of the pit's width, `angle` in radians.
public struct PitSlot: Equatable, Sendable {
    public var radius: Double
    public var angle: Double
}

/// Places `count` icons evenly round the rim (at `rim`), the first at the top; any overflow goes deeper.
public func pitSlots(_ count: Int, rim: Double = 0.775 / 2) -> [PitSlot] {
    let outer = min(count, pitRim)
    func ring(_ n: Int, _ radius: Double) -> [PitSlot] {
        (0..<n).map { PitSlot(radius: radius, angle: Double($0) * 2 * .pi / Double(n) - .pi / 2) }
    }
    return ring(outer, rim) + ring(count - outer, 0.22)
}

/// The geryon tag id in geryon://tag/<id>, or nil if the URL isn't one.
public func geryonTagId(_ url: URL?) -> String? {
    guard let url, url.scheme?.lowercased() == "geryon", url.host?.lowercased() == "tag" else { return nil }
    let id = url.lastPathComponent
    return id.isEmpty || id == "/" ? nil : id
}

/// The URL a geryon tag holds.
public func geryonTagURL(_ id: String) -> URL { URL(string: "geryon://tag/\(id)")! }
