import Foundation

/// Milliseconds since 1970, as the Android app keeps time, so saved state reads the same on both.
public typealias Millis = Int64

public func nowMillis() -> Millis { Millis(Date().timeIntervalSince1970 * 1000) }

// MARK: - Catalogue: what exists to be blocked. Shipped as catalog.json.

/// A thing the user thinks of as one unit, e.g. "YouTube": its apps and its domains.
/// Granting a target unlocks all of them together.
public struct Target: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var name: String
    /// Android package names. iOS can't see these; it learns a target's apps from the user (see Wards).
    public var packages: [String]
    /// Domain suffixes: "youtube.com" also matches "m.youtube.com".
    public var domains: [String]

    public init(id: String, name: String, packages: [String] = [], domains: [String] = []) {
        self.id = id
        self.name = name
        self.packages = packages
        self.domains = domains
    }

    enum CodingKeys: String, CodingKey { case id, name, packages, domains }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = try c.decode(String.self, forKey: .name)
        packages = try c.decodeIfPresent([String].self, forKey: .packages) ?? []
        domains = try c.decodeIfPresent([String].self, forKey: .domains) ?? []
    }
}

/// A group of targets plus loose domains, e.g. "social" or "adult".
public struct Category: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var name: String
    public var targets: [String]
    public var domains: [String]
    /// Hard categories are always blocked. Nothing (grants, profiles) can override them.
    public var hard: Bool

    public init(id: String, name: String, targets: [String] = [], domains: [String] = [], hard: Bool = false) {
        self.id = id
        self.name = name
        self.targets = targets
        self.domains = domains
        self.hard = hard
    }

    enum CodingKeys: String, CodingKey { case id, name, targets, domains, hard }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = try c.decode(String.self, forKey: .name)
        targets = try c.decodeIfPresent([String].self, forKey: .targets) ?? []
        domains = try c.decodeIfPresent([String].self, forKey: .domains) ?? []
        hard = try c.decodeIfPresent(Bool.self, forKey: .hard) ?? false
    }
}

public struct Catalog: Codable, Hashable, Sendable {
    public var version: Int
    public var targets: [Target]
    public var categories: [Category]

    public init(version: Int = 1, targets: [Target] = [], categories: [Category] = []) {
        self.version = version
        self.targets = targets
        self.categories = categories
    }

    /// The catalogue that ships with the app (the same file as Android's assets/catalog.json).
    public static let bundled: Catalog = {
        guard let url = Bundle.module.url(forResource: "catalog", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let catalog = try? JSONDecoder().decode(Catalog.self, from: data)
        else { return Catalog() }
        return catalog
    }()
}

// MARK: - User configuration: profiles and what each tag does.

public enum Effect: String, Codable, Sendable { case block = "Block", allow = "Allow" }

public enum Selector: Hashable, Sendable {
    case target(String)
    case category(String)
}

extension Selector: Codable {
    enum CodingKeys: String, CodingKey { case type, id }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let id = try c.decode(String.self, forKey: .id)
        switch try c.decode(String.self, forKey: .type) {
        case "target": self = .target(id)
        case "category": self = .category(id)
        case let other: throw DecodingError.dataCorruptedError(forKey: .type, in: c, debugDescription: "Unknown selector \(other)")
        }
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        switch self {
        case .target(let id): try c.encode("target", forKey: .type); try c.encode(id, forKey: .id)
        case .category(let id): try c.encode("category", forKey: .type); try c.encode(id, forKey: .id)
        }
    }
}

public struct Rule: Codable, Hashable, Sendable {
    public var effect: Effect
    public var selector: Selector
    public init(_ effect: Effect, _ selector: Selector) {
        self.effect = effect
        self.selector = selector
    }
}

public struct Profile: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var name: String
    public var rules: [Rule]
    public init(id: String, name: String, rules: [Rule] = []) {
        self.id = id
        self.name = name
        self.rules = rules
    }
}

/// What scanning a tag does. Tags only hold geryon://tag/<id>; the meaning lives here.
public enum TagAction: Hashable, Sendable {
    /// Turn a profile on for `minutes`. Scanning again restarts the timer.
    case startProfile(profileId: String, minutes: Int)
    /// Turn a profile on (no timer) or off. On the base profile this pauses/resumes it.
    case toggleProfile(profileId: String)
    /// Let the user pick one target to unlock for `minutes`. `targets` limits the choice;
    /// nil means every target outside hard categories.
    case grant(targets: Set<String>?, minutes: Int)
    /// Re-establish the block: drop all grants, resume the base profile, optionally end profiles.
    case lockdown(endProfiles: Bool)
}

