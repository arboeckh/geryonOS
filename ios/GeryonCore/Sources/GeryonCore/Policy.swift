import Foundation

/// Targets and categories a subject belongs to.
public struct Match: Equatable, Sendable {
    public var targets: Set<String>
    public var categories: Set<String>
    public var isEmpty: Bool { targets.isEmpty && categories.isEmpty }
    public static let none = Match(targets: [], categories: [])
}

/// Lookup tables over a `Catalog` so enforcers can classify apps and domains quickly.
public struct CatalogIndex: Sendable {
    public let catalog: Catalog
    public let targets: [String: Target]
    public let categories: [String: Category]
    private let domainToTargets: [String: Set<String>]
    private let targetToCategories: [String: Set<String>]
    private let categoryDomains: [String: Set<String>]
    private let hardCategoryIds: Set<String>

    /// `extraCategoryDomains` attaches large external blocklists to categories: category id → domain suffixes.
    public init(_ catalog: Catalog, extraCategoryDomains: [String: Set<String>] = [:]) {
        self.catalog = catalog
        targets = Dictionary(catalog.targets.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        categories = Dictionary(catalog.categories.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })

        var d2t: [String: Set<String>] = [:]
        for t in catalog.targets { for d in t.domains { d2t[Self.normalizeDomain(d), default: []].insert(t.id) } }
        domainToTargets = d2t

        var t2c: [String: Set<String>] = [:]
        for c in catalog.categories { for t in c.targets { t2c[t, default: []].insert(c.id) } }
        targetToCategories = t2c

        var cd: [String: Set<String>] = [:]
        for c in catalog.categories {
            let own = Set(c.domains.map(Self.normalizeDomain)).union(extraCategoryDomains[c.id] ?? [])
            if !own.isEmpty { cd[c.id] = own }
        }
        categoryDomains = cd
        hardCategoryIds = Set(catalog.categories.filter(\.hard).map(\.id))
    }

    /// Targets that sit in a hard category can never be granted.
    public func isGrantable(_ targetId: String) -> Bool {
        targets[targetId] != nil && (targetToCategories[targetId] ?? []).isDisjoint(with: hardCategoryIds)
    }

    public func grantableTargets() -> [Target] { catalog.targets.filter { isGrantable($0.id) } }

    public func isHard(categoryId: String) -> Bool { hardCategoryIds.contains(categoryId) }

    public func match(_ subject: Subject) -> Match {
        switch subject {
        case .app(let targetId):
            guard targets[targetId] != nil else { return .none }
            return Match(targets: [targetId], categories: categoriesOf([targetId]))
        case .domain(let name):
            return matchDomain(name)
        }
    }

    private func matchDomain(_ raw: String) -> Match {
        let suffixes = Self.suffixesOf(Self.normalizeDomain(raw))
        if suffixes.isEmpty { return .none }
        var targets = Set<String>()
        for s in suffixes { if let t = domainToTargets[s] { targets.formUnion(t) } }
        var categories = categoriesOf(targets)
        for (categoryId, domains) in categoryDomains where !categories.contains(categoryId) {
            if suffixes.contains(where: domains.contains) { categories.insert(categoryId) }
        }
        return targets.isEmpty && categories.isEmpty ? .none : Match(targets: targets, categories: categories)
    }

    private func categoriesOf(_ targets: Set<String>) -> Set<String> {
        targets.reduce(into: Set<String>()) { $0.formUnion(targetToCategories[$1] ?? []) }
    }

    public static func normalizeDomain(_ d: String) -> String {
        var s = d.trimmingCharacters(in: .whitespaces).lowercased()
        while s.hasSuffix(".") { s.removeLast() }
        return s
    }

    /// "a.b.example.com" → [a.b.example.com, b.example.com, example.com, com].
    public static func suffixesOf(_ domain: String) -> [String] {
        if domain.isEmpty { return [] }
        var out = [domain]
        var rest = Substring(domain)
        while let dot = rest.firstIndex(of: ".") {
            rest = rest[rest.index(after: dot)...]
            out.append(String(rest))
        }
        return out
    }
}

/// An immutable snapshot of everything needed to answer "is this blocked?".
///
/// The stack, top wins:
///  1. Hard categories: always block.
///  2. Grants: allow a target until its timer ends.
///  3. Active profiles, most recently started first.
///  4. The base profile (unless paused).
///  5. Default: allow.
///
/// Within one profile a rule naming a target beats a rule naming a category, and if both
/// Block and Allow match at the same level, Block wins. Timers are checked against `now`,
/// so a late cleanup of expired grants never lets anything through.
public struct Policy: Sendable {
    public let index: CatalogIndex
    public let config: BlockConfig
    public let state: BlockState

    public init(index: CatalogIndex, config: BlockConfig, state: BlockState) {
        self.index = index
        self.config = config
        self.state = state
    }

    public func decide(_ subject: Subject, now: Millis = nowMillis()) -> Decision {
        let match = index.match(subject)
        if match.isEmpty { return .allowed }

        if let id = match.categories.sorted().first(where: { index.categories[$0]?.hard == true }) {
            return Decision(blocked: true, layer: .hard, sourceId: id, sourceName: index.categories[id]?.name)
        }

        if let g = state.grants.filter({ $0.until > now && match.targets.contains($0.targetId) }).max(by: { $0.until < $1.until }) {
            return Decision(blocked: false, layer: .grant, sourceId: g.targetId, sourceName: index.targets[g.targetId]?.name, until: g.until)
        }

        let running = state.activeProfiles
            .filter { $0.until == nil || $0.until! > now }
            .sorted { $0.startedAt > $1.startedAt }
        for active in running {
            guard let profile = config.profile(active.profileId) else { continue }
            if let blocked = evaluate(profile, match) {
                return Decision(blocked: blocked, layer: .profile, sourceId: profile.id, sourceName: profile.name, until: active.until)
            }
        }

        if !state.basePaused, let base = config.profile(config.baseProfileId), let blocked = evaluate(base, match) {
            return Decision(blocked: blocked, layer: .base, sourceId: base.id, sourceName: base.name)
        }
        return .allowed
    }

    public func isBlocked(_ subject: Subject, now: Millis = nowMillis()) -> Bool { decide(subject, now: now).blocked }

    /// What the policy says about a whole target. Asked by the target itself rather than its
    /// domains, which are often shared between targets (fbcdn.net is Facebook's and Instagram's).
    public func decide(target: Target, now: Millis = nowMillis()) -> Decision {
        decide(.app(targetId: target.id), now: now)
    }

    /// True for block, false for allow, nil if the profile has no opinion.
    private func evaluate(_ profile: Profile, _ match: Match) -> Bool? {
        let targetRules = profile.rules.filter { if case .target(let id) = $0.selector { return match.targets.contains(id) }; return false }
        if let r = resolve(targetRules) { return r }
        let categoryRules = profile.rules.filter { if case .category(let id) = $0.selector { return match.categories.contains(id) }; return false }
        return resolve(categoryRules)
    }

    private func resolve(_ rules: [Rule]) -> Bool? {
        if rules.isEmpty { return nil }
        return rules.contains { $0.effect == .block }
    }
}
