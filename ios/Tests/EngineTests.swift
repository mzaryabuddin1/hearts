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

extension EngineTests {
  func testMoonTaps() {
    var sequence = MoonSequence()
    var time = 0.0
    func input(_ pattern: String) -> Int {
      pattern.filter { side in
        time += 0.2
        return sequence.tap(left: side == "L", now: time)
      }.count
    }
    XCTAssertEqual(input("LRRLLRLRRL"), 0)
    XCTAssertEqual(input("LRRLLL"), 0)
    time += 1
    XCTAssertEqual(input("RRRR"), 0)
    XCTAssertEqual(input("LRRLLLRRR"), 0)
    XCTAssertEqual(input("R"), 1)
    XCTAssertEqual(input("RLRLRLRLRL"), 0)
  }

  func testMoonHands() throws {
    for n in 3...6 {
      let deck = Card.deck(n)
      for seat in 0..<n {
        var end = Game(n)
        end.phase = .HAND_OVER
        for i in 0..<32 {
          end.handNumber = i
          let passing = i % 5 != 0
          var g = Game(n, passing: passing, mustBreak: false, previous: end, moonSeat: seat)
          XCTAssertNotEqual(g.dealId, end.dealId)
          XCTAssertEqual(g.passDirection, Game(n, passing: passing, previous: end).passDirection)
          XCTAssertEqual(g.scores, end.scores)
          XCTAssertFalse(g.heartsMustBreak)
          XCTAssertTrue(g.hands.allSatisfy { $0.count == deck.count / n })
          XCTAssertEqual(Set(g.hands.joined()), Set(deck))
          if g.phase == .PASSING {
            for j in 0..<n {
              let low = g.hands[j].sorted { $0.value < $1.value }.prefix(3)
              XCTAssertTrue(g.move(j, "PASS", j == seat ? Array(low) : g.botPass(j)))
            }
          }
          XCTAssertEqual(Set(g.hands.joined()), Set(deck))
          XCTAssertTrue(g.hands[seat].contains { $0.code == "AC" })
          while g.turn != seat {
            guard g.move(g.turn, "PLAY", [g.botPlay()]) else { return XCTFail("Blocked turn") }
          }
          if g.canClaim {
            XCTAssertTrue(g.move(seat, "CLAIM", []))
            XCTAssertEqual(g.lastHandResult?.moonShooter, seat)
          }
        }
      }
    }
  }

  @MainActor func testRequestForCurrentDealOnly() {
    let session = Session()
    session.passing = false
    session.deal()
    let first = session.game!.dealId!
    session.requestMoon(0, dealId: "wrong")
    XCTAssertNil(session.moonSeat)
    session.requestMoon(1, dealId: first)
    XCTAssertNil(session.moonSeat)
    session.requestMoon(0, dealId: first)
    XCTAssertEqual(session.moonSeat, 0)
    session.game?.phase = .HAND_OVER
    session.deal(next: true)
    XCTAssertNil(session.moonSeat)
    XCTAssertTrue(session.game!.hands[0].contains { $0.code == "AC" })
    session.requestMoon(0, dealId: first)
    XCTAssertNil(session.moonSeat)
    session.requestMoon(0, dealId: session.game!.dealId!)
    session.deal()
    XCTAssertNil(session.moonSeat)
    session.reset()
  }
}

extension EngineTests {
  func testStickerProtocol() throws {
    let names = [
      "gg", "facepalm", "mic", "popcorn", "oops", "burn", "sneaky", "rip", "dance", "cheers",
      "boom", "nope",
    ]
    XCTAssertEqual(Sticker.all.map(\.id), names.map { "gif:" + $0 })
    XCTAssertTrue(names.allSatisfy { StickerMedia.valid("gif:" + $0) })
    XCTAssertTrue(StickerMedia.valid("😂"))
    XCTAssertFalse(StickerMedia.valid("gif:unknown"))
    XCTAssertFalse(StickerMedia.valid("img:bad"))
    XCTAssertFalse(StickerMedia.valid("img:" + String(repeating: "A", count: 1_200_004)))
    let bytes = try XCTUnwrap(
      Data(base64Encoded: "R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=="))
    let code = "img:" + bytes.base64EncodedString()
    XCTAssertEqual(StickerMedia.data(code), bytes)
    XCTAssertNotNil(StickerMedia.image(bytes, animate: true))
    XCTAssertEqual(StickerMedia.duration(code), 6)
    XCTAssertEqual(StickerMedia.duration("gif:gg"), 3.2)
  }
}
