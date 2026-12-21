import SwiftUI

struct Face: View {
  let card: Card
  var width: CGFloat
  var body: some View {
    let red = card.suit == .HEARTS || card.suit == .DIAMONDS
    ZStack(alignment: .topLeading) {
      RoundedRectangle(cornerRadius: 8).fill(
        LinearGradient(colors: [.white, .ivory], startPoint: .top, endPoint: .bottom)
      ).shadow(color: .black.opacity(0.32), radius: 3, y: 2)
      VStack(spacing: -3) {
        Text(card.rank.label).font(.system(size: width * 0.32, weight: .bold, design: .rounded))
        Text(card.suit.glyph).font(.system(size: width * 0.32))
      }.padding(4)
      Text(card.suit.glyph).font(.system(size: width * 0.55)).offset(
        x: width * 0.21, y: width * 0.68)
    }.foregroundStyle(red ? Color(red: 0.79, green: 0.04, blue: 0.16) : Color.ink).frame(
      width: width, height: width * 1.42
    )
    .accessibilityElement(children: .ignore).accessibilityLabel(
      "\(card.rank.rawValue.lowercased()) of \(card.suit.rawValue.lowercased())")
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
  var body: some View {
    VStack(spacing: 8) {
      HStack {
        Button {
          leave = true
        } label: {
          Image(systemName: "chevron.left").frame(width: 38, height: 38).background(
            .black.opacity(0.2), in: Circle())
        }.accessibilityLabel("Leave")
        Spacer()
        Text("ROUND \(g.handNumber+1)").tracking(2).font(.caption.bold())
        Spacer()
        if s.host { Button("New game") { setup = true }.font(.subheadline.bold()) }
      }.padding(.horizontal, 16)
      if g.finished && !s.reveal {
        result
      } else {
        if passing {
          passPicker
        } else {
          board
          HStack {
            Button {
              history = true
            } label: {
              Image(systemName: "clock.arrow.circlepath").font(.title2)
            }.disabled(g.lastTrick == nil).accessibilityLabel("Last trick")
            Spacer()
            if !s.reveal && g.turn == s.me && g.canClaim {
              Button("👑 Claim the rest") { s.act("CLAIM") }.bold()
            } else {
              Text(status).font(.subheadline.bold()).lineLimit(1).minimumScaleFactor(0.7)
            }
            Spacer()
            Button {
              react = true
            } label: {
              Image(systemName: "face.smiling").font(.title2)
            }.accessibilityLabel("React")
          }.padding(.horizontal, 18).frame(height: 38)
        }
        rack
      }
    }.padding(.bottom, 6).frame(maxWidth: 680)
      .sheet(isPresented: $react) {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 5)) {
          ForEach(reactions, id: \.self) { e in
            Button(e) {
              s.react(s.me, e)
              react = false
            }.font(.title).padding(4)
          }
        }.padding().presentationDetents([.height(320)])
      }
      .sheet(isPresented: $history) {
        if let last = g.lastTrick {
          VStack(spacing: 14) {
            Text("Last trick").font(.title.bold())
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
        ? "Lead the \(Card.deck(g.n)[0].rank.label)♣︎" : "Your turn"
    }
    return "\(s.name(g.turn)) to play"
  }
  var passPicker: some View {
    VStack(spacing: 15) {
      Spacer()
      Text("Pass \(g.passDirection.rawValue.lowercased())").font(
        .system(size: 36, weight: .bold, design: .serif))
      Text("Select three cards from your hand").font(.subheadline).opacity(0.78)
      HStack(spacing: 12) {
        let cards = hand.filter(s.selected.contains)
        ForEach(0..<3, id: \.self) { i in
          if i < cards.count {
            Button {
              s.tap(cards[i])
            } label: {
              Face(card: cards[i], width: 66)
            }
          } else {
            RoundedRectangle(cornerRadius: 9).strokeBorder(
              Color.gold.opacity(0.6), style: StrokeStyle(lineWidth: 1.5, dash: [5])
            ).frame(width: 66, height: 94).overlay(
              Text("\(i+1)").font(.title2.bold()).opacity(0.55))
          }
        }
      }
      Button("Pass cards · \(s.selected.count)/3") { s.act("PASS", Array(s.selected)) }.buttonStyle(
        ActionStyle()
      ).frame(maxWidth: 280).disabled(s.selected.count != 3 || s.waiting).opacity(
        s.selected.count == 3 ? 1 : 0.45)
      Spacer()
    }
  }
  var board: some View {
    GeometryReader { geo in
      let w = geo.size.width
      let h = geo.size.height
      ZStack {
        Ellipse().fill(.black.opacity(0.09)).overlay(
          Ellipse().stroke(.white.opacity(0.15), lineWidth: 2)
        ).padding(.horizontal, 36).padding(.vertical, 30)
        VStack(spacing: 4) {
          Image(systemName: g.heartsBroken ? "heart.fill" : "heart").foregroundStyle(
            g.heartsBroken ? Color.pink : Color.ivory.opacity(0.45))
          Text(g.heartsBroken ? "Broken" : "Trick \(g.tricksPlayed+1)").font(.caption2.bold())
          if s.room != nil && !s.reveal && g.phase == .PLAYING && s.order[g.turn] >= 0 {
            Text(s.deadline, style: .timer).font(.caption.monospacedDigit())
          }
        }.position(x: w / 2, y: h / 2)
        ForEach(0..<g.n, id: \.self) { k in
          let i = (k + s.me) % g.n
          let angle = Double(k) * 2 * Double.pi / Double(g.n)
          let dx = CGFloat(-sin(angle))
          let dy = CGFloat(cos(angle))
          badge(i).position(x: w / 2 + dx * (w / 2 - 49), y: h / 2 + dy * (h / 2 - 34))
          if let play = trick.plays.first(where: { $0.player == i }) {
            Face(card: play.card, width: min(59, w * 0.135, h * 0.13))
              .rotationEffect(.degrees(Double(dx) * 7))
              .position(x: w / 2 + dx * w * 0.181, y: h / 2 + dy * h * 0.229)
              .transition(.scale.combined(with: .opacity))
          }
        }
      }.animation(.easeOut(duration: 0.22), value: trick.plays.count)
    }
  }
  func badge(_ i: Int) -> some View {
    let active = g.phase == .PLAYING && !s.reveal && i == g.turn
    let winning = g.scores.min() == g.scores[i] && g.scores.max() != g.scores.min()
    return VStack(spacing: 3) {
      Text((winning ? (g.scores[i] == 0 ? "🔥" : "👑") : "") + s.name(i)).lineLimit(1)
        .minimumScaleFactor(0.65).font(.caption.bold())
      HStack(spacing: 5) {
        Text("\(g.scores[i])").bold()
        Text("♥︎\(g.taken[i].filter{$0.suit == .HEARTS}.count)").foregroundStyle(Color.pink)
        if g.taken[i].contains(where: { $0.code == "QS" }) { Text("Q♠︎") }
      }.font(.caption2)
    }.frame(width: 84, height: 48).background(
      active ? Color.gold : Color.ink, in: RoundedRectangle(cornerRadius: 14)
    ).foregroundStyle(active ? Color.ink : Color.ivory)
      .overlay(
        RoundedRectangle(cornerRadius: 14).stroke(active ? Color.ivory : .white.opacity(0.25))
      )
      .overlay { if let e = s.emoji[i] { Text(e).font(.largeTitle).offset(y: -15) } }
  }
  var rack: some View {
    let rows =
      hand.count > 8
      ? [Array(hand.prefix((hand.count + 1) / 2)), Array(hand.suffix(hand.count / 2))] : [hand]
    return VStack(spacing: 0) {
      if !passing && g.tricksPlayed == 0 && !g.received[s.me].isEmpty {
        Text("Teal cards were passed to you").font(.caption).foregroundStyle(.mint)
      }
      ForEach(rows.indices, id: \.self) { r in
        GeometryReader { geo in
          let width = min(68, geo.size.height / 1.6)
          let count = rows[r].count
          let step = min(width + 4, (geo.size.width - width) / CGFloat(max(1, count - 1)))
          let span = CGFloat(count - 1) * step
          ForEach(Array(rows[r].enumerated()), id: \.element) { index, c in
            let chosen = s.selected.contains(c) || s.queued == c
            let legal = passing || (!s.reveal && g.options(s.me).contains(c))
            let received = g.tricksPlayed == 0 && g.received[s.me].contains(c)
            Button {
              s.tap(c)
            } label: {
              Face(card: c, width: width).overlay(
                RoundedRectangle(cornerRadius: 8).stroke(
                  chosen ? Color.gold : received ? Color.mint : .clear, lineWidth: 3))
            }.buttonStyle(.plain).disabled(!legal).brightness(legal ? 0 : -0.23)
              .accessibilityIdentifier("hand-\(c.code)")
              .position(
                x: (geo.size.width - span) / 2 + CGFloat(index) * step,
                y: geo.size.height * 0.54 - (chosen ? 10 : 0)
              )
              .animation(.spring(duration: 0.25), value: chosen)
          }
        }.frame(height: min(108, UIScreen.main.bounds.height * 0.12))
      }
    }.padding(.horizontal, 12)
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
