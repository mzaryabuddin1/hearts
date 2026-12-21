import XCTest

@testable import Hearts

final class EngineTests: XCTestCase {
  func testGames() throws {
    for n in 3...6 {
      for passing in [true, false] {
        for mustBreak in [true, false] {
          var game = Game(n, passing: passing, mustBreak: mustBreak)
          for _ in 0..<30 {
            let deck = Card.deck(n)
            XCTAssertEqual(Set(game.hands.joined()), Set(deck))
            if game.phase == .PASSING {
              XCTAssertFalse(game.move(0, "PASS", Array(repeating: game.hands[0][0], count: 3)))
              for i in 0..<n { XCTAssertTrue(game.move(i, "PASS", game.botPass(i))) }
              XCTAssertTrue(game.received.allSatisfy { $0.count == 3 })
            }
            XCTAssertEqual(game.options(game.turn), [deck[0]])
            XCTAssertFalse(game.move((game.turn + 1) % n, "PLAY", [deck[0]]))
            for _ in deck where !game.finished {
              let i = game.turn
              if game.canClaim {
                XCTAssertTrue(game.move(i, "CLAIM", []))
              } else {
                XCTAssertTrue(game.move(i, "PLAY", [game.botPlay()]))
              }
            }
            XCTAssertEqual(game.points.reduce(0, +), 26)
            XCTAssertEqual(Set(game.hands.joined()).union(game.taken.joined()), Set(deck))
            let json = String(decoding: try JSONEncoder().encode(game), as: UTF8.self)
            XCTAssertEqual(try Game.decode(json, count: n).scores, game.scores)
            if game.phase == .GAME_OVER { break }
            game = Game(n, passing: passing, mustBreak: mustBreak, previous: game)
          }
          XCTAssertEqual(game.phase, .GAME_OVER)
        }
      }
    }
  }
  func testMoon() {
    let raw = [26, 0, 0, 0]
    XCTAssertEqual(
      HandResult(raw, scores: [40, 0, 0, 0], roll: 0.69).scoredPoints, [-26, 0, 0, 0])
    for score in [39, 40] {
      XCTAssertEqual(
        HandResult(raw, scores: [score, 0, 0, 0], roll: score == 39 ? 0 : 0.7).scoredPoints,
        [0, 26, 26, 26])
    }
  }
  func testKotlinDefaults() throws {
    let json =
      #"{"hands":[[{"rank":"TWO","suit":"CLUBS"}],[],[],[]],"scores":[0,0,0,0],"handNumber":0,"passDirection":"HOLD","phase":"PLAYING","currentTrick":{"leader":0}}"#
    let g = try Game.decode(json, count: 4)
    XCTAssertEqual(g.options(0).first?.code, "2C")
    XCTAssertEqual(g.currentTrick.playerCount, 4)
    XCTAssertTrue(g.heartsMustBreak)
    XCTAssertEqual(g.points, [0, 0, 0, 0])
    XCTAssertEqual(normalized("hearts://join/ab23cd"), "AB23CD")
  }
  func testFollowAndBreak() {
    let deck = Card.deck(4)
    var g = Game(4, passing: false)
    g.hands[1] = deck.filter { ["QS", "AH", "5D"].contains($0.code) }
    g.currentTrick = Trick(leader: 0, plays: [Play(player: 0, card: deck[0])], playerCount: 4)
    XCTAssertEqual(g.options(1).map(\.code), ["5D"])
    g.tricksPlayed = 1
    g.currentTrick = Trick(leader: 1, playerCount: 4)
    XCTAssertEqual(g.options(1).map(\.code), ["5D", "QS"])
    g.heartsBroken = true
    XCTAssertEqual(g.options(1).count, 3)
  }
}
