import Foundation

// Which doors stand where on the home screen, and how its pages come to rest. The same as
// Android's ui/Tiers.kt and HomeScreen's pageAfter, kept here so they can be unit tested.
//
// Below the light there are three tiers. The first is what a phone is for, and is simply there.
// The second is everything else, and waits behind the Jesus Prayer. The third is what the
// catalogue holds: it appears in neither, and only an unlock tag opens the way down to it.

/// The three heights of the home screen, from the light downwards.
public enum HomeLayer {
    public static let light = 0
    public static let firstTier = 1
    public static let secondTier = 2
    public static let count = 3
}

/// The first tier until the user moves something: the phone's `basics` and the `messengers` it
/// has, never the `errands` (mail, browser, store), which belong a tier further down.
public func startingFirstTier(basics: [String], messengers: [String], errands: Set<String>) -> [String] {
    var out: [String] = []
    for id in basics + messengers where !errands.contains(id) && !out.contains(id) { out.append(id) }
    return out
}

/// `items` split into the first tier and the second, each in the order given.
public func splitTiers<T>(_ items: [T], first: Set<String>, id: (T) -> String) -> (first: [T], second: [T]) {
    var a: [T] = [], b: [T] = []
    for item in items { if first.contains(id(item)) { a.append(item) } else { b.append(item) } }
    return (a, b)
}

/// Those of `items` whose name answers to `query`, best first: names that begin with it, then
/// names with a word that begins with it, then names that merely contain it. Case is ignored.
public func searchByName<T>(_ items: [T], _ query: String, name: (T) -> String) -> [T] {
    let q = query.trimmingCharacters(in: .whitespaces).lowercased()
    if q.isEmpty { return items }
    func rank(_ item: T) -> Int {
        let n = name(item).lowercased()
        if n.hasPrefix(q) { return 0 }
        if n.split(whereSeparator: { " -._".contains($0) }).contains(where: { $0.hasPrefix(q) }) { return 1 }
        if n.contains(q) { return 2 }
        return 3
    }
    return items.enumerated()
        .map { (offset: $0.offset, item: $0.element, rank: rank($0.element)) }
        .filter { $0.rank < 3 }
        .sorted { ($0.rank, $0.offset) < ($1.rank, $1.offset) }
        .map(\.item)
}

/// Where a pager let go between pages, `at`, comes to rest: on to the next page the way it was
/// flicked, if `velocity` (forwards positive) reaches `flick`; else whichever page is nearer.
public func pageAfter(_ at: Double, velocity: Double, flick: Double) -> Int {
    if velocity >= flick { return Int(at.rounded(.up)) }
    if velocity <= -flick { return Int(at.rounded(.down)) }
    return Int(at.rounded(.toNearestOrAwayFromZero))
}
