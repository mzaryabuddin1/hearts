import SwiftUI

extension Color {
  init(rgb: Int) {
    self.init(
      red: Double((rgb >> 16) & 255) / 255, green: Double((rgb >> 8) & 255) / 255,
      blue: Double(rgb & 255) / 255)
  }
  static let turnGold = Color(rgb: 0xFFC107)
}

struct Face: View {
  let card: Card
  let width: CGFloat
  var border: Color? = nil
  var glow = false
  var dimmed = false

  private var corner: some View {
    VStack(spacing: -2) {
      Text(card.rank.label).font(
        .system(size: width * (card.rank == .TEN ? 0.185 : 0.23), weight: .bold)
      )
      .frame(height: width * 0.24)
      Text(card.suit.glyph).font(.system(size: width * 0.235))
    }.frame(width: width * 0.27).padding(width * 0.05)
  }
  private var symbol: String {
    switch card.rank {
    case .KING: "♚︎"
    case .QUEEN: "♛︎"
    case .JACK: "♞︎"
    default: card.suit.glyph
    }
  }
  var body: some View {
    let red = card.suit == .HEARTS || card.suit == .DIAMONDS
    let shape = RoundedRectangle(cornerRadius: width * 0.12)
    shape.fill(
      LinearGradient(colors: [.white, Color(rgb: 0xF4EFE4)], startPoint: .top, endPoint: .bottom)
    )
    .overlay { Text(symbol).font(.system(size: width * (card.rank == .ACE ? 0.63 : 0.49))) }
    .overlay(alignment: .topLeading) { corner }
    .overlay(alignment: .bottomTrailing) { corner.rotationEffect(.degrees(180)) }
    .foregroundStyle(Color(rgb: red ? 0xC62828 : 0x181615))
    .overlay { if dimmed { shape.fill(.black.opacity(0.44)) } }
    .overlay {
      shape.strokeBorder(
        border ?? (glow ? .turnGold : Color(rgb: 0xB0A99A)),
        lineWidth: border != nil ? 3 : glow ? 2 : 1)
    }
    .frame(width: width, height: width * 1.43)
    .shadow(
      color: glow ? Color.turnGold.opacity(0.55) : .black.opacity(0.22),
      radius: glow ? 9 : 3, y: glow ? 5 : 2
    )
    .accessibilityElement(children: .ignore)
    .accessibilityLabel("\(card.rank.rawValue.lowercased()) of \(card.suit.rawValue.lowercased())")
  }
}

// Disabled cards must remain opaque so neighboring suits cannot show through.
struct TableButtonStyle: ButtonStyle {
  func makeBody(configuration: Configuration) -> some View {
    configuration.label.scaleEffect(configuration.isPressed ? 0.98 : 1)
  }
}

struct TurnHighlight: View {
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var bright = false
  var body: some View {
    Capsule().fill(Color.turnGold.opacity(bright || reduceMotion ? 0.98 : 0.76))
      .onAppear {
        if !reduceMotion {
          withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) {
            bright = true
          }
        }
      }
  }
}

struct HandFan: View {
  @EnvironmentObject var s: Session
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  let game: Game
  let passing: Bool
  @State private var dealt = false
  var body: some View {
    let hand = game.hands[s.me]
    let options = Set(game.options(s.me))
    let active = game.phase == .PLAYING && game.turn == s.me && !s.reveal
    GeometryReader { geo in
      let w = geo.size.width
      let width = min(67.2, w / (game.n == 3 ? 7.2 : 5.2))
      let half = CGFloat(hand.count - 1) / 2
      let step = min((w - width * 1.8 - 10) / max(1, half * 2), width * 0.68)
      let tilt = min(12, CGFloat(hand.count) * 1.1)
      ZStack {
        ForEach(Array(hand.enumerated()), id: \.element) { index, card in
          let t = (CGFloat(index) - half) / max(half, 0.5)
          let chosen = s.selected.contains(card) || s.queued == card
          let legal = options.contains(card)
          let raised = active && legal
          let received = game.tricksPlayed == 0 && game.received[s.me].contains(card)
          let lift: CGFloat = chosen ? 0 : raised ? 16 : 26
          Button {
            s.tap(card)
          } label: {
            Face(
              card: card, width: width, border: chosen ? .blue : received ? .mint : nil,
              glow: raised && !chosen, dimmed: !passing && !options.isEmpty && !legal)
          }.buttonStyle(TableButtonStyle())
            .disabled(s.waiting || s.reveal || (!passing && !legal))
            .accessibilityIdentifier("hand-\(card.code)")
            .accessibilityAddTraits(chosen ? .isSelected : [])
            .rotationEffect(.degrees(dealt ? tilt * t : -50), anchor: UnitPoint(x: 0.5, y: 1.4))
            .position(
              x: w / 2 + (dealt ? step * (CGFloat(index) - half) : 0),
              y: dealt ? geo.size.height - width * 0.715 - 40 + lift + 14 * t * t : -120
            )
            .opacity(dealt ? 1 : 0)
            .animation(
              reduceMotion ? nil : .easeOut(duration: 0.36).delay(Double(index) * 0.035),
              value: dealt)
        }
      }
      .animation(reduceMotion ? nil : .spring(duration: 0.28), value: hand)
      .animation(reduceMotion ? nil : .spring(duration: 0.25), value: s.selected)
      .animation(reduceMotion ? nil : .spring(duration: 0.25), value: s.queued)
      .onAppear { dealt = true }
    }.frame(height: game.n == 3 ? 117 : 136)
  }
}

