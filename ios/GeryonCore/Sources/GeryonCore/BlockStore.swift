import Foundation

/// What happened when a tag was scanned.
public enum ScanOutcome: Equatable, Sendable {
    /// The tag has no action yet.
    case unbound(tagId: String)
    /// The action ran. `message` is a one-line summary for the user.
    case applied(tagId: String, binding: TagBinding, message: String)
    /// A grant tag: ask the user which target to unlock, then call `BlockStore.grant`.
    case pickGrant(tagId: String, binding: TagBinding, options: [Target], minutes: Int)
}

/// Where config and state are kept. The app and its Screen Time extensions share one folder
/// (the App Group container), so the extensions see the same grants as the app.
public struct BlockFiles: Sendable {
    public let dir: URL

    public init(dir: URL) {
        self.dir = dir
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    }

    /// The App Group's folder, or the app's own if the group isn't available (e.g. unsigned builds).
    public static func shared(appGroup: String = "group.io.github.arboeckh.geryon") -> BlockFiles {
        let base = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup)
            ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return BlockFiles(dir: base.appendingPathComponent("block", isDirectory: true))
    }

    public func read<T: Decodable>(_ name: String, as type: T.Type) -> T? {
        guard let data = try? Data(contentsOf: dir.appendingPathComponent(name)) else { return nil }
        return try? JSONDecoder().decode(T.self, from: data)
    }

    public func write<T: Encodable>(_ name: String, _ value: T) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(value) else { return }
        try? data.write(to: dir.appendingPathComponent(name), options: .atomic)
    }

    public func loadConfig() -> BlockConfig { read("config.json", as: BlockConfig.self) ?? Defaults.config }
    public func loadState(now: Millis = nowMillis()) -> BlockState {
        Actions.prune(read("state.json", as: BlockState.self) ?? BlockState(), now: now)
    }
    public func loadPolicy(catalog: Catalog = .bundled, now: Millis = nowMillis()) -> Policy {
        Policy(index: CatalogIndex(catalog), config: loadConfig(), state: loadState(now: now))
    }
}

/// Single source of truth for the catalogue, config and runtime state, as the app sees them.
/// Not thread-safe: use it from the main actor. `onChange` runs after every change, which is
/// where the app re-applies the shields.
public final class BlockStore {
    public let catalog: Catalog
    public let index: CatalogIndex
    public private(set) var config: BlockConfig
    public private(set) var state: BlockState
    public var onChange: (() -> Void)?

    private let files: BlockFiles
    private let clock: () -> Millis

    public init(files: BlockFiles, catalog: Catalog = .bundled, clock: @escaping () -> Millis = nowMillis) {
        self.files = files
        self.catalog = catalog
        self.index = CatalogIndex(catalog)
        self.clock = clock
        config = files.loadConfig()
        state = files.loadState(now: clock())
    }

    public var policy: Policy { Policy(index: index, config: config, state: state) }

    /// Reads state again, e.g. after an extension changed it while the app was away.
    public func reload() {
        config = files.loadConfig()
        state = files.loadState(now: clock())
        onChange?()
    }

    /// Drops whatever has run out. Returns true if anything did.
    @discardableResult
    public func prune() -> Bool {
        let pruned = Actions.prune(state, now: clock())
        guard pruned != state else { return false }
        setState(pruned)
        return true
    }

    // MARK: Tags

    public func onTagScanned(_ tagId: String) -> ScanOutcome {
        guard let binding = config.binding(tagId) else { return .unbound(tagId: tagId) }
        let now = clock()
        let current = Actions.prune(state, now: now)
        let message: String
        switch binding.action {
        case let .startProfile(profileId, minutes):
            setState(Actions.startProfile(current, profileId: profileId, minutes: minutes, now: now))
            message = "\(profileName(profileId)) on for \(minutes) min"
        case let .toggleProfile(profileId):
            let next = Actions.toggleProfile(current, config: config, profileId: profileId, now: now)
            setState(next)
            message = "\(profileName(profileId)) \(Actions.isProfileOn(next, config: config, profileId: profileId, now: now) ? "on" : "off")"
        case let .lockdown(endProfiles):
            setState(Actions.lockdown(current, endProfiles: endProfiles))
            message = endProfiles ? "Block restored, profiles ended" : "Block restored"
        case let .grant(targets, minutes):
            return .pickGrant(tagId: tagId, binding: binding, options: Actions.grantOptions(index, allowed: targets), minutes: minutes)
        }
        return .applied(tagId: tagId, binding: binding, message: message)
    }

    /// Unlocks a target, after the prayer.
    @discardableResult
    public func grant(_ targetId: String, minutes: Int) -> Result<Grant, BlockError> {
        let now = clock()
        switch Actions.grant(Actions.prune(state, now: now), index: index, targetId: targetId, minutes: minutes, now: now) {
        case .success(let next):
            setState(next)
            return .success(next.grants.first { $0.targetId == targetId }!)
        case .failure(let e):
            return .failure(e)
        }
    }

    /// Lets up one of the things the iPhone holds (see `Actions.grantHeld`), after the prayer.
    @discardableResult
    public func grantHeld(_ id: String, minutes: Int) -> Grant {
        let now = clock()
        let next = Actions.grantHeld(Actions.prune(state, now: now), id: id, minutes: minutes, now: now)
        setState(next)
        return next.grants.first { $0.targetId == id }!
    }

    public func endGrant(_ targetId: String) {
        var s = state
        s.grants.removeAll { $0.targetId == targetId }
        setState(s)
    }

    /// Same as a toggle tag: flips a profile on/off, or pauses/resumes the base profile.
    public func toggleProfile(_ profileId: String) {
        let now = clock()
        setState(Actions.toggleProfile(Actions.prune(state, now: now), config: config, profileId: profileId, now: now))
    }

    public func bindTag(_ binding: TagBinding) {
        var c = config
        c.bindings = c.bindings.filter { $0.tagId != binding.tagId } + [binding]
        config = c
        files.write("config.json", c)
        onChange?()
    }

    private func setState(_ s: BlockState) {
        state = s
        files.write("state.json", s)
        onChange?()
    }

    private func profileName(_ id: String) -> String { config.profile(id)?.name ?? id }
}
