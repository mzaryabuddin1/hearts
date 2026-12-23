import Foundation

enum Suit: String, Codable, CaseIterable {
  case CLUBS, DIAMONDS, SPADES, HEARTS
  var glyph: String {
    switch self {
    case .CLUBS: "♣︎"
    case .DIAMONDS: "♦︎"
    case .SPADES: "♠︎"
    case .HEARTS: "♥︎"
    }
  }
}
enum Rank: String, Codable, CaseIterable {
  case TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, NINE, TEN, JACK, QUEEN, KING, ACE
  var value: Int { Self.allCases.firstIndex(of: self)! + 2 }
  var label: String { value < 11 ? String(value) : String(rawValue.prefix(1)) }
}
struct Card: Codable, Hashable {
  let rank: Rank
  let suit: Suit
  var value: Int { rank.value }
  var code: String { rank.label + suit.rawValue.prefix(1) }
  var points: Int { suit == .HEARTS ? 1 : code == "QS" ? 13 : 0 }
  static func deck(_ n: Int) -> [Card] {
    let removed = [3: ["2D"], 5: ["2C", "2D"], 6: ["2C", "2D", "3C", "3D"]][n] ?? []
    return Suit.allCases.flatMap { s in Rank.allCases.map { Card(rank: $0, suit: s) } }.filter {
      !removed.contains($0.code)
    }
  }
}
struct Play: Codable {
  let player: Int
  let card: Card
}
struct Trick: Codable {
  var leader: Int
  var plays: [Play] = []
  var playerCount: Int
  var lead: Suit? { plays.first?.card.suit }
  var best: Play? { plays.filter { $0.card.suit == lead }.max { $0.card.value < $1.card.value } }
}
struct Claim: Codable {
  let seat: Int
  let cards: [Card]
  let points: Int
  let hands: [[Card]]
}
struct HandResult: Codable {
  let rawPoints: [Int]
  let scoredPoints: [Int]
  let moonShooter: Int?
  // Kotlin's non-default nullable property requires an explicit null.
  enum CodingKeys: String, CodingKey { case rawPoints, scoredPoints, moonShooter }
  func encode(to encoder: Encoder) throws {
    var c = encoder.container(keyedBy: CodingKeys.self)
    try c.encode(rawPoints, forKey: .rawPoints)
    try c.encode(scoredPoints, forKey: .scoredPoints)
    try c.encode(moonShooter, forKey: .moonShooter)
  }
  init(_ raw: [Int], scores: [Int], roll: Double = Double.random(in: 0..<1)) {
    rawPoints = raw
    moonShooter = raw.firstIndex(of: 26)
    if let i = moonShooter {
      let reduce = scores[i] >= 40 && roll < 0.7
      scoredPoints = raw.indices.map { reduce ? ($0 == i ? -26 : 0) : ($0 == i ? 0 : 26) }
    } else {
      scoredPoints = raw
    }
  }
}
enum Phase: String, Codable { case PASSING, PLAYING, HAND_OVER, GAME_OVER }
enum Direction: String, Codable { case LEFT, RIGHT, ACROSS, HOLD }
struct Game: Codable {
  var hands: [[Card]]
  var scores: [Int]
  var dealId: String?
  var handNumber: Int
  var passDirection: Direction
  var phase: Phase = .PASSING
  var passes: [Int: [Card]] = [:]
  var received: [[Card]]
  var currentTrick: Trick
  var lastTrick: Trick?
  var taken: [[Card]]
  var heartsBroken = false
  var tricksPlayed = 0
  var lastHandResult: HandResult?
  var passingEnabled: Bool
  var heartsMustBreak: Bool
  var claim: Claim?
  var n: Int { hands.count }
  var turn: Int { (currentTrick.leader + currentTrick.plays.count) % n }
  var points: [Int] { taken.map { $0.reduce(0) { $0 + $1.points } } }
  var finished: Bool { phase == .HAND_OVER || phase == .GAME_OVER }

