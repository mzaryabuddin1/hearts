import XCTest

final class TableTests: XCTestCase {
  @MainActor func testOffline() throws {
    let app = XCUIApplication()
    app.launch()
    XCTAssertTrue(app.images["Hearts logo"].waitForExistence(timeout: 4))
    screenshot("Home")
    app.buttons["Play offline vs bots"].tap()
    XCTAssertTrue(app.staticTexts["Pass 3 cards left"].waitForExistence(timeout: 4))
    XCTAssertTrue(app.staticTexts["Round 1"].exists)
    sleep(1)
    screenshot("Pass")
    let cards = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'hand-'"))
    XCTAssertEqual(cards.count, 13)
    for i in 0..<3 {
      let card = cards.element(boundBy: i)
      card.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.3)).tap()
    }
    app.buttons["pass-cards"].tap()
    XCTAssertTrue(app.buttons["React"].waitForExistence(timeout: 4))
    sleep(3)
    screenshot("Table")
    app.buttons["React"].tap()
    app.segmentedControls.buttons.matching(NSPredicate(format: "label CONTAINS 'Mine'")).firstMatch
      .tap()
    XCTAssertTrue(app.buttons["Add"].waitForExistence(timeout: 3))
    app.segmentedControls.buttons.matching(NSPredicate(format: "label CONTAINS 'GIFs'")).firstMatch
      .tap()
    let sticker = app.buttons["GG!"]
    XCTAssertTrue(sticker.waitForExistence(timeout: 3))
    screenshot("Reactions")
    sticker.tap()
    XCTAssertTrue(app.staticTexts["GG!"].waitForExistence(timeout: 3))
    let legal = cards.matching(NSPredicate(format: "enabled == true")).firstMatch
    XCTAssertTrue(legal.waitForExistence(timeout: 5))
    legal.coordinate(withNormalizedOffset: CGVector(dx: 0.22, dy: 0.4)).tap()
    XCTAssertEqual(cards.count, 12)
    let turn = app.staticTexts["Your turn"]
    XCTAssertTrue(turn.waitForExistence(timeout: 8))
    legal.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.3)).tap()
    XCTAssertEqual(cards.count, 11)
    XCTAssertTrue(turn.waitForExistence(timeout: 8))
    sleep(1)
    screenshot("Played")
    app.buttons["Last trick"].tap()
    XCTAssertTrue(app.staticTexts["Last trick"].waitForExistence(timeout: 3))
    app.buttons["Done"].tap()
    XCTAssertTrue(app.staticTexts["Last trick"].waitForNonExistence(timeout: 3))
    XCTAssertTrue(app.buttons["New game"].waitForExistence(timeout: 3))
    app.buttons["New game"].tap()
    XCTAssertTrue(app.buttons["6"].waitForExistence(timeout: 4))
    app.buttons["6"].tap()
    app.buttons["Deal a new game"].tap()
    XCTAssertTrue(app.staticTexts["Pass 3 cards left"].waitForExistence(timeout: 4))
    XCTAssertEqual(cards.count, 8)
    sleep(1)
    for i in 0..<3 {
      cards.element(boundBy: i).coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.3)).tap()
    }
    app.buttons["pass-cards"].tap()
    XCTAssertTrue(app.buttons["React"].waitForExistence(timeout: 4))
    sleep(3)
    screenshot("Six")
  }
  func screenshot(_ name: String) {
    let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    a.name = name
    a.lifetime = .keepAlways
    add(a)
  }
}
