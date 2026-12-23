import SwiftUI

extension Color {
  static let gold = Color(red: 1, green: 0.83, blue: 0.49)
  static let ink = Color(red: 0.02, green: 0.16, blue: 0.15)
  static let ivory = Color(red: 1, green: 0.97, blue: 0.9)
}
struct Felt: View {
  var body: some View {
    ZStack {
      RadialGradient(
        colors: [
          Color(red: 0.02, green: 0.4, blue: 0.31), .ink, Color(red: 0, green: 0.09, blue: 0.1),
        ], center: UnitPoint(x: 0.5, y: 0.36), startRadius: 15, endRadius: 600)
      Canvas { ctx, size in
        for x in stride(from: 0.0, to: size.width, by: 24) {
          for y in stride(from: 0.0, to: size.height, by: 24) {
            let dot = Path(CGRect(x: x, y: y, width: 2, height: 2))
            ctx.fill(dot, with: .color(.white.opacity(0.048)))
          }
        }
      }
    }
    .ignoresSafeArea()
  }
}
struct ActionStyle: ButtonStyle {
  var primary = true
  func makeBody(configuration: Configuration) -> some View {
    configuration.label.font(.headline).frame(maxWidth: .infinity).frame(height: 54)
      .foregroundStyle(primary ? Color.ink : .ivory)
      .background(
        primary
          ? AnyShapeStyle(
            LinearGradient(colors: [.ivory, .gold], startPoint: .top, endPoint: .bottom))
          : AnyShapeStyle(.white.opacity(0.06)), in: Capsule()
      )
      .overlay(Capsule().stroke(.white.opacity(0.32)))
      .shadow(color: .black.opacity(0.18), radius: 6, y: 4)
      .scaleEffect(configuration.isPressed ? 0.97 : 1)
  }
}
extension View {
  func panel() -> some View {
    padding(18).background(.black.opacity(0.18), in: RoundedRectangle(cornerRadius: 22)).overlay(
      RoundedRectangle(cornerRadius: 22).stroke(.white.opacity(0.1)))
  }
}
@main struct HeartsApp: App {
  @StateObject var s = Session()
  var body: some Scene {
    WindowGroup { Root().environmentObject(s).preferredColorScheme(.dark).tint(.gold) }
  }
}
struct Root: View {
  @EnvironmentObject var s: Session
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var opened = false
  @State var leave = false
  @State var setup = false
  @State var help = false
  @State var players = 4
  @AppStorage("player") var player = ""
  var body: some View {
    ZStack {
      if s.game != nil || s.friends {
        Felt()
      } else {
        Color.black.overlay {
          Image("HomeFelt").resizable().scaledToFill()
            .opacity(opened || reduceMotion ? 0.76 : 0.28)
            .animation(.easeOut(duration: 0.8), value: opened)
        }.clipped().ignoresSafeArea().accessibilityHidden(true)
      }
      if let g = s.game {
        Table(g: g, leave: $leave, setup: $setup)
      } else if s.friends {
        friends
      } else {
        home
      }
    }
    .foregroundStyle(Color.ivory)
    .sheet(isPresented: $setup) { Setup(players: $players).presentationDetents([.medium, .large]) }
    .sheet(isPresented: $help) { Guide().presentationDetents([.medium, .large]) }
    .alert(
      "Hearts", isPresented: Binding(get: { s.message != nil }, set: { if !$0 { s.message = nil } })
    ) {
      Button("OK") {}
    } message: {
      Text(s.message ?? "")
    }
    .confirmationDialog(
      s.room != nil && s.host ? "Close the room for everyone?" : "Leave the table?",
      isPresented: $leave, titleVisibility: .visible
    ) {
      Button("Leave", role: .destructive) { s.leave() }
    }
    .onOpenURL { url in
      guard url.scheme == "hearts", url.host == "join", s.game == nil, s.room == nil else { return }
      let code = normalized(url.lastPathComponent)
      guard !s.busy, code.count == 6 else { return }
      s.message = nil
      s.code = code
      s.fromInvite = true
      s.friends = true
    }
  }
  var home: some View {
    GeometryReader { geo in
      ScrollView {
        VStack(spacing: 0) {
          HStack {
            Spacer()
            Button {
              help = true
            } label: {
              Label("How to play", systemImage: "questionmark.circle").font(
                .subheadline.weight(.medium))
            }
          }
          Spacer(minLength: 8)
          let logoSize = min(geo.size.width - 54, geo.size.height * 0.41, 360)
          Image("Logo").resizable().scaledToFit().accessibilityLabel("Hearts logo")
            .frame(height: logoSize)
            .mask(
              LinearGradient(
                colors: [.clear, .black, .black, .black, .black, .black, .black, .black, .clear],
                startPoint: .leading, endPoint: .trailing
              )
              .mask {
                LinearGradient(
                  stops: [
                    .init(color: .clear, location: 0), .init(color: .black, location: 0.12),
                    .init(color: .black, location: 0.93), .init(color: .clear, location: 1),
                  ], startPoint: .top, endPoint: .bottom)
                .overlay {
                  // Keep the crown tip opaque inside the top fade.
                  RadialGradient(
                    colors: [.black, .clear], center: UnitPoint(x: 0.612, y: 0.065),
                    startRadius: logoSize * 0.04, endRadius: logoSize * 0.065)
                }
              }
            )
            .overlay {
              if !reduceMotion {
                GeometryReader { geo in
                  // Light up the two highlights already painted on the gold rim.
                  glint(size: geo.size, x: 0.274, y: 0.233, delay: 0.25)
                  glint(size: geo.size, x: 0.637, y: 0.613, delay: 0.62)
                }.allowsHitTesting(false).accessibilityHidden(true)
              }
            }
            .onAppear { opened = true }
            .padding(.bottom, 14)
          Text("Avoid the hearts. Dodge the queen.").font(.subheadline).opacity(0.82)
          Spacer(minLength: 30)
          VStack(spacing: 13) {
            Button {
              s.friends = true
            } label: {
              Label("Play with friends", systemImage: "person.2.fill")
            }.buttonStyle(ActionStyle())
            Button {
              s.deal(players: players)
            } label: {
              Label("Play offline vs bots", systemImage: "suit.club.fill")
            }.buttonStyle(ActionStyle(primary: false))
            Toggle(isOn: $s.mustBreak) {
              VStack(alignment: .leading, spacing: 5) {
                Text("Hearts must be broken").font(.subheadline.bold())
                Text(
                  s.mustBreak
                    ? "Wait for the first ♥︎ before leading hearts." : "Lead hearts at any time."
                ).font(.caption).opacity(0.72)
              }
            }.panel().padding(.top, 10).onChange(of: s.mustBreak) { _, new in
              UserDefaults.standard.set(new, forKey: "break")
            }
          }
          Spacer(minLength: 16)
        }.frame(maxWidth: 430).padding(.horizontal, 25).frame(
          maxWidth: .infinity, minHeight: geo.size.height)
      }
    }
  }
  private func glint(size: CGSize, x: CGFloat, y: CGFloat, delay: Double) -> some View {
    let radius = size.width * 0.08
    return Circle()
      .fill(RadialGradient(colors: [.white, .gold.opacity(0.55), .clear],
                           center: .center, startRadius: 0, endRadius: radius))
      .frame(width: radius * 2, height: radius * 2)
      .blendMode(.screen)
      .keyframeAnimator(initialValue: 0.0, trigger: opened) { view, intensity in
        view.opacity(intensity).scaleEffect(intensity)
      } keyframes: { _ in
        LinearKeyframe(0, duration: delay)
        CubicKeyframe(1, duration: 0.16)
        CubicKeyframe(0, duration: 0.36)
      }
      .position(x: size.width * x, y: size.height * y)
  }
  var friends: some View {
    ScrollView {
      VStack(spacing: 22) {
        HStack {
          Button {
            if s.room != nil { leave = true } else { s.reset() }
          } label: {
            Label("Back", systemImage: "chevron.left")
          }.disabled(s.busy)
          Spacer()
        }
        Image("Logo").resizable().frame(width: 84, height: 84).clipShape(
          RoundedRectangle(cornerRadius: 21))
        Text(s.room != nil ? "Your table" : s.fromInvite ? "You’re invited!" : "Play with friends").font(
          .system(size: 34, weight: .bold, design: .serif))
        if s.room == nil {
          if !s.configured {
            Text(
              "Online rooms need the Firebase configuration for this build. You can still play offline with bots."
            ).multilineTextAlignment(.center).panel()
          }
          VStack(spacing: 16) {
            if s.fromInvite {
              Text("Join your friend’s Hearts game.")
              Text(s.code).font(.largeTitle.monospaced().bold()).tracking(6).foregroundStyle(Color.gold)
            }
            TextField("Your name", text: $player).textContentType(.nickname).panel()
            if !s.fromInvite {
              Button("Create a room") { Task { await s.connect(create: true, name: player) } }
                .buttonStyle(ActionStyle())
              Divider()
              TextField("Room code or invite link", text: $s.code).autocorrectionDisabled()
                .textInputAutocapitalization(.characters).panel()
            }
            Button("Join room") { Task { await s.connect(create: false, name: player) } }
              .buttonStyle(ActionStyle(primary: s.fromInvite))
            if s.fromInvite {
              Button("Create my own room instead") { s.fromInvite = false }
            }
          }.disabled(!s.configured || s.busy).opacity(s.configured ? 1 : 0.48)
          if s.busy { ProgressView() }
        } else {
          Text(s.code).font(.largeTitle.monospaced().bold()).tracking(6).foregroundStyle(Color.gold)
            .textSelection(.enabled)
          ShareLink(item: s.invite) { Label("Share invite", systemImage: "square.and.arrow.up") }
          VStack(spacing: 12) {
            ForEach(s.members.keys.sorted(), id: \.self) { i in
              HStack {
                Image(systemName: i == 0 ? "crown.fill" : "person.fill")
                Text(s.members[i]?.name ?? "")
                Spacer()
                Text(i == s.seat ? "You" : "").opacity(0.6)
              }
            }
            Divider()
            Group {
              Toggle("Pass three cards", isOn: $s.passing)
              Toggle("Hearts must be broken", isOn: $s.mustBreak)
              Toggle("Fill to four with bots", isOn: $s.fill)
            }.disabled(!s.host)
          }.panel().onChange(of: s.settings) { _, _ in s.saveSettings() }
          if s.host {
            Button(
              s.roomSize < 3 ? "At least 3 players needed" : "Start game · \(s.roomSize) players"
            ) { s.deal() }.buttonStyle(ActionStyle()).disabled(s.roomSize < 3).opacity(
              s.roomSize < 3 ? 0.5 : 1)
          } else {
            Text("Waiting for the host…")
          }
        }
      }.frame(maxWidth: 440).padding(24).frame(maxWidth: .infinity)
    }
  }
}
struct Setup: View {
  @EnvironmentObject var s: Session
  @Environment(\.dismiss) var dismiss
  @Binding var players: Int
  @State var passing = true
  @State var mustBreak = true
  var body: some View {
    NavigationStack {
      Form {
        if s.room == nil {
          Picker("Players", selection: $players) { ForEach(3...6, id: \.self) { Text("\($0)") } }
            .pickerStyle(.segmented)
        }
        Toggle("Pass three cards", isOn: $passing)
        Toggle("Hearts must be broken", isOn: $mustBreak)
        Button("Deal a new game", role: .destructive) {
          s.passing = passing
          s.mustBreak = mustBreak
          s.saveSettings()
          s.deal(players: players)
          dismiss()
        }
      }.navigationTitle("New game").toolbar { Button("Cancel") { dismiss() } }
    }.onAppear {
      passing = s.passing
      mustBreak = s.mustBreak
    }
  }
}
struct Guide: View {
  var body: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 18) {
        Text("How to play").font(.largeTitle.bold())
        Text(
          "Aim for the lowest score. Each heart costs 1 point and the queen of spades costs 13. The game ends when anyone reaches 100."
        )
        Text(
          "Choose three cards to pass. The direction changes each round. On hold rounds, keep your hand."
        )
        Text(
          "The lowest club opens. Follow the suit led whenever possible. The highest card of that suit takes the trick and leads next. Avoid points on the first trick if you can."
        )
        Text(
          "If hearts must be broken, wait until someone discards a heart before leading one, unless you only have hearts."
        )
        Text(
          "Take all 26 points to shoot the moon. Everyone else gets 26 instead. If you have at least 40, there’s a 70% chance you’ll lose 26 points instead."
        )
        Text(
          "Tap a legal card early to queue it. Tap again to cancel. Use New game at the table to change the player count or passing rules."
        )
      }.padding(28)
    }
  }
}
