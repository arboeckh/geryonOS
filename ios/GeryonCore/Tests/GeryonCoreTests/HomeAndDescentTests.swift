import XCTest
@testable import GeryonCore

/// Android's CirclesTest, TiersTest and PagingTest.
final class CirclesTests: XCTestCase {
    private func target(_ id: String) -> Target { Target(id: id, name: id) }

    func testTheWorseAnAppIsTheFurtherDownItIsHeld() {
        XCTAssertEqual(circleOf(target("linkedin")), .limbo)
        XCTAssertEqual(circleOf(target("youtube")), .gluttony)
        XCTAssertEqual(circleOf(target("tiktok")), .fraud)
        XCTAssertLessThan(circleOf(target("linkedin")), circleOf(target("reddit")))
        XCTAssertLessThan(circleOf(target("reddit")), circleOf(target("instagram")))
    }

    func testNothingIsHeldInTheWoodAndWhatHasNoPlaceIsHeldDeep() {
        XCTAssertEqual(circleOf(target("something-new")), unplaced)
        XCTAssertGreaterThanOrEqual(unplaced, .fraud)
        for id in ["youtube", "instagram", "facebook", "threads", "tiktok", "x", "reddit", "snapchat", "linkedin", "pinterest", "twitch", "netflix"] {
            XCTAssertNotEqual(circleOf(target(id)), .wood, id)
        }
        // Every app in the catalogue has a place.
        for t in Catalog.bundled.targets { XCTAssertNotEqual(circleOf(t), .wood, t.id) }
    }

    func testTheWheelStartsInTheWoodAndStopsOnTheIce() {
        XCTAssertEqual(Descent.depth(-40), 0)
        XCTAssertEqual(Descent.depth(Descent.turnPerCircle), 1)
        XCTAssertEqual(Descent.depth(100_000), 9)
        XCTAssertEqual(Descent.nearest(0), .wood)
        XCTAssertEqual(Descent.nearest(Descent.maxTurn), .treachery)
    }

    func testLetGoTheWheelComesToRestOnTheNearestCircle() {
        let one = Descent.turnPerCircle
        XCTAssertEqual(Descent.nearest(one * 0.49), .wood)
        XCTAssertEqual(Descent.nearest(one * 0.51), .limbo)
        XCTAssertEqual(Descent.restingTurn(one * 3.2), one * 3)
        XCTAssertEqual(Descent.restingTurn(one * 3.6), one * 4)
    }

    func testTheCircleYouStandOnFillsThePlate() {
        XCTAssertEqual(Descent.scale(4, 4), 1, accuracy: 1e-9)
        XCTAssertEqual(Descent.scale(5, 4), Descent.shrink, accuracy: 1e-9)
        XCTAssertGreaterThan(Descent.scale(3, 4), 1)
    }

    func testOnlyTheCircleYouHaveComeToIsWithinReach() {
        XCTAssertTrue(Descent.withinReach(3, 3))
        XCTAssertTrue(Descent.withinReach(3, 3.1))
        XCTAssertFalse(Descent.withinReach(3, 2.5))
        XCTAssertFalse(Descent.withinReach(4, 3))
        XCTAssertFalse(Descent.withinReach(0, 0))
    }
}

final class TiersTests: XCTestCase {
    func testTheFirstTierStartsAsTheBasicsAndMessengersWithoutErrands() {
        let first = startingFirstTier(basics: ["phone", "camera", "mail"], messengers: ["whatsapp"], errands: ["mail", "safari", "store"])
        XCTAssertEqual(first, ["phone", "camera", "whatsapp"])
    }

    func testEverythingNotInTheFirstTierIsInTheSecondInOrder() {
        let (first, second) = splitTiers(["a", "b", "c", "d"], first: ["c", "a", "gone"]) { $0 }
        XCTAssertEqual(first, ["a", "c"])
        XCTAssertEqual(second, ["b", "d"])
    }

    func testSearchFindsByNameBestMatchesFirst() {
        let names = ["Calculator", "Camera", "Google Calendar", "Maps", "Webcam viewer"]
        func search(_ q: String) -> [String] { searchByName(names, q) { $0 } }
        XCTAssertEqual(search("  "), names)
        // Begins with it, then a word that begins with it, then merely contains it.
        XCTAssertEqual(search("ca"), ["Calculator", "Camera", "Google Calendar", "Webcam viewer"])
        XCTAssertEqual(search("CAM"), ["Camera", "Webcam viewer"])
        XCTAssertEqual(search("maps "), ["Maps"])
        XCTAssertEqual(search("zzz"), [])
    }

    func testAFlickGoesOnTheWayItWasThrown() {
        XCTAssertEqual(pageAfter(1.1, velocity: 900, flick: 400), 2)
        XCTAssertEqual(pageAfter(0.9, velocity: -900, flick: 400), 0)
    }

    func testASlowReleaseFallsToTheNearerPage() {
        XCTAssertEqual(pageAfter(1.4, velocity: 100, flick: 400), 1)
        XCTAssertEqual(pageAfter(1.6, velocity: -100, flick: 400), 2)
    }
}
