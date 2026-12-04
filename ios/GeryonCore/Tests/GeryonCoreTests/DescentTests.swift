import XCTest
@testable import GeryonCore

/// Android's CirclesTest, and where the iPhone puts what it holds.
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

    func testWhatIsHeldIsSpreadDownTheCirclesInOrder() {
        XCTAssertEqual(Descent.placement(count: 0), [])
        // One alone is held half way down.
        XCTAssertEqual(Descent.placement(count: 1), [.wrath])
        XCTAssertEqual(Descent.placement(count: 2), [.gluttony, .violence])
        XCTAssertEqual(Descent.placement(count: 8), [.limbo, .lust, .gluttony, .greed, .wrath, .heresy, .violence, .fraud])
        for n in 1...30 {
            let placed = Descent.placement(count: n)
            XCTAssertEqual(placed.count, n)
            // Never in the wood, never on the ice, and never higher than what comes before it.
            XCTAssertTrue(placed.allSatisfy { $0 >= .limbo && $0 <= .fraud }, "\(n)")
            XCTAssertEqual(placed, placed.sorted(), "\(n)")
        }
    }
}