extension TagAction: Codable {
    enum CodingKeys: String, CodingKey { case type, profileId, minutes, targets, endProfiles }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        switch try c.decode(String.self, forKey: .type) {
        case "start_profile":
            self = .startProfile(profileId: try c.decode(String.self, forKey: .profileId), minutes: try c.decode(Int.self, forKey: .minutes))
        case "toggle_profile":
            self = .toggleProfile(profileId: try c.decode(String.self, forKey: .profileId))
        case "grant":
            self = .grant(targets: try c.decodeIfPresent(Set<String>.self, forKey: .targets),
                          minutes: try c.decodeIfPresent(Int.self, forKey: .minutes) ?? 10)
        case "lockdown":
            self = .lockdown(endProfiles: try c.decodeIfPresent(Bool.self, forKey: .endProfiles) ?? false)
        case let other:
            throw DecodingError.dataCorruptedError(forKey: .type, in: c, debugDescription: "Unknown tag action \(other)")
        }
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        switch self {
        case let .startProfile(profileId, minutes):
            try c.encode("start_profile", forKey: .type)
            try c.encode(profileId, forKey: .profileId)
            try c.encode(minutes, forKey: .minutes)
        case let .toggleProfile(profileId):
            try c.encode("toggle_profile", forKey: .type)
            try c.encode(profileId, forKey: .profileId)
        case let .grant(targets, minutes):
            try c.encode("grant", forKey: .type)
            try c.encode(targets.map { $0.sorted() }, forKey: .targets)
            try c.encode(minutes, forKey: .minutes)
        case let .lockdown(endProfiles):
            try c.encode("lockdown", forKey: .type)
            try c.encode(endProfiles, forKey: .endProfiles)
        }
    }
}

public struct TagBinding: Codable, Hashable, Sendable {
    public var tagId: String
    public var name: String
    public var action: TagAction
    public init(tagId: String, name: String, action: TagAction) {
        self.tagId = tagId
        self.name = name
        self.action = action
    }
}

public struct BlockConfig: Codable, Hashable, Sendable {
    public var baseProfileId: String
    public var profiles: [Profile]
    public var bindings: [TagBinding]

    public init(baseProfileId: String, profiles: [Profile] = [], bindings: [TagBinding] = []) {
        self.baseProfileId = baseProfileId
        self.profiles = profiles
        self.bindings = bindings
    }

    public func profile(_ id: String) -> Profile? { profiles.first { $0.id == id } }
    public func binding(_ tagId: String) -> TagBinding? { bindings.first { $0.tagId == tagId } }
}

// MARK: - Runtime state: what is switched on right now.

public struct ActiveProfile: Codable, Hashable, Sendable {
    public var profileId: String
    public var startedAt: Millis
    public var until: Millis?
    public init(profileId: String, startedAt: Millis, until: Millis? = nil) {
        self.profileId = profileId
        self.startedAt = startedAt
        self.until = until
    }
}

public struct Grant: Codable, Hashable, Sendable {
    public var targetId: String
    public var startedAt: Millis
    public var until: Millis
    public init(targetId: String, startedAt: Millis, until: Millis) {
        self.targetId = targetId
        self.startedAt = startedAt
        self.until = until
    }
}

public struct BlockState: Codable, Hashable, Sendable {
    public var activeProfiles: [ActiveProfile]
    public var grants: [Grant]
    /// Set by toggling the base profile off. Lockdown clears it.
    public var basePaused: Bool

    public init(activeProfiles: [ActiveProfile] = [], grants: [Grant] = [], basePaused: Bool = false) {
        self.activeProfiles = activeProfiles
        self.grants = grants
        self.basePaused = basePaused
    }

    /// Earliest timer that ends after `now`, or nil if nothing is on a timer.
    public func nextExpiry(_ now: Millis) -> Millis? {
        (activeProfiles.compactMap(\.until) + grants.map(\.until)).filter { $0 > now }.min()
    }
}

// MARK: - Evaluation

/// Something an enforcer asks about.
public enum Subject: Hashable, Sendable {
    /// A target's apps. On iOS apps are opaque tokens, so they are asked about by target.
    case app(targetId: String)
    case domain(String)
}

/// Which layer of the stack decided. Listed top (wins) to bottom.
public enum Layer: Sendable { case hard, grant, profile, base, `default` }

public struct Decision: Hashable, Sendable {
    public var blocked: Bool
    public var layer: Layer
    /// Category, profile or target id that decided, for display.
    public var sourceId: String?
    /// Display name of `sourceId`.
    public var sourceName: String?
    /// For grants: when the allowance ends.
    public var until: Millis?

    public init(blocked: Bool, layer: Layer, sourceId: String? = nil, sourceName: String? = nil, until: Millis? = nil) {
        self.blocked = blocked
        self.layer = layer
        self.sourceId = sourceId
        self.sourceName = sourceName
        self.until = until
    }

    public static let allowed = Decision(blocked: false, layer: .default)
}
