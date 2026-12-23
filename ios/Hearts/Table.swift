import SwiftUI

struct MoonSequence {
  private static let pattern = "L" + "RR" + "LLL" + "RRRR"
  private var taps = ""
  private var last: TimeInterval = 0
  mutating func tap(left: Bool, now: TimeInterval) -> Bool {
    if now - last > 0.9 { taps = "" }
    last = now
    taps = String((taps + (left ? "L" : "R")).suffix(Self.pattern.count))
    guard taps == Self.pattern else { return false }
    taps = ""
    return true
  }
}

private struct RoundTitle: View {
  @EnvironmentObject var s: Session
  let game: Game
  @State private var sequence = MoonSequence()
  var body: some View {
    Text("Round \(game.handNumber+1)").font(.system(size: 22))
      .frame(height: 44)
      .overlay {
        GeometryReader { geo in
          Color.clear.contentShape(Rectangle()).onTapGesture { point in
            guard let id = game.dealId, game.phase != .GAME_OVER,
              sequence.tap(
                left: point.x < geo.size.width / 2, now: ProcessInfo.processInfo.systemUptime)
            else { return }
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            s.requestMoon(s.me, dealId: id)
          }
        }
      }
  }
}

struct Table: View {
  @EnvironmentObject var s: Session
  let g: Game
  @Binding var leave: Bool
  @Binding var setup: Bool
  @State var react = false
  @State var history = false
  var hand: [Card] { g.hands[s.me] }
  var passing: Bool { g.phase == .PASSING && g.passes[s.me] == nil }
  var trick: Trick { s.reveal ? g.lastTrick ?? g.currentTrick : g.currentTrick }
  var myTurn: Bool { !s.reveal && !s.waiting && g.phase == .PLAYING && g.turn == s.me }
  var body: some View {
    VStack(spacing: 0) {
      HStack(spacing: 16) {
        Button("‹ Back") { leave = true }.font(.system(size: 16, weight: .semibold))
          .frame(height: 44).accessibilityLabel("Leave")
        RoundTitle(game: g).id(g.dealId)
        Spacer(minLength: 0)
        if s.host {
          Button("New game") { setup = true }.font(.system(size: 14, weight: .semibold)).frame(
            height: 44)
        }
      }.buttonStyle(.plain).padding(.horizontal, 16).frame(maxWidth: 680).frame(height: 60)
        .frame(maxWidth: .infinity).background(Color(rgb: 0x0E3B20), ignoresSafeAreaEdges: .top)
      if g.finished && !s.reveal {
        result.frame(maxWidth: 680)
      } else {
        VStack(spacing: 0) {
          if passing {
            passPicker
          } else {
            board
            playerRow
          }
          HandFan(game: g, passing: passing).id(g.dealId)
        }.frame(maxWidth: 680).padding(.bottom, 10)
      }
    }.foregroundStyle(.white)
      .background {
        GeometryReader { geo in
          RadialGradient(
            colors: [Color(rgb: 0x2E8B57), Color(rgb: 0x1E6B3A), Color(rgb: 0x104226)],
            center: .center, startRadius: 0, endRadius: max(geo.size.height, geo.size.width) * 0.62)
        }.ignoresSafeArea()
      }
      .sheet(isPresented: $react) {
        ReactionTray().presentationDetents([.height(390), .large]).presentationDragIndicator(
          .visible)
      }
      .sheet(isPresented: $history) {
        if let last = g.lastTrick {
          VStack(spacing: 14) {
            HStack {
              Text("Last trick").font(.title.bold())
              Spacer()
              Button("Done") { history = false }.font(.headline).frame(height: 44)
            }.padding(.horizontal, 35)
            ForEach(last.plays, id: \.player) { p in
              HStack {
                Text(s.name(p.player))
                Spacer()
                Text(p.card.rank.label + p.card.suit.glyph)
                Text(last.best?.player == p.player ? "★" : " ").frame(width: 28)
              }
            }.font(.title3).padding(.horizontal, 35)
          }.presentationDetents([.medium])
        }
      }
  }
  var status: String {
    if s.reveal, let winner = trick.best {
      return
        "\(s.name(winner.player)) \(winner.player==s.me ? "take":"takes") the trick · +\(trick.plays.reduce(0){$0+$1.card.points})"
    }
    if s.waiting || g.phase == .PASSING { return "Waiting for the table…" }
    if let q = s.queued { return "\(q.rank.label)\(q.suit.glyph) queued · Tap to cancel" }
    if g.turn == s.me {
      return g.tricksPlayed == 0 && trick.plays.isEmpty
        ? "Your lead: play the \(Card.deck(g.n)[0].rank.label)♣︎"
        : (g.tricksPlayed == 0 && !g.received[s.me].isEmpty
          ? "Your turn · teal = received" : "Your turn")
    }
    return ""
  }
  var passPicker: some View {
    let right = g.passDirection == .RIGHT
    let across = g.passDirection == .ACROSS
    let arrow = right ? "→" : across ? "↑" : "←"
    let target = (s.me + (right ? g.n - 1 : across ? g.n / 2 : 1)) % g.n
    let cards = hand.filter(s.selected.contains)
    let ready = cards.count == 3 && !s.waiting
    return VStack(spacing: 5) {
      Text("Pass 3 cards \(g.passDirection.rawValue.lowercased())")
      Text(right ? "to \(s.name(target)) →" : "\(arrow) to \(s.name(target))")
        .foregroundStyle(Color.turnGold).lineLimit(1).minimumScaleFactor(0.65)
      Text("Tip: get rid of the Q♠︎, high spades and high hearts.")
        .font(.system(size: 13)).opacity(0.8)
      Text(
        "Scores: "
          + g.scores.indices.map { "\(s.name($0)) \(g.scores[$0])" }.joined(separator: "  ·  ")
      )
      .font(.system(size: 12)).opacity(0.7).padding(.top, 5)
      Spacer()
      HStack(spacing: 14) {
        ForEach(0..<3, id: \.self) { i in
          if i < cards.count {
            Button {
              s.tap(cards[i])
            } label: {
              Face(card: cards[i], width: 66)
            }
            .buttonStyle(.plain).transition(.scale)
          } else {
            RoundedRectangle(cornerRadius: 9).strokeBorder(
              Color.white.opacity(0.5), style: StrokeStyle(lineWidth: 1.5, dash: [5])
            ).frame(width: 66, height: 94).overlay(Text("\(i+1)").opacity(0.55))
          }
        }
      }.animation(.easeOut(duration: 0.18), value: cards)
      Spacer()
      Button {
        s.act("PASS", cards)
      } label: {
        Text(
          s.waiting ? "Passing…" : ready ? "Pass cards \(arrow)" : "Select \(3-cards.count) more"
        )
        .font(.system(size: 16, weight: .bold)).foregroundStyle(
          ready ? .black : .white.opacity(0.75)
        )
        .frame(maxWidth: .infinity).frame(height: 50)
        .background(ready ? Color.turnGold : .black.opacity(0.25), in: Capsule())
      }.buttonStyle(TableButtonStyle()).disabled(!ready).padding(.horizontal, 24)
        .accessibilityIdentifier("pass-cards")
    }.font(.system(size: 22, weight: .bold)).multilineTextAlignment(.center)
      .padding(.horizontal, 8).padding(.top, 20)
  }