private struct CardBacks: View {
  let count: Int
  var body: some View {
    let shown = min(count, 5)
    ZStack {
      ForEach(0..<shown, id: \.self) { index in
        let t = CGFloat(index) - CGFloat(shown - 1) / 2
        let shape = RoundedRectangle(cornerRadius: 2)
        shape.fill(
          LinearGradient(
            colors: [Color(rgb: 0x3F51B5), Color(rgb: 0x283593)],
            startPoint: .top, endPoint: .bottom)
        )
        .overlay {
          Canvas { context, size in
            var path = Path()
            for x in stride(from: -30, through: 50, by: 5) {
              for sign in [-1.0, 1.0] {
                path.move(to: CGPoint(x: x, y: 0))
                path.addLine(to: CGPoint(x: CGFloat(x) + sign * size.height, y: size.height))
              }
            }
            context.stroke(path, with: .color(.white.opacity(0.2)), lineWidth: 0.5)
          }.clipShape(shape)
        }
        .overlay { shape.strokeBorder(.white, lineWidth: 1.2) }
        .frame(width: 18, height: 26).rotationEffect(.degrees(14 * t), anchor: .bottom)
        .offset(x: 7 * t)
      }
      if count > 0 {
        Text("\(count)").font(.system(size: 10, weight: .bold)).foregroundStyle(.white)
          .padding(.horizontal, 4).padding(.vertical, 2).background(
            .black.opacity(0.63), in: Capsule()
          )
          .offset(x: 19, y: 2)
      }
    }.frame(width: 64, height: 34).accessibilityElement(children: .ignore)
      .accessibilityLabel("\(count) cards remaining")
  }
}

struct PlayerSeat: View {
  @EnvironmentObject var s: Session
  let game: Game
  let index: Int
  let compact: Bool
  var own: Bool { index == s.me }
  var active: Bool { !s.reveal && game.phase == .PLAYING && index == game.turn }
  var name: String { s.name(index) }
  var palette: [Color] {
    // Use the same UTF-16 hash as the Android avatar.
    let hash = name.utf16.reduce(Int32(0)) { $0 &* 31 &+ Int32($1) }
    let colors = [
      [0xEF5350, 0xB71C1C], [0x42A5F5, 0x0D47A1], [0xAB47BC, 0x4A148C],
      [0xFFA726, 0xE65100], [0x26A69A, 0x004D40], [0x8D6E63, 0x3E2723],
    ]
    return colors[abs(Int(hash)) % colors.count].map(Color.init(rgb:))
  }
  var body: some View {
    let diameter: CGFloat = own ? 32 : compact ? 32 : 42
    let hearts = game.taken[index].filter { $0.suit == .HEARTS }.count
    let winning = game.scores.min() == game.scores[index] && game.scores.max() != game.scores.min()
    let shape = RoundedRectangle(cornerRadius: 5)
    VStack(spacing: 2) {
      Circle().fill(
        LinearGradient(colors: palette, startPoint: .topLeading, endPoint: .bottomTrailing)
      )
      .frame(width: diameter, height: diameter)
      .overlay {
        Text(name.prefix(1).uppercased()).font(.system(size: diameter * 0.43, weight: .bold))
          .foregroundStyle(.white)
      }
      .overlay {
        if active {
          if s.room != nil && s.order[index] >= 0 {
            TimelineView(.periodic(from: .now, by: 0.5)) { timeline in
              let remaining = max(0, s.deadline.timeIntervalSince(timeline.date))
              Circle().trim(to: min(1, remaining / 30))
                .stroke(remaining <= 10 ? Color.red : .turnGold, lineWidth: 3).rotationEffect(
                  .degrees(-90))
              if remaining <= 10 {
                Text("\(Int(ceil(remaining)))").font(.caption.bold()).foregroundStyle(.white)
                  .padding(3).background(.red, in: Circle()).offset(
                    x: diameter * 0.42, y: diameter * 0.35)
              }
            }
          } else {
            Circle().stroke(Color.turnGold.opacity(0.4), lineWidth: 3)
          }
        }
      }
      VStack(spacing: 0) {
        HStack(spacing: 2) {
          Text((winning ? (game.scores[index] == 0 ? "🔥" : "👑") : "") + name)
            .lineLimit(1).minimumScaleFactor(0.65)
          Spacer(minLength: 0)
          Text("\(game.scores[index])").bold().fixedSize()
        }.padding(.horizontal, 5).frame(height: compact ? 21 : 26).background(Color(rgb: 0xCFC8EE))
        HStack(spacing: 4) {
          if game.taken[index].contains(where: { $0.code == "QS" }) { Text("Q♠︎") }
          if hearts > 0 { Text("♥︎\(hearts)").foregroundStyle(Color(rgb: 0xC62828)) }
        }.frame(maxWidth: .infinity).frame(height: compact ? 17 : 20).background(
          Color(rgb: 0xEEEAF9))
      }.font(.system(size: compact ? 11 : 12)).foregroundStyle(Color(rgb: 0x1E1B2E))
        .frame(width: own ? 92 : compact ? 72 : 88).clipShape(shape)
        .overlay { if active { shape.strokeBorder(Color.turnGold, lineWidth: 1.5) } }
      if !own { CardBacks(count: game.hands[index].count) }
    }.shadow(color: .black.opacity(0.18), radius: 3, y: 2)
  }
}
