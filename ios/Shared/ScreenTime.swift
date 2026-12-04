import CryptoKit
import DeviceActivity
import FamilyControls
import Foundation
import GeryonCore
import ManagedSettings

// Compiled into the app and all three extensions: how what is held becomes Screen Time shields.
//
// iOS never tells an app which apps are installed or what they are called: it hands out opaque
// tokens for the apps the user picks. So there is no catalogue of apps here. The user picks, in
// one go, whatever should be held below; each pick (an app, a whole category, or a site) is one
// held thing, placed on a circle by where it stands in the list, worst last.

enum AppGroup {
    static let id = "group.io.github.arboeckh.geryon"
    static var files: BlockFiles { BlockFiles.shared(appGroup: id) }
}

/// The Screen Time token for one held thing.
enum HeldToken: Codable, Hashable {
    case app(ApplicationToken)
    case category(ActivityCategoryToken)
    case web(WebDomainToken)
}

/// One thing held below. `token` is what Screen Time knows it by; `standIn` names a catalogue
/// target instead, for the simulator, which can't pick apps.
struct HeldThing: Codable, Hashable, Identifiable {
    var id: String
    var token: HeldToken?
    var standIn: String?

    init(token: HeldToken) {
        self.token = token
        id = HeldThing.id(of: token)
    }

    init(standIn targetId: String) {
        standIn = targetId
        id = "stand-in." + targetId
    }

    /// A short id that stays the same for the same token, for grants and the saved order.
    static func id(of token: HeldToken) -> String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        let data = (try? encoder.encode(token)) ?? Data()
        return SHA256.hash(data: data).prefix(12).map { String(format: "%02x", $0) }.joined()
    }
}

/// What is held below, in order, worst last, and the picker's selection it came from.
struct Held: Codable {
    var things: [HeldThing] = []
    var selection = FamilyActivitySelection()

    private static let file = "held.json"

    static func load() -> Held {
        if let held = AppGroup.files.read(file, as: Held.self) { return held }
        // What was pointed out under the old wards page, one target at a time, is kept.
        guard let old = AppGroup.files.read("apps.json", as: [String: FamilyActivitySelection].self), !old.isEmpty else { return Held() }
        var selection = FamilyActivitySelection()
        for picked in old.values {
            selection.applicationTokens.formUnion(picked.applicationTokens)
            selection.categoryTokens.formUnion(picked.categoryTokens)
            selection.webDomainTokens.formUnion(picked.webDomainTokens)
        }
        var held = Held()
        held.choose(selection)
        held.save()
        return held
    }

    func save() { AppGroup.files.write(Held.file, self) }

    /// Takes a new selection: what is still picked keeps its place, and anything new goes in
    /// at the bottom.
    mutating func choose(_ picked: FamilyActivitySelection) {
        selection = picked
        let tokens = picked.applicationTokens.map(HeldToken.app)
            + picked.categoryTokens.map(HeldToken.category)
            + picked.webDomainTokens.map(HeldToken.web)
        let fresh = tokens.map(HeldThing.init(token:))
        let wanted = Set(fresh.map(\.id))
        var kept = things.filter { wanted.contains($0.id) }
        let known = Set(kept.map(\.id))
        kept += fresh.filter { !known.contains($0.id) }.sorted { $0.id < $1.id }
        things = kept
    }

    /// Which circle each is held in.
    var circles: [String: HellCircle] {
        Dictionary(uniqueKeysWithValues: zip(things.map(\.id), Descent.placement(count: things.count)))
    }
}

/// Puts the shields up and down to match what is held and what has been let up. Safe to call as
/// often as you like.
enum Shields {
    private static let store = ManagedSettingsStore()

    /// Safari's content filter takes at most this many extra domains.
    static let maxWebDomains = 50

    static var authorized: Bool { AuthorizationCenter.shared.authorizationStatus == .approved }

    static func apply(_ held: Held, state: BlockState, now: Millis = nowMillis()) {
        guard authorized else { return }
        let up = Set(state.grants.filter { $0.until > now }.map(\.targetId))
        var apps = Set<ApplicationToken>()
        var webTokens = Set<WebDomainToken>()
        var categories = Set<ActivityCategoryToken>()
        for thing in held.things where !up.contains(thing.id) {
            switch thing.token {
            case .app(let t): apps.insert(t)
            case .category(let t): categories.insert(t)
            case .web(let t): webTokens.insert(t)
            case nil: break
            }
        }
        store.shield.applications = apps.isEmpty ? nil : apps
        store.shield.webDomains = webTokens.isEmpty ? nil : webTokens
        store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories)
        store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories)

        // Apple's own adult-content filter (Screen Time's "Limit Adult Websites"), which follows
        // the whole category, plus the always-blocked categories' own domains on top.
        store.webContent.blockedByFilter = .auto(Set(alwaysBlockedDomains().map { WebDomain(domain: $0) }))
    }

    /// The domains of the catalogue's always-blocked categories (gambling and the like), capped at
    /// what the filter accepts. The DNS-over-HTTPS hosts only matter to Android's DNS VPN.
    static func alwaysBlockedDomains(_ catalog: Catalog = .bundled) -> [String] {
        var seen = Set<String>()
        let all = catalog.categories.filter { $0.hard && $0.id != "doh" }.flatMap(\.domains)
        return Array(all.filter { seen.insert($0).inserted }.prefix(maxWebDomains))
    }

    static func clearAll() { store.clearAllSettings() }
}

/// Grants end while geryon is closed. Screen Time wakes the monitor extension at each one's end,
/// and it puts the shield back up.
enum GrantTimers {
    private static let prefix = "grant."

    /// Screen Time won't monitor anything shorter than this.
    private static let shortest: TimeInterval = 15 * 60

    static func schedule(_ state: BlockState) {
        guard Shields.authorized else { return }
        let center = DeviceActivityCenter()
        let wanted = Set(state.grants.map { DeviceActivityName(prefix + $0.targetId) })
        let stale = center.activities.filter { $0.rawValue.hasPrefix(prefix) && !wanted.contains($0) }
        if !stale.isEmpty { center.stopMonitoring(stale) }

        let calendar = Calendar.current
        let fields: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute, .second]
        for grant in state.grants {
            let now = Date()
            let ends = Date(timeIntervalSince1970: TimeInterval(grant.until) / 1000)
            guard ends > now else { continue }
            // The interval has to be at least 15 minutes, so a shorter grant is told by the
            // warning that comes before the end: it is set to arrive just as the grant runs out.
            let intervalEnd = max(ends, now.addingTimeInterval(shortest + 60))
            let warning = Int(intervalEnd.timeIntervalSince(ends).rounded())
            let schedule = DeviceActivitySchedule(
                intervalStart: calendar.dateComponents(fields, from: now),
                intervalEnd: calendar.dateComponents(fields, from: intervalEnd),
                repeats: false,
                warningTime: warning > 0 ? DateComponents(minute: warning / 60, second: warning % 60) : nil
            )
            let name = DeviceActivityName(prefix + grant.targetId)
            center.stopMonitoring([name])
            try? center.startMonitoring(name, during: schedule)
        }
    }
}

/// Reads the shared state, drops what has run out, and puts the shields where they belong.
/// What the extensions do when Screen Time wakes them.
enum Enforcement {
    static func refreshFromFiles() {
        let files = AppGroup.files
        let state = files.loadState()
        files.write("state.json", state)
        Shields.apply(Held.load(), state: state)
    }
}