  var playerRow: some View {
    HStack(spacing: 8) {
      PlayerSeat(game: g, index: s.me, compact: false)
        .overlay {
          if let e = s.emoji[s.me] {
            ReactionBadge(code: e).id(s.reactionIDs[s.me]).offset(y: -62).allowsHitTesting(false)
          }
        }
      Group {
        if myTurn && g.canClaim {
          Button("👑 Claim the rest") { s.act("CLAIM") }.buttonStyle(.plain)
        } else {
          Text(status)
        }
      }.font(.system(size: 16, weight: .bold)).lineLimit(1).minimumScaleFactor(0.65)
        .padding(.horizontal, 18).frame(height: 36)
        .foregroundStyle(myTurn ? .black : .white)
        .background {
          if myTurn { TurnHighlight() } else { Capsule().fill(.black.opacity(0.36)) }
        }
        .opacity(myTurn || !status.isEmpty ? 1 : 0).frame(maxWidth: .infinity)
    }.padding(.horizontal, 12).frame(height: 88)
  }

  // Relative seat zero is always at the bottom, even for a room guest.
  func angle(_ k: Int) -> CGFloat {
    if k == 0 { return .pi * 1.5 }
    if g.n == 3 { return k == 1 ? .pi * 5 / 6 : .pi / 6 }
    return .pi - CGFloat(k - 1) * .pi / CGFloat(g.n - 2)
  }

  func seat(_ k: Int, size: CGSize, compact: Bool) -> CGPoint {
    let w = size.width
    let h = size.height
    let top: CGFloat = compact ? 58 : 66
    let inset: CGFloat = compact ? 40 : 50
    if g.n == 6 && (k == 2 || k == 4) {
      return CGPoint(x: k == 2 ? w * 0.24 : w * 0.76, y: top + min(30, h * 0.06))
    }
    let middle = max(top + (compact ? 102 : 124), h * 0.55)
    return CGPoint(
      x: w / 2 + (w / 2 - inset) * cos(angle(k)),
      y: middle - (middle - top) * sin(angle(k)))
  }

