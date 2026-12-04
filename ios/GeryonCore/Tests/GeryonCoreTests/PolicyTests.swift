import XCTest
@testable import GeryonCore

/// The same cases as Android's PolicyTest, so both engines decide alike.
final class PolicyTests: XCTestCase {
    let catalog = Catalog(
        targets: [
            Target(id: "youtube", name: "YouTube", domains: ["youtube.com", "googlevideo.com"]),
            Target(id: "instagram", name: "Instagram", domains: ["instagram.com"]),
            Target(id: "mail", name: "Mail", domains: ["mail.example"]),
            Target(id: "pornapp", name: "Porn app"),
        ],
        categories: [
            Category(id: "social", name: "Social", targets: ["instagram"]),
            Category(id: "video", name: "Video", targets: ["youtube"]),
            Category(id: "work", name: "Work", targets: ["mail"]),
            Category(id: "adult", name: "Adult", targets: ["pornapp"], domains: ["badsite.com"], hard: true),
        ]
    )
    lazy var index = CatalogIndex(catalog)

    let config = BlockConfig(
        baseProfileId: "base",
        profiles: [
            Profile(id: "base", name: "Base", rules: [Rule(.block, .category("social")), Rule(.block, .category("video"))]),
            Profile(id: "focus", name: "Focus", rules: [Rule(.block, .category("work"))]),
            Profile(id: "evening", name: "Evening", rules: [Rule(.allow, .category("video")), Rule(.block, .target("mail"))]),
            Profile(id: "mixed", name: "Mixed", rules: [Rule(.block, .category("video")), Rule(.allow, .target("youtube"))]),
        ]
    )

    let now: Millis = 1_000_000
    let yt = Subject.app(targetId: "youtube")
    let ig = Subject.app(targetId: "instagram")
    let mail = Subject.app(targetId: "mail")

    func policy(_ state: BlockState = BlockState(), _ cfg: BlockConfig? = nil) -> Policy {
        Policy(index: index, config: cfg ?? config, state: state)
    }

    func testUnknownAppsAndDomainsAreAllowed() {
        XCTAssertEqual(policy().decide(.app(targetId: "calculator"), now: now), .allowed)
        XCTAssertEqual(policy().decide(.domain("wikipedia.org"), now: now), .allowed)
    }

    func testBaseProfileBlocksItsCategories() {
        let d = policy().decide(yt, now: now)
        XCTAssertTrue(d.blocked)
        XCTAssertEqual(d.layer, .base)
        XCTAssertFalse(policy().isBlocked(mail, now: now))
    }

    func testDomainsMatchBySuffixCaseInsensitive() {
        XCTAssertTrue(policy().isBlocked(.domain("M.YouTube.com."), now: now))
        XCTAssertTrue(policy().isBlocked(.domain("r3---sn-abc.googlevideo.com"), now: now))
        XCTAssertFalse(policy().isBlocked(.domain("notyoutube.com"), now: now))
    }

    func testGrantOverridesBaseForThatTargetUntilItExpires() throws {
        let state = try Actions.grant(BlockState(), index: index, targetId: "youtube", minutes: 10, now: now).get()
        let d = policy(state).decide(yt, now: now + 1)
        XCTAssertFalse(d.blocked)
        XCTAssertEqual(d.layer, .grant)
        XCTAssertEqual(d.until, now + 600_000)
        XCTAssertFalse(policy(state).isBlocked(.domain("youtube.com"), now: now + 1))
        XCTAssertTrue(policy(state).isBlocked(ig, now: now + 1))
        // An expired grant no longer counts, even before it is pruned.
        XCTAssertTrue(policy(state).isBlocked(yt, now: now + 600_000))
    }

    func testHardCategoriesCantBeGrantedOrOverridden() {
        if case .success = Actions.grant(BlockState(), index: index, targetId: "pornapp", minutes: 10, now: now) { XCTFail() }
        XCTAssertFalse(index.isGrantable("pornapp"))
        let forged = BlockState(grants: [Grant(targetId: "pornapp", startedAt: now, until: now + 1000)], basePaused: true)
        let d = policy(forged).decide(.app(targetId: "pornapp"), now: now)
        XCTAssertTrue(d.blocked)
        XCTAssertEqual(d.layer, .hard)
        XCTAssertTrue(policy(forged).isBlocked(.domain("www.badsite.com"), now: now))
    }

