import FirebaseAuth
import FirebaseCore
import FirebaseDatabase
import SwiftUI

let reactions = [
  "😂", "🤣", "😎", "😱", "😭", "😡", "🤔", "🤯", "🤪", "🤡", "💩", "🙈", "🤢", "😈", "👻", "💀", "👍", "👏", "🔥",
  "💔", "🍑", "🌚", "🌝", "🎉", "🙏",
]
let alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
func normalized(_ input: String) -> String {
  String(
    (input.split(separator: "/").last.map(String.init) ?? input).uppercased().filter {
      alphabet.contains($0)
    }.prefix(6))
}

extension Game {
  // Kotlin serialization omits properties equal to their defaults.
  static func decode(_ string: String, count: Int) throws -> Game {
    let invalid = RoomError("Invalid table data.")
    guard (3...6).contains(count),
      var json = try JSONSerialization.jsonObject(with: Data(string.utf8)) as? [String: Any]
    else { throw invalid }
    let empty = Array(repeating: [Int](), count: count)
    let defaults: [String: Any] = [
      "passes": [String: Int](), "received": empty, "taken": empty, "heartsBroken": false,
      "tricksPlayed": 0, "passingEnabled": true, "heartsMustBreak": true,
    ]
    json.merge(defaults) { value, _ in value }
    for key in ["currentTrick", "lastTrick"] {
      if var trick = json[key] as? [String: Any] {
        trick["playerCount"] = trick["playerCount"] ?? 4
        trick["plays"] = trick["plays"] ?? []
        json[key] = trick
      }
    }
    if var c = json["claim"] as? [String: Any] {
      c["hands"] = c["hands"] ?? []
      json["claim"] = c
    }
    let g = try JSONDecoder().decode(Game.self, from: JSONSerialization.data(withJSONObject: json))
    guard g.n == count, g.scores.count == count, g.received.count == count, g.taken.count == count,
      g.hands.indices.contains(g.currentTrick.leader), g.currentTrick.plays.count < count,
      g.lastHandResult.map({ $0.scoredPoints.count == count }) ?? true
    else { throw invalid }
    return g
  }
}

struct RoomError: LocalizedError {
  let errorDescription: String?
  init(_ message: String) { errorDescription = message }
}
struct Member: Codable {
  let uid: String
  let name: String
}

@MainActor final class Session: ObservableObject {
  @Published var game: Game?
  @Published var friends = false
  @Published var code = ""
  @Published var fromInvite = false
  @Published var message: String?
  @Published var busy = false
  @Published var members: [Int: Member] = [:]
  @Published var room: DatabaseReference?
  @Published var passing = true
  @Published var mustBreak = UserDefaults.standard.object(forKey: "break") as? Bool ?? true
  @Published var fill = false
  @Published var order = [0, -1, -1, -1]
  @Published var selected = Set<Card>()
  @Published var queued: Card?
  @Published var reveal = false
  @Published var deadline = Date()
  private(set) var reactionIDs = [Int: UUID]()
  private var lastReaction = Date.distantPast
  @Published var emoji = [Int: String]()
  @Published var waiting = false
  let configured: Bool
  var seat = 0
  var me: Int { order.firstIndex(of: seat) ?? 0 }
  var host: Bool { seat == 0 }
  var uid = ""
  var roomSize: Int { max(members.count, fill ? 4 : 0) }
  var invite: String {
    "Join my Hearts game · \(code)\nhttps://\(FirebaseApp.app()?.options.projectID ?? "").web.app/join/\(code)\nhearts://join/\(code)"
  }
  private var task: Task<Void, Never>?
  private(set) var moonSeat: Int?
  private var lastState = ""
  private var seen = Set<String>()
  private var listening = false
  init() {
    configured = Bundle.main.url(forResource: "GoogleService-Info", withExtension: "plist") != nil
    if configured { FirebaseApp.configure() }
  }
  func name(_ i: Int) -> String {
    guard order.indices.contains(i) else { return "Player" }
    if i == me { return "You" }
    if room == nil {
      return
        (order.count == 4
        ? ["You", "West", "North", "East"] : ["You", "Ava", "Ben", "Cleo", "Dev", "Eli"])[i]
    }
    if order[i] < 0 { return "Bot \(order[...i].filter{$0<0}.count)" }
    return members[order[i]]?.name ?? "Player"
  }
  var settings: [String: Bool] { ["passing": passing, "fillBots": fill, "heartsBreak": mustBreak] }
  func saveSettings() {
    if host { room?.child("settings").setValue(settings, withCompletionBlock: report) }
  }
  var report: @Sendable (Error?, DatabaseReference) -> Void {
    { [weak self] error, _ in
      if let error {
        Task { @MainActor in
          self?.message = error.localizedDescription
          self?.waiting = false
        }
      }
    }
  }

