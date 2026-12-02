import XCTest
@testable import GeryonCore

final class PrayerFollowerTests: XCTestCase {
    let all = "lord jesus christ son of god have mercy on me a sinner"

    func testWholePrayerInOneBreath() {
        let f = PrayerFollower()
        XCTAssertEqual(f.onFinal(all), 12)
        XCTAssertTrue(f.complete)
    }

    func testFollowsAGrowingPartial() {
        let f = PrayerFollower()
        XCTAssertEqual(f.onPartial("lord"), 1)
        XCTAssertEqual(f.onPartial("lord jesus christ"), 3)
        // The recogniser may revise a partial; written words stay written.
        XCTAssertEqual(f.onPartial("lord jesus"), 3)
        XCTAssertEqual(f.onFinal("lord jesus christ"), 3)
    }

    func testCarriesOnAcrossPauses() {
        let f = PrayerFollower()
        f.onFinal("lord jesus christ")
        f.onFinal("the son of god")
        f.onFinal("have mercy on me")
        XCTAssertFalse(f.complete)
        f.onFinal("a sinner")
        XCTAssertTrue(f.complete)
    }

    func testPunctuationAndCapitalsFromTheRecogniserAreIgnored() {
        // iOS transcribes with capitals and punctuation.
        let f = PrayerFollower()
        f.onFinal("Lord Jesus Christ, Son of God, have mercy on me, a sinner.")
        XCTAssertTrue(f.complete)
    }

    func testPartialIsNotCountedTwice() {
        let f = PrayerFollower()
        f.onPartial("lord jesus")
        f.onPartial("lord jesus")
        XCTAssertEqual(f.onFinal("lord jesus"), 2)
    }

    func testSwallowedSmallWordsAreForgiven() {
        let f = PrayerFollower()
        f.onFinal("lord jesus christ son god have mercy sinner")
        XCTAssertTrue(f.complete)
    }

    func testOtherWordsHaveToBeSaid() {
        XCTAssertEqual(PrayerFollower().onFinal("lord jesus son of god have mercy on me a sinner"), 2)
    }

    func testOrderMatters() {
        let f = PrayerFollower()
        XCTAssertEqual(f.onFinal("sinner mercy god son christ jesus"), 0)
        XCTAssertEqual(f.onFinal("[unk] a me on"), 0)
        XCTAssertFalse(f.complete)
    }

    func testTheLastWordCannotBeSkipped() {
        let f = PrayerFollower()
        f.onFinal("lord jesus christ son of god have mercy on me a")
        XCTAssertFalse(f.complete)
    }
}

final class FormatTests: XCTestCase {
    func testRemainingTimeFormatsMinutesAndHours() {
        XCTAssertEqual(formatRemaining(-5_000), "0:00")
        XCTAssertEqual(formatRemaining(245_000), "4:05")
        XCTAssertEqual(formatRemaining(3_900_000), "1h 05m")
        XCTAssertEqual(formatMinutes(10), "10 min")
        XCTAssertEqual(formatMinutes(90), "1 h 30 min")
        XCTAssertEqual(formatMinutes(120), "2 h")
    }

    func testThePitPutsTheFirstTwelveOnTheRimAndTheRestDeeper() {
        XCTAssertEqual(pitSlots(0).count, 0)
        let slots = pitSlots(15)
        XCTAssertEqual(slots.count, 15)
        XCTAssertEqual(slots.filter { $0.radius == slots[0].radius }.count, 12)
        XCTAssertTrue(slots.dropFirst(12).allSatisfy { $0.radius < slots[0].radius })
        XCTAssertEqual(slots[0].angle, -.pi / 2, accuracy: 0.001)
    }

    func testTagURLs() {
        XCTAssertEqual(geryonTagId(URL(string: "geryon://tag/unlock-10")), "unlock-10")
        XCTAssertEqual(geryonTagId(geryonTagURL("restore")), "restore")
        XCTAssertNil(geryonTagId(URL(string: "https://tag/unlock-10")))
        XCTAssertNil(geryonTagId(URL(string: "geryon://other/unlock-10")))
        XCTAssertNil(geryonTagId(URL(string: "geryon://tag")))
    }
}

final class BlockStoreTests: XCTestCase {
    var dir: URL!
    var now: Millis = 1_800_000_000_000

    override func setUp() {
        dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    }

    override func tearDown() { try? FileManager.default.removeItem(at: dir) }

    func store() -> BlockStore { BlockStore(files: BlockFiles(dir: dir), clock: { [unowned self] in self.now }) }

    func testTagsDoWhatTheDefaultsSay() {
        let s = store()
        guard case let .pickGrant(_, _, options, minutes) = s.onTagScanned(Defaults.grantTagId) else { return XCTFail() }
        XCTAssertEqual(minutes, 10)
        XCTAssertEqual(options.count, 12)
        XCTAssertEqual(s.onTagScanned("nonsense"), .unbound(tagId: "nonsense"))

        _ = s.grant("youtube", minutes: 10)
        XCTAssertEqual(s.policy.decide(target: s.index.targets["youtube"]!, now: now).layer, .grant)
        guard case .applied = s.onTagScanned(Defaults.restoreTagId) else { return XCTFail() }
        XCTAssertTrue(s.state.grants.isEmpty)
    }

    func testStateIsSharedThroughTheFiles() {
        let a = store()
        _ = a.grant("reddit", minutes: 5)
        // What an extension would see.
        let b = BlockFiles(dir: dir).loadState(now: now)
        XCTAssertEqual(b.grants.map(\.targetId), ["reddit"])
        // And once it has run out, it is gone.
        XCTAssertTrue(BlockFiles(dir: dir).loadState(now: now + 5 * 60_000).grants.isEmpty)
    }

    func testHardTargetsCantBeGranted() {
        let s = store()
        if case .success = s.grant("nothing-here", minutes: 5) { XCTFail() }
    }
}