    func testGrantOptionsExcludeHardTargets() {
        XCTAssertEqual(Actions.grantOptions(index, allowed: nil).map(\.id), ["youtube", "instagram", "mail"])
        XCTAssertEqual(Actions.grantOptions(index, allowed: ["youtube", "pornapp"]).map(\.id), ["youtube"])
    }

    func testTimedProfileAddsBlocksAndEndsOnItsOwn() {
        let state = Actions.startProfile(BlockState(), profileId: "focus", minutes: 30, now: now)
        XCTAssertTrue(policy(state).isBlocked(mail, now: now + 1))
        XCTAssertEqual(policy(state).decide(mail, now: now + 1).layer, .profile)
        XCTAssertFalse(policy(state).isBlocked(mail, now: now + 30 * 60_000))
        XCTAssertEqual(state.nextExpiry(now), now + 30 * 60_000)
        XCTAssertTrue(Actions.prune(state, now: now + 30 * 60_000).activeProfiles.isEmpty)
    }

    func testProfileAllowOverridesBaseBlock() {
        let state = Actions.toggleProfile(BlockState(), config: config, profileId: "evening", now: now)
        XCTAssertFalse(policy(state).isBlocked(yt, now: now))
        XCTAssertTrue(policy(state).isBlocked(ig, now: now))
    }

    func testMostRecentlyStartedProfileWins() {
        var state = Actions.startProfile(BlockState(), profileId: "focus", minutes: 60, now: now)
        state = Actions.toggleProfile(state, config: config, profileId: "evening", now: now + 1)
        XCTAssertFalse(policy(state).isBlocked(yt, now: now + 2))
        state = Actions.startProfile(state, profileId: "mixed", minutes: 60, now: now + 3)
        XCTAssertFalse(policy(state).isBlocked(yt, now: now + 4)) // target rule beats category rule in "mixed"
    }

    func testBlockWinsOverAllowAtTheSameSpecificity() {
        var cfg = config
        cfg.profiles.append(Profile(id: "both", name: "Both", rules: [Rule(.allow, .category("video")), Rule(.block, .category("video"))]))
        let state = Actions.toggleProfile(BlockState(basePaused: true), config: cfg, profileId: "both", now: now)
        XCTAssertTrue(policy(state, cfg).isBlocked(yt, now: now))
    }

    func testTogglingAProfileFlipsIt() {
        let on = Actions.toggleProfile(BlockState(), config: config, profileId: "focus", now: now)
        XCTAssertTrue(Actions.isProfileOn(on, config: config, profileId: "focus", now: now))
        let off = Actions.toggleProfile(on, config: config, profileId: "focus", now: now)
        XCTAssertFalse(Actions.isProfileOn(off, config: config, profileId: "focus", now: now))
    }

    func testTogglingBasePausesItAndLockdownResumesIt() {
        let paused = Actions.toggleProfile(BlockState(), config: config, profileId: "base", now: now)
        XCTAssertTrue(paused.basePaused)
        XCTAssertFalse(policy(paused).isBlocked(yt, now: now))
        XCTAssertTrue(policy(Actions.lockdown(paused, endProfiles: false)).isBlocked(yt, now: now))
    }

    func testLockdownClearsGrantsAndOptionallyProfiles() throws {
        var state = try Actions.grant(BlockState(), index: index, targetId: "youtube", minutes: 10, now: now).get()
        state = Actions.startProfile(state, profileId: "focus", minutes: 30, now: now)
        let soft = Actions.lockdown(state, endProfiles: false)
        XCTAssertTrue(soft.grants.isEmpty)
        XCTAssertEqual(soft.activeProfiles.count, 1)
        XCTAssertTrue(Actions.lockdown(state, endProfiles: true).activeProfiles.isEmpty)
    }

    func testAHeldThingIsLetUpByItsOwnIdAndRestoreCastsItDown() {
        var state = Actions.grantHeld(BlockState(), id: "a1b2", minutes: 10, now: now)
        state = Actions.grantHeld(state, id: "a1b2", minutes: 5, now: now + 1000)
        XCTAssertEqual(state.grants, [Grant(targetId: "a1b2", startedAt: now + 1000, until: now + 1000 + 5 * 60_000)])
        XCTAssertTrue(Actions.prune(state, now: now + 6 * 60_000).grants.isEmpty)
        XCTAssertTrue(Actions.lockdown(state, endProfiles: true).grants.isEmpty)
    }