  func connect(create: Bool, name: String) async {
    guard configured, !busy else { return }
    busy = true
    defer { busy = false }
    do {
      if let user = Auth.auth().currentUser {
        uid = user.uid
      } else {
        uid = try await Auth.auth().signInAnonymously().user.uid
      }
      let root = Database.database().reference().child("rooms")
      let display = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(16))
      let member = ["name": display.isEmpty ? "Player" : display, "uid": uid]
      if create {
        passing = true
        fill = false
        for _ in 0..<20 {
          let key = String((0..<6).map { _ in alphabet.randomElement()! })
          let ref = root.child(key)
          let data: [String: Any] = [
            "hostUid": uid, "status": "lobby", "createdAt": ServerValue.timestamp(),
            "settings": settings, "seats": ["s0": member],
          ]
          if try await reserve(ref, data) {
            enter(ref, 0)
            return
          }
        }
        throw RoomError("Couldn’t reserve a room code.")
      }
      let key = normalized(code)
      guard key.count == 6 else { throw RoomError("Enter a six-character code.") }
      let ref = root.child(key)
      let snapshot = try await ref.getData()
      guard snapshot.exists() else { throw RoomError("Room not found.") }
      for i in 0..<6
      where snapshot.childSnapshot(forPath: "seats/s\(i)/uid").value as? String == uid {
        enter(ref, i)
        return
      }
      guard snapshot.childSnapshot(forPath: "status").value as? String == "lobby" else {
        throw RoomError("That game has started.")
      }
      for i in 1..<6 where !snapshot.hasChild("seats/s\(i)") {
        let spot = ref.child("seats/s\(i)")
        if try await reserve(spot, member) {
          enter(ref, i)
          return
        }
      }
      throw RoomError("That room is full.")
    } catch { message = error.localizedDescription }
  }
  private func reserve(_ ref: DatabaseReference, _ value: [String: Any]) async throws -> Bool {
    try await withCheckedThrowingContinuation { continuation in
      ref.runTransactionBlock(
        { data in
          guard data.value == nil || data.value is NSNull else { return TransactionResult.abort() }
          data.value = value
          return TransactionResult.success(withValue: data)
        },
        andCompletionBlock: { error, ok, _ in
          if let error {
            continuation.resume(throwing: error)
          } else {
            continuation.resume(returning: ok)
          }
        })
    }
  }
  private func enter(_ ref: DatabaseReference, _ index: Int) {
    fromInvite = false
    seat = index
    code = ref.key!
    room = ref
    ref.observe(
      .value,
      with: { [weak self] snap in
        guard let self, self.room === ref else { return }
        self.update(snap)
      }, withCancel: { [weak self] err in self?.message = err.localizedDescription })
  }
  private func update(_ snap: DataSnapshot) {
    guard snap.exists() else {
      reset()
      message = "The room has closed."
      return
    }
    members = [:]
    for i in 0..<6 {
      let data = snap.childSnapshot(forPath: "seats/s\(i)").value as? [String: String]
      if let id = data?["uid"] { members[i] = Member(uid: id, name: data?["name"] ?? "Player") }
    }
    if let s = snap.childSnapshot(forPath: "settings").value as? [String: Bool] {
      passing = s["passing"] ?? true
      mustBreak = s["heartsBreak"] ?? true
      fill = s["fillBots"] ?? false
    }
    guard let json = snap.childSnapshot(forPath: "state").value as? String else {
      if !host { room?.child("seats/s\(seat)").onDisconnectRemoveValue() }
      return
    }
    if game == nil || (!host && lastState != json) {
      let seats = (snap.childSnapshot(forPath: "order").value as? String ?? "").split(
        separator: ","
      ).compactMap { Int($0) }
      guard seats.contains(seat) else {
        reset()
        message = "Your seat isn’t in this game."
        return
      }
      do {
        let g = try Game.decode(json, count: seats.count)
        order = seats
        lastState = json
        if !host { room?.child("seats/s\(seat)").cancelDisconnectOperations() }
        display(g)
      } catch {
        message = error.localizedDescription
        return
      }
    }
    if host && !listening {
      listening = true
      let active = room
      room?.child("moves").observe(.childAdded) { [weak self] move in
        guard let self, self.room === active else { return }
        self.receive(move)
      }
    }
    for case let item as DataSnapshot in snap.childSnapshot(forPath: "reactions").children
    where seen.insert(item.key).inserted {
      if let i = item.childSnapshot(forPath: "seat").value as? Int,
        let e = item.childSnapshot(forPath: "emoji").value as? String, order.indices.contains(i),
        StickerMedia.valid(e)
      {
        show(i, e)
      }
    }
  }
  private func receive(_ snapshot: DataSnapshot) {
    defer { snapshot.ref.removeValue() }
    guard let data = snapshot.value as? [String: String], let key = data["seat"],
      let index = Int(key.dropFirst()), index > 0,
      let member = members[index], member.uid == data["uid"], let i = order.firstIndex(of: index),
      let kind = data["kind"], let raw = data["cards"], let g = game
    else { return }
    if kind == "MOON" {
      requestMoon(i, dealId: raw)
      return
    }
    if kind == "REACT" {
      react(i, raw)
      return
    }
    let cards = raw.split(separator: ",").compactMap { code in g.hands[i].first { $0.code == code }
    }
    apply(i, kind, cards)
  }
  func react(_ i: Int, _ e: String) {
    guard order.indices.contains(i), StickerMedia.valid(e) else { return }
    if i == me {
      guard Date().timeIntervalSince(lastReaction) >= (e.hasPrefix("img:") ? 3 : 0.7) else {
        return
      }
      lastReaction = Date()
    }
    guard let room else {
      show(i, e)
      return
    }
    if !host {
      send("REACT", e)
      return
    }
    let ref = room.child("reactions").childByAutoId()
    ref.setValue(["seat": i, "emoji": e], withCompletionBlock: report)
    DispatchQueue.main.asyncAfter(deadline: .now() + StickerMedia.duration(e)) { ref.removeValue() }
  }
  func show(_ i: Int, _ e: String) {
    let id = UUID()
    reactionIDs[i] = id
    emoji[i] = e
    DispatchQueue.main.asyncAfter(deadline: .now() + StickerMedia.duration(e)) { [weak self] in
      if self?.reactionIDs[i] == id { self?.emoji[i] = nil }
    }
  }
  func leave() {
    if let room {
      let ref = host ? room : room.child("seats/s\(seat)")
      if !host { ref.cancelDisconnectOperations() }
      ref.removeValue(completionBlock: report)
    }
    reset()
  }
  func reset() {
    task?.cancel()
    room?.removeAllObservers()
    room?.child("moves").removeAllObservers()
    room = nil
    members = [:]
    game = nil
    seat = 0
    friends = false
    selected = []
    queued = nil
    moonSeat = nil
    lastState = ""
    listening = false
    seen = []
    reactionIDs = [:]
    lastReaction = .distantPast
    fromInvite = false
    emoji = [:]
    waiting = false
    code = ""
    passing = true
    fill = false
    mustBreak = UserDefaults.standard.object(forKey: "break") as? Bool ?? true
  }
  func requestMoon(_ i: Int, dealId: String) {
    guard let g = game, g.dealId == dealId, g.phase != .GAME_OVER,
      order.indices.contains(i), order[i] >= 0, moonSeat == nil
    else { return }
    if host {
      moonSeat = i
    } else if i == me {
      send("MOON", dealId)
    }
  }
  func deal(players: Int = 4, next: Bool = false) {
    guard host else { return }
    if room == nil {
      order = [0] + Array(repeating: -1, count: players - 1)
    } else if game == nil {
      order = members.keys.sorted() + Array(repeating: -1, count: roomSize - members.count)
    }
    guard (3...6).contains(order.count) else { return }
    let previous = next ? game : nil
    let target = next ? moonSeat : nil
    moonSeat = nil
    game = nil
    publish(
      Game(
        order.count, passing: passing, mustBreak: mustBreak, previous: previous, moonSeat: target))
  }
  func publish(_ input: Game) {
    var g = input
    for i in order.indices where order[i] < 0 && g.phase == .PASSING && g.passes[i] == nil {
      _ = g.move(i, "PASS", g.botPass(i))
    }
    display(g)
    if let room {
      do {
        let json = String(decoding: try JSONEncoder().encode(g), as: UTF8.self)
        room.updateChildValues(
          [
            "state": json, "order": order.map(String.init).joined(separator: ","),
            "status": "playing",
          ], withCompletionBlock: report)
      } catch { message = error.localizedDescription }
    }
  }
  func apply(_ i: Int, _ kind: String, _ cards: [Card]) {
    guard var g = game, g.move(i, kind, cards) else { return }
    publish(g)
  }
  func act(_ kind: String, _ cards: [Card] = []) {
    if host {
      apply(me, kind, cards)
    } else {
      send(kind, cards.isEmpty ? "-" : cards.map(\.code).joined(separator: ","))
    }
  }
  func send(_ kind: String, _ raw: String) {
    if kind != "REACT" && kind != "MOON" {
      guard !waiting else { return }
      waiting = true
      DispatchQueue.main.asyncAfter(deadline: .now() + 5) { self.waiting = false }
    }
    room?.child("moves").childByAutoId().setValue(
      ["seat": "s\(seat)", "uid": uid, "kind": kind, "cards": raw], withCompletionBlock: report)
  }
  func tap(_ c: Card) {
    guard let g = game, !reveal, !waiting else { return }
    if g.phase == .PASSING {
      if selected.contains(c) {
        selected.remove(c)
      } else if selected.count < 3 {
        selected.insert(c)
      }
    } else if g.options(me).contains(c) {
      if g.turn == me { act("PLAY", [c]) } else { queued = queued == c ? nil : c }
    }
  }
  func display(_ g: Game) {
    let previous = game
    let completed =
      previous?.handNumber == g.handNumber && g.tricksPlayed > (previous?.tricksPlayed ?? 0)
    task?.cancel()
    if previous?.handNumber != g.handNumber || g.phase != .PASSING || g.passes[me] != nil {
      selected = []
    }
    if !g.options(me).contains(where: { $0 == queued }) || completed { queued = nil }
    waiting = false
    game = g
    reveal = completed && g.claim == nil
    deadline = Date().addingTimeInterval(reveal ? 31.2 : 30)
    task = Task {
      do {
        if reveal {
          try await Task.sleep(for: .milliseconds(1200))
          reveal = false
        }
        if g.claim != nil && host && g.phase == .HAND_OVER {
          try await Task.sleep(for: .seconds(6))
          deal(players: g.n, next: true)
          return
        }
        guard g.phase == .PLAYING else { return }
        if g.turn == me, let c = queued {
          queued = nil
          try await Task.sleep(for: .milliseconds(180))
          act("PLAY", [c])
          return
        }
        guard host else { return }
        let bot = order[g.turn] < 0
        if !bot && room == nil { return }
        try await Task.sleep(for: .milliseconds(bot ? 600 : 31500))
        if bot && g.canClaim {
          apply(g.turn, "CLAIM", [])
        } else {
          apply(g.turn, "PLAY", [g.botPlay()])
        }
      } catch {}
    }
  }
}
