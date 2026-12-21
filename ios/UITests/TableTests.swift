import XCTest

final class TableTests: XCTestCase {
  @MainActor func testOffline() throws {
    let app = XCUIApplication()
    app.launch()
    XCTAssertTrue(app.images["Hearts logo"].waitForExistence(timeout: 4))
    screenshot("Home")
    app.buttons["Play offline vs bots"].tap()
    XCTAssertTrue(app.staticTexts["Pass left"].waitForExistence(timeout: 4))
    screenshot("Pass")
    let cards = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'hand-'"))
    XCTAssertEqual(cards.count, 13)
    for i in 0..<3 {
      let card = cards.element(boundBy: i)
      card.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.3)).tap()
    }
    app.buttons["Pass cards · 3/3"].tap()
    XCTAssertTrue(app.buttons["React"].waitForExistence(timeout: 4))
    sleep(3)
    screenshot("Table")
    let legal = cards.matching(NSPredicate(format: "enabled == true")).firstMatch
    XCTAssertTrue(legal.waitForExistence(timeout: 5))
    legal.coordinate(withNormalizedOffset: CGVector(dx: 0.22, dy: 0.4)).tap()
    XCTAssertEqual(cards.count, 12)
    app.buttons["New game"].tap()
    app.buttons["6"].tap()
    app.buttons["Deal a new game"].tap()
    XCTAssertTrue(app.staticTexts["Pass left"].waitForExistence(timeout: 4))
    XCTAssertEqual(cards.count, 8)
  }
  func screenshot(_ name: String) {
    let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    a.name = name
    a.lifetime = .keepAlways
    add(a)
  }
}