    func testRegrantingRestartsTheTimerInsteadOfStacking() throws {
        var state = try Actions.grant(BlockState(), index: index, targetId: "youtube", minutes: 10, now: now).get()
        state = try Actions.grant(state, index: index, targetId: "youtube", minutes: 5, now: now + 1000).get()
        XCTAssertEqual(state.grants.count, 1)
        XCTAssertEqual(state.grants.first?.until, now + 1000 + 5 * 60_000)
    }

    func testExtraCategoryDomainsAreMatched() {
        let withList = CatalogIndex(catalog, extraCategoryDomains: ["adult": ["huge-list-entry.net"]])
        XCTAssertTrue(Policy(index: withList, config: config, state: BlockState()).isBlocked(.domain("cdn.huge-list-entry.net"), now: now))
    }

    func testTargetDecisionIgnoresSharedDomains() throws {
        // fbcdn.net belongs to both; a granted Instagram must not read as blocked because Facebook is.
        let c = Catalog(
            targets: [
                Target(id: "instagram", name: "Instagram", domains: ["instagram.com", "fbcdn.net"]),
                Target(id: "facebook", name: "Facebook", domains: ["facebook.com", "fbcdn.net"]),
            ],
            categories: [Category(id: "social", name: "Social", targets: ["instagram", "facebook"])]
        )
        let i = CatalogIndex(c)
        let state = try Actions.grant(BlockState(), index: i, targetId: "instagram", minutes: 10, now: now).get()
        let p = Policy(index: i, config: config, state: state)
        XCTAssertEqual(p.decide(target: c.targets[0], now: now).layer, .grant)
        XCTAssertTrue(p.decide(target: c.targets[1], now: now).blocked)
    }

    func testConfigRoundTripsThroughJSON() throws {
        var cfg = config
        cfg.bindings = [
            TagBinding(tagId: "a1", name: "Desk", action: .grant(targets: ["youtube"], minutes: 10)),
            TagBinding(tagId: "b2", name: "Door", action: .lockdown(endProfiles: true)),
            TagBinding(tagId: "c3", name: "Focus", action: .startProfile(profileId: "focus", minutes: 45)),
            TagBinding(tagId: "d4", name: "Toggle", action: .toggleProfile(profileId: "evening")),
            TagBinding(tagId: "e5", name: "Any", action: .grant(targets: nil, minutes: 5)),
        ]
        let data = try JSONEncoder().encode(cfg)
        XCTAssertEqual(try JSONDecoder().decode(BlockConfig.self, from: data), cfg)
    }

    func testReadsAndroidStyleJSON() throws {
        let json = """
        {"baseProfileId":"base","profiles":[{"id":"base","name":"Base","rules":[{"effect":"Block","selector":{"type":"category","id":"social"}}]}],
         "bindings":[{"tagId":"unlock-10","name":"Unlock","action":{"type":"grant","targets":null,"minutes":10}},
                     {"tagId":"restore","name":"Restore","action":{"type":"lockdown","endProfiles":true}}]}
        """
        let cfg = try JSONDecoder().decode(BlockConfig.self, from: Data(json.utf8))
        XCTAssertEqual(cfg.binding("unlock-10")?.action, .grant(targets: nil, minutes: 10))
        XCTAssertEqual(cfg.profiles.first?.rules.first, Rule(.block, .category("social")))
    }

    func testBundledCatalogParsesIsConsistentAndMatchesAndroid() throws {
        let bundled = Catalog.bundled
        XCTAssertFalse(bundled.targets.isEmpty)
        let ids = Set(bundled.targets.map(\.id))
        XCTAssertEqual(ids.count, bundled.targets.count, "duplicate target ids")
        for c in bundled.categories { XCTAssertTrue(ids.isSuperset(of: c.targets), "\(c.id) names unknown targets") }
        for case .category(let id) in Defaults.config.profiles.flatMap(\.rules).map(\.selector) {
            XCTAssertTrue(bundled.categories.contains { $0.id == id })
        }
        // The copy in this package must be the same file as Android's.
        let here = URL(fileURLWithPath: #filePath)
        let root = here.deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        let android = root.appendingPathComponent("android/app/src/main/assets/catalog.json")
        let ios = root.appendingPathComponent("ios/GeryonCore/Sources/GeryonCore/catalog.json")
        XCTAssertEqual(try Data(contentsOf: android), try Data(contentsOf: ios), "ios catalog.json differs from Android's")
    }
}