  var board: some View {
    GeometryReader { geo in
      let w = geo.size.width
      let h = geo.size.height
      let compact = g.n > 4 || h < 355 || w < 360
      let center = CGPoint(x: w / 2, y: h * 0.55)
      let rx = min(compact ? 58.0 : 66.0, w * 0.17)
      let ry = min(compact ? 56.0 : 62.0, h * 0.15)
      let cardWidth = min(compact ? 50.0 : 56.0, h * 0.135)
      ZStack {
        Button {
          history = true
        } label: {
          Ellipse().fill(.white.opacity(0.04))
            .overlay { Ellipse().stroke(Color.turnGold.opacity(0.18), lineWidth: 2) }
            .frame(width: w * 0.78, height: min(h * 0.62, w * 0.702)).contentShape(Ellipse())
        }.buttonStyle(.plain).disabled(g.lastTrick == nil).accessibilityLabel("Last trick")
          .position(center)
        ForEach(1..<g.n, id: \.self) { k in
          let i = (k + s.me) % g.n
          PlayerSeat(game: g, index: i, compact: compact)
            .position(seat(k, size: geo.size, compact: compact))
        }
        ForEach(trick.plays, id: \.card) { play in
          let k = (play.player - s.me + g.n) % g.n
          let a = angle(k)
          let winning = s.reveal && trick.best?.player == play.player
          Face(card: play.card, width: cardWidth, border: winning ? .turnGold : nil)
            .rotationEffect(.degrees(cos(a) * 7))
            .position(x: center.x + rx * cos(a), y: center.y - ry * sin(a))
            .transition(.offset(x: rx * cos(a), y: -ry * sin(a)).combined(with: .opacity))
            .allowsHitTesting(false)
        }
        ForEach(1..<g.n, id: \.self) { k in
          let i = (k + s.me) % g.n
          if let e = s.emoji[i] {
            ReactionBadge(code: e).id(s.reactionIDs[i])
              .position(seat(k, size: geo.size, compact: compact)).allowsHitTesting(false)
          }
        }
      }.animation(.easeOut(duration: 0.22), value: trick.plays.count)
        .overlay(alignment: .bottomTrailing) {
          Button {
            react = true
          } label: {
            Text("😊").font(.system(size: 23)).frame(width: 42, height: 42)
              .background(.black.opacity(0.48), in: Circle()).shadow(radius: 4, y: 2)
          }.buttonStyle(.plain).accessibilityLabel("React").padding(.trailing, 10).padding(
            .bottom, 6)
        }
        .overlay(alignment: .bottomLeading) {
          if g.heartsBroken {
            Text("♥︎ broken").font(.caption.bold()).padding(8)
              .background(.black.opacity(0.24), in: Capsule()).padding(10)
          }
        }
    }
  }
  var result: some View {
    ScrollView {
      VStack(spacing: 18) {
        let over = g.phase == .GAME_OVER
        let winners = g.scores.indices.filter { g.scores[$0] == g.scores.min() }
        Image(systemName: over ? "trophy.fill" : "suit.heart.fill").font(.largeTitle)
          .foregroundStyle(Color.gold)
        Text(
          over
            ? winners.map(s.name).joined(separator: " & ")
              + (winners.count > 1 ? " tie" : winners.first == s.me ? " win!" : " wins!")
            : "Round complete"
        ).font(.largeTitle.bold())
        if let claim = g.claim {
          Text("👑 \(s.name(claim.seat)) claimed the rest · +\(claim.points)")
          ForEach(claim.hands.indices, id: \.self) { i in
            Text(
              s.name(i) + "   "
                + claim.hands[i].map { $0.rank.label + $0.suit.glyph }.joined(separator: " ")
            ).font(.caption)
          }
        }
        if let shooter = g.lastHandResult?.moonShooter {
          Text("🌙 \(s.name(shooter)) shot the moon!")
        }
        VStack(spacing: 15) {
          HStack {
            Text("Player")
            Spacer()
            Text("Round")
            Text("Total").frame(width: 60)
          }.font(.caption)
          ForEach(g.scores.indices.sorted { g.scores[$0] < g.scores[$1] }, id: \.self) { i in
            HStack {
              Text(s.name(i))
              Spacer()
              Text(String(format: "%+d", g.lastHandResult?.scoredPoints[i] ?? 0))
              Text("\(g.scores[i])").bold().frame(width: 60)
            }.foregroundStyle(winners.contains(i) ? Color.gold : .ivory)
          }
        }.panel()
        if s.host {
          Button(over ? "Play again" : "Next hand") { s.deal(players: g.n, next: !over) }
            .buttonStyle(ActionStyle())
        } else {
          Text("Waiting for the host…")
        }
      }.padding(22)
    }
  }
}
