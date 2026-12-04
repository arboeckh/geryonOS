import Foundation

public enum BlockError: Error, Equatable, LocalizedError {
    case unknownTarget(String)
    case notGrantable(String)

    public var errorDescription: String? {
        switch self {
        case .unknownTarget(let id): return "Unknown target \(id)"
        case .notGrantable(let name): return "\(name) can't be unlocked"
        }
    }
}

/// Pure state transitions. The store applies these and persists the result.
public enum Actions {
    static let minute: Millis = 60_000

    /// Drops expired grants and timed profiles.
    public static func prune(_ state: BlockState, now: Millis) -> BlockState {
        var s = state
        s.activeProfiles = s.activeProfiles.filter { $0.until == nil || $0.until! > now }
        s.grants = s.grants.filter { $0.until > now }
        return s
    }

    /// Starts (or restarts) a timed profile.
    public static func startProfile(_ state: BlockState, profileId: String, minutes: Int, now: Millis) -> BlockState {
        var s = state
        s.activeProfiles = s.activeProfiles.filter { $0.profileId != profileId }
            + [ActiveProfile(profileId: profileId, startedAt: now, until: now + Millis(minutes) * minute)]
        return s
    }

    /// Flips a profile on (no timer) or off. Toggling the base profile pauses/resumes it.
    public static func toggleProfile(_ state: BlockState, config: BlockConfig, profileId: String, now: Millis) -> BlockState {
        var s = state
        if profileId == config.baseProfileId {
            s.basePaused.toggle()
            return s
        }
        let on = isProfileOn(state, config: config, profileId: profileId, now: now)
        let others = s.activeProfiles.filter { $0.profileId != profileId }
        s.activeProfiles = on ? others : others + [ActiveProfile(profileId: profileId, startedAt: now)]
        return s
    }

    public static func isProfileOn(_ state: BlockState, config: BlockConfig, profileId: String, now: Millis) -> Bool {
        if profileId == config.baseProfileId { return !state.basePaused }
        return state.activeProfiles.contains { $0.profileId == profileId && ($0.until == nil || $0.until! > now) }
    }

    /// Unlocks `targetId` for `minutes`. Replaces any running grant for the same target.
    public static func grant(_ state: BlockState, index: CatalogIndex, targetId: String, minutes: Int, now: Millis) -> Result<BlockState, BlockError> {
        guard let target = index.targets[targetId] else { return .failure(.unknownTarget(targetId)) }
        guard index.isGrantable(targetId) else { return .failure(.notGrantable(target.name)) }
        var s = state
        s.grants = s.grants.filter { $0.targetId != targetId }
            + [Grant(targetId: targetId, startedAt: now, until: now + Millis(minutes) * minute)]
        return .success(s)
    }

    /// Lets one thing up for `minutes` by its own id, outside the catalogue: on the iPhone, what
    /// is held is whatever the user picked in Screen Time. Replaces a running grant for it.
    public static func grantHeld(_ state: BlockState, id: String, minutes: Int, now: Millis) -> BlockState {
        var s = state
        s.grants = s.grants.filter { $0.targetId != id } + [Grant(targetId: id, startedAt: now, until: now + Millis(minutes) * minute)]
        return s
    }

    public static func lockdown(_ state: BlockState, endProfiles: Bool) -> BlockState {
        var s = state
        s.grants = []
        s.basePaused = false
        if endProfiles { s.activeProfiles = [] }
        return s
    }

    /// Targets a grant tag offers: its own list (minus anything hard) or every grantable target.
    public static func grantOptions(_ index: CatalogIndex, allowed: Set<String>?) -> [Target] {
        index.grantableTargets().filter { allowed == nil || allowed!.contains($0.id) }
    }
}

/// The configuration, which the app doesn't let anyone edit: a base profile that blocks social
/// media and video, plus the two tags (written from the wards page): unlock one app for 10
/// minutes, and restore the block. The same as Android's block/Defaults.kt.
public enum Defaults {
    public static let baseProfileId = "base"
    public static let grantTagId = "unlock-10"
    public static let restoreTagId = "restore"

    public static let presetBindings = [
        TagBinding(tagId: grantTagId, name: "Unlock an app for 10 min", action: .grant(targets: nil, minutes: 10)),
        TagBinding(tagId: restoreTagId, name: "Restore blocks", action: .lockdown(endProfiles: true)),
    ]

    public static let config = BlockConfig(
        baseProfileId: baseProfileId,
        profiles: [
            Profile(id: baseProfileId, name: "Base", rules: [
                Rule(.block, .category("social")),
                Rule(.block, .category("video")),
            ]),
        ],
        bindings: presetBindings
    )

    /// What the two tags are called on the page.
    public static let tagNames = [grantTagId: "unlock tag", restoreTagId: "restore tag"]
}