  init(
    _ n: Int, passing: Bool = true, mustBreak: Bool = true, previous: Game? = nil,
    moonSeat: Int? = nil
  ) {
    dealId = UUID().uuidString
    passingEnabled = passing
    heartsMustBreak = mustBreak
    scores = previous?.scores ?? Array(repeating: 0, count: n)
    lastHandResult = previous?.lastHandResult
    handNumber = (previous?.handNumber ?? -1) + 1
    let cycle: [Direction] = n == 4 ? [.LEFT, .RIGHT, .ACROSS, .HOLD] : [.LEFT, .RIGHT, .HOLD]
    passDirection = passing ? cycle[handNumber % cycle.count] : .HOLD
    let deck = Card.deck(n)
    let size = deck.count / n
    if let seat = moonSeat, previous?.phase == .HAND_OVER, (0..<n).contains(seat) {
      hands = Self.moonHands(deck, n, seat, passDirection)
    } else {
      let order = deck.shuffled()
      hands = (0..<n).map { i in
        let cards = Set(order[(i * size)..<((i + 1) * size)])
        return deck.filter(cards.contains)
      }
    }
    received = Array(repeating: [], count: n)
    taken = received
    currentTrick = Trick(leader: 0, playerCount: n)
    if passDirection == .HOLD { start() }
  }

  /// Construct the starting hands only. Passing, legal plays and claims stay unchanged.
  private static func moonHands(_ deck: [Card], _ n: Int, _ seat: Int, _ direction: Direction)
    -> [[Card]]
  {
    let size = deck.count / n
    var hands = Array(repeating: [Card](), count: n)
    var pool = deck
    var suits: [Suit] = [.CLUBS, .HEARTS]
    if Int.random(in: 0..<4) != 0 { suits.append(.SPADES) }
    if suits.count == 2 || Bool.random() { suits.append(.DIAMONDS) }
    func high(_ suit: Suit) {
      hands[seat].append(pool.remove(at: pool.lastIndex { $0.suit == suit }!))
    }
    high(.CLUBS)
    for _ in 0..<3 { high(.HEARTS) }
    let strong = size - (Int.random(in: 0..<4) == 0 ? 1 : 0)
    while hands[seat].count < strong {
      let available = suits.filter { s in pool.contains { $0.suit == s && $0 != deck[0] } }
      high(available.randomElement()!)
    }
    pool.shuffle()
    if hands[seat].count < size { hands[seat].append(pool.removeLast()) }
    if direction != .HOLD {
      let offset = direction == .LEFT ? 1 : direction == .RIGHT ? n - 1 : n / 2
      let from = (seat + n - offset) % n
      let gifts = hands[seat].filter {
        $0.value >= 12 && ($0.suit == .SPADES || $0.suit == .HEARTS)
      }.shuffled().prefix(3)
      hands[from] = Array(gifts)
      hands[seat].removeAll(where: gifts.contains)
      let low = pool.filter { $0.value <= 8 }.prefix(3)
      hands[seat] += low
      pool.removeAll(where: low.contains)
      var spades = gifts.filter { $0.suit == .SPADES }.count
      for c in pool where hands[from].count < size {
        if c.suit == .SPADES {
          if c.value >= 12 || spades >= 4 { continue }
          spades += 1
        }
        hands[from].append(c)
      }
      pool.removeAll(where: hands[from].contains)
    }
    for i in hands.indices {
      while hands[i].count < size { hands[i].append(pool.removeLast()) }
      hands[i] = deck.filter(hands[i].contains)
    }
    return hands
  }

  mutating func start() {
    phase = .PLAYING
    passes = [:]
    let opener = Card.deck(n)[0]
    currentTrick.leader = hands.firstIndex { $0.contains(opener) }!
  }

  func options(_ seat: Int) -> [Card] {
    guard phase == .PLAYING, !currentTrick.plays.contains(where: { $0.player == seat }) else {
      return []
    }
    let hand = hands[seat]
    if let lead = currentTrick.lead {
      let follow = hand.filter { $0.suit == lead }
      if !follow.isEmpty { return follow }
      let safe = hand.filter { $0.points == 0 }
      return tricksPlayed == 0 && !safe.isEmpty ? safe : hand
    }
    guard turn == seat else { return [] }
    if tricksPlayed == 0 { return [Card.deck(n)[0]] }
    let other = hand.filter { $0.suit != .HEARTS }
    return heartsBroken || !heartsMustBreak || other.isEmpty ? hand : other
  }

  var canClaim: Bool {
    let hand = hands[turn]
    guard phase == .PLAYING, hand.count >= 2 else { return false }
    let others = hands.indices.filter { $0 != turn }.flatMap { hands[$0] }
    func dominant(_ cards: [Card]) -> Bool {
      cards.allSatisfy { c in !others.contains { $0.suit == c.suit && $0.value > c.value } }
    }
    guard let best = currentTrick.best else { return dominant(hand) }
    let remaining = (1..<(n - currentTrick.plays.count)).flatMap { hands[(turn + $0) % n] }
    return options(turn).allSatisfy { c in
      c.suit == best.card.suit && c.value > best.card.value
        && !remaining.contains { $0.suit == c.suit && $0.value > c.value }
        && dominant(hand.filter { $0 != c })
    }
  }

