import DeviceActivity
import FamilyControls
import Foundation
import GeryonCore
import ManagedSettings

// Compiled into the app and all three extensions: how the policy becomes Screen Time shields.
//
// iOS never tells an app which apps are installed or what they are called: it hands out opaque
// tokens for apps the user picks. So each catalogue target's apps are picked once on the wards
// page, and kept here (target id → selection) where the extensions can read them too.

enum AppGroup {
    static let id = "group.io.github.arboeckh.geryon"
    static var files: BlockFiles { BlockFiles.shared(appGroup: id) }
}

/// The apps the user picked for each target.
enum AppChoices {
    private static let file = "apps.json"

    static func load() -> [String: FamilyActivitySelection] {
        AppGroup.files.read(file, as: [String: FamilyActivitySelection].self) ?? [:]
    }

    static func save(_ choices: [String: FamilyActivitySelection]) {
        AppGroup.files.write(file, choices)
    }

    /// The target whose picked apps include `token`.
    static func target(for token: ApplicationToken, in choices: [String: FamilyActivitySelection] = load()) -> String? {
        choices.first { $0.value.applicationTokens.contains(token) }?.key
    }

    /// The target that owns `domain`, from the catalogue.
    static func target(forDomain domain: String, catalog: Catalog = .bundled) -> Target? {
        let suffixes = Set(CatalogIndex.suffixesOf(CatalogIndex.normalizeDomain(domain)))
        return catalog.targets.first { t in t.domains.contains { suffixes.contains(CatalogIndex.normalizeDomain($0)) } }
    }
}

/// Puts the shields up and down to match the policy. Safe to call as often as you like.
enum Shields {
    private static let store = ManagedSettingsStore()

    /// Safari's content filter takes at most this many extra domains.
    static let maxWebDomains = 50

    static var authorized: Bool { AuthorizationCenter.shared.authorizationStatus == .approved }

    static func apply(_ policy: Policy, now: Millis = nowMillis()) {
        guard authorized else { return }
        let choices = AppChoices.load()
        var apps = Set<ApplicationToken>()
        var webTokens = Set<WebDomainToken>()
        var categories = Set<ActivityCategoryToken>()
        for target in policy.index.catalog.targets where policy.decide(target: target, now: now).blocked {
            guard let picked = choices[target.id] else { continue }
            apps.formUnion(picked.applicationTokens)
            webTokens.formUnion(picked.webDomainTokens)
            categories.formUnion(picked.categoryTokens)
        }
        store.shield.applications = apps.isEmpty ? nil : apps
        store.shield.webDomains = webTokens.isEmpty ? nil : webTokens
        store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories)
        store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories)

        // Apple's own adult-content filter (Screen Time's "Limit Adult Websites"), which follows
        // the whole category, plus the catalogue's domains on top.
        let domains = blockedDomains(policy, now: now)
        store.webContent.blockedByFilter = .auto(Set(domains.map { WebDomain(domain: $0) }))
    }

    /// Domains to add to Apple's filter: the always-blocked categories first, then the first two
    /// domains of each blocked target (the rest are mostly CDNs, which don't matter once the
    /// site itself is closed). Capped at what the filter accepts.
    static func blockedDomains(_ policy: Policy, now: Millis) -> [String] {
        let index = policy.index
        var out: [String] = []
        // The DNS-over-HTTPS hosts only matter to Android's DNS VPN.
        for c in index.catalog.categories where c.hard && c.id != "doh" { out += c.domains }
        for t in index.catalog.targets where policy.decide(target: t, now: now).blocked { out += t.domains.prefix(2) }
        var seen = Set<String>()
        return Array(out.filter { seen.insert($0).inserted }.prefix(maxWebDomains))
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
        Shields.apply(Policy(index: CatalogIndex(.bundled), config: files.loadConfig(), state: state))
    }
}