  // Validate remote moves using the same rules as local taps.
  mutating func move(_ seat: Int, _ kind: String, _ cards: [Card]) -> Bool {
    guard hands.indices.contains(seat) else { return false }
    if kind == "PASS" {
      guard phase == .PASSING, passes[seat] == nil, cards.count == 3, Set(cards).count == 3,
        Set(cards).isSubset(of: hands[seat])
      else { return false }
      passes[seat] = cards
      if passes.count == n {
        let offset = passDirection == .LEFT ? 1 : passDirection == .RIGHT ? n - 1 : n / 2
        let deck = Card.deck(n)
        for i in hands.indices {
          let incoming = passes[(i + n - offset) % n]!
          received[i] = deck.filter(incoming.contains)
          let keep = Set(hands[i]).subtracting(passes[i]!).union(incoming)
          hands[i] = deck.filter(keep.contains)
        }
        start()
      }
      return true
    }
    guard phase == .PLAYING, turn == seat else { return false }
    if kind == "CLAIM", canClaim {
      let rest = hands.flatMap { $0 } + currentTrick.plays.map(\.card)
      claim = Claim(
        seat: seat, cards: hands[seat], points: rest.reduce(0) { $0 + $1.points }, hands: hands)
      taken[seat] += rest
      hands = Array(repeating: [], count: n)
      heartsBroken = true
      tricksPlayed = Card.deck(n).count / n
      currentTrick = Trick(leader: seat, playerCount: n)
      finish()
      return true
    }
    guard kind == "PLAY", cards.count == 1, let c = cards.first, options(seat).contains(c) else {
      return false
    }
    hands[seat].removeAll { $0 == c }
    heartsBroken = heartsBroken || c.suit == .HEARTS
    currentTrick.plays.append(Play(player: seat, card: c))
    if currentTrick.plays.count == n {
      let winner = currentTrick.best!.player
      taken[winner] += currentTrick.plays.map(\.card)
      tricksPlayed += 1
      lastTrick = currentTrick
      currentTrick = Trick(leader: winner, playerCount: n)
      if points.reduce(0, +) == 26 { finish() }
    }
    return true
  }
  mutating func finish() {
    let result = HandResult(points, scores: scores)
    lastHandResult = result
    scores = zip(scores, result.scoredPoints).map(+)
    phase = scores.contains { $0 >= 100 } ? .GAME_OVER : .HAND_OVER
  }

  func botPass(_ i: Int) -> [Card] {
    let hand = hands[i]
    let long = hand.filter { $0.suit == .SPADES }.count >= 5
    func danger(_ c: Card) -> Int {
      if c.code == "QS" { return long ? 0 : 100 }
      if c.suit == .SPADES, c.value > 12 { return c.value + (long ? 0 : 50) }
      if c.suit == .HEARTS { return c.value * 2 }
      return c.value + (hand.filter { $0.suit == c.suit }.count <= 2 ? 6 : 0)
    }
    return Array(hand.sorted { danger($0) > danger($1) }.prefix(3))
  }
  func botPlay() -> Card {
    let legal = options(turn)
    let queenOut = !(hands[turn] + taken.flatMap { $0 } + currentTrick.plays.map(\.card)).contains {
      $0.code == "QS"
    }
    func exposed(_ c: Card) -> Bool { queenOut && c.suit == .SPADES && c.value > 12 }
    func lower(_ a: Card, _ b: Card) -> Bool { a.value < b.value }
    guard let best = currentTrick.best?.card else {
      return legal.filter { $0.code != "QS" && !exposed($0) }.min(by: lower) ?? legal.min(
        by: lower)!
    }
    if legal.first?.suit == best.suit {
      if let duck = legal.filter({ $0.value < best.value }).max(by: lower) { return duck }
      let safe = legal.filter { $0.code != "QS" }
      return (currentTrick.plays.count == n - 1 ? safe.max(by: lower) : safe.min(by: lower))
        ?? legal[0]
    }
    func danger(_ c: Card) -> Int { c.value * 2 + (c.suit == .HEARTS ? 5 : 0) }
    return legal.first { $0.code == "QS" } ?? legal.filter(exposed).max(by: lower) ?? legal.max {
      danger($0) < danger($1)
    }!
  }
}
