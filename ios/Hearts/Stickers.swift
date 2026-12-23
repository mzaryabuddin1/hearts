import AVFoundation
import ImageIO
import SwiftUI
import UniformTypeIdentifiers

struct Sticker: Identifiable {
  enum Motion { case bounce, shake, drop, sway, spin, pulse, wiggle }
  let id: String
  let emoji: String
  let caption: String
  let motion: Motion

  init(_ name: String, _ emoji: String, _ caption: String, _ motion: Motion) {
    id = "gif:" + name
    self.emoji = emoji
    self.caption = caption
    self.motion = motion
  }

  static let all = [
    Sticker("gg", "🏆", "GG!", .bounce), Sticker("facepalm", "🤦", "Facepalm", .shake),
    Sticker("mic", "🎤", "Mic drop", .drop), Sticker("popcorn", "🍿", "Drama!", .bounce),
    Sticker("oops", "😬", "Oops...", .shake), Sticker("burn", "🔥", "Burn!", .pulse),
    Sticker("sneaky", "🐍", "Sneaky...", .wiggle), Sticker("rip", "💀", "RIP", .sway),
    Sticker("dance", "🕺", "Let's go!", .sway), Sticker("cheers", "🍻", "Cheers!", .wiggle),
    Sticker("boom", "💥", "BOOM!", .pulse), Sticker("nope", "🙅", "Nope!", .spin),
  ]
}

enum StickerMedia {
  static let limit = 900_000
  static let directory = URL.applicationSupportDirectory.appending(path: "Stickers")
  static let unreadable = RoomError("Choose a readable picture, GIF or short video.")
  static let tooBig = RoomError("Choose a smaller animation under 900 KB.")

  static func valid(_ code: String) -> Bool {
    reactions.contains(code) || Sticker.all.contains { $0.id == code } || data(code) != nil
  }

  static func data(_ code: String) -> Data? {
    guard code.hasPrefix("img:"), code.utf8.count <= 4 + limit / 3 * 4,
      let bytes = Data(base64Encoded: String(code.dropFirst(4))), bytes.count <= limit,
      let source = CGImageSourceCreateWithData(bytes as CFData, nil),
      let type = CGImageSourceGetType(source) as String?,
      [UTType.png, .jpeg, .gif, .webP].contains(where: { $0.identifier == type }),
      CGImageSourceGetCount(source) > 0
    else { return nil }
    return bytes
  }

  static func duration(_ code: String) -> Double { code.hasPrefix("img:") ? 6 : 3.2 }

  // Downsample before decoding for the small tray and table, including remote animations.
  static func thumbnail(_ source: CGImageSource, _ index: Int, _ size: Int) -> UIImage? {
    let options: [CFString: Any] = [
      kCGImageSourceCreateThumbnailFromImageAlways: true,
      kCGImageSourceCreateThumbnailWithTransform: true,
      kCGImageSourceThumbnailMaxPixelSize: size,
    ]
    guard let cg = CGImageSourceCreateThumbnailAtIndex(source, index, options as CFDictionary)
    else { return nil }
    return UIImage(cgImage: cg)
  }

  static func image(_ bytes: Data, animate: Bool) -> UIImage? {
    guard let source = CGImageSourceCreateWithData(bytes as CFData, nil) else { return nil }
    let count = CGImageSourceGetCount(source)
    guard animate, count > 1 else { return thumbnail(source, 0, 160) }
    var frames = [UIImage]()
    var seconds = 0.0
    let step = (count + 59) / 60
    for i in stride(from: 0, to: count, by: step) {
      guard let frame = thumbnail(source, i, 200) else { continue }
      frames.append(frame)
      let properties = CGImageSourceCopyPropertiesAtIndex(source, i, nil) as? [CFString: Any]
      let gif = properties?[kCGImagePropertyGIFDictionary] as? [CFString: Any]
      let delay = gif?[kCGImagePropertyGIFDelayTime] as? Double ?? 0.1
      seconds += max(0.02, delay) * Double(step)
    }
    return frames.isEmpty ? nil : UIImage.animatedImage(with: frames, duration: seconds)
  }

  static func files() -> [URL] {
    let urls =
      (try? FileManager.default.contentsOfDirectory(
        at: directory,
        includingPropertiesForKeys: nil, options: .skipsHiddenFiles)) ?? []
    return urls.sorted { $0.lastPathComponent > $1.lastPathComponent }
  }

  static func save(_ url: URL) async throws {
    guard files().count < 30 else {
      throw RoomError("Remove a sticker before adding another. The limit is 30.")
    }
    let access = url.startAccessingSecurityScopedResource()
    defer { if access { url.stopAccessingSecurityScopedResource() } }
    let info = try url.resourceValues(forKeys: [.contentTypeKey, .fileSizeKey])
    let output: Data
    if info.contentType?.conforms(to: .movie) == true {
      output = try await videoGIF(url)
    } else {
      guard (info.fileSize ?? 0) <= 12 * 1024 * 1024 else {
        throw RoomError("Choose a picture under 12 MB.")
      }
      let input = try Data(contentsOf: url)
      guard let source = CGImageSourceCreateWithData(input as CFData, nil),
        let still = thumbnail(source, 0, 360)
      else { throw unreadable }
      if CGImageSourceGetCount(source) > 1, let type = CGImageSourceGetType(source) as String?,
        type == UTType.gif.identifier || type == UTType.webP.identifier
      {
        output = input
      } else {
        guard let png = still.pngData() else { throw unreadable }
        output = png
      }
    }
    guard output.count <= limit else { throw tooBig }
    try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    let key = String(Date.now.timeIntervalSince1970) + "-" + UUID().uuidString
    try output.write(to: directory.appending(path: key), options: .atomic)
  }

  static func videoGIF(_ url: URL) async throws -> Data {
    let asset = AVURLAsset(url: url)
    let duration = try await asset.load(.duration).seconds
    guard duration.isFinite, duration > 0 else { throw unreadable }
    let generator = AVAssetImageGenerator(asset: asset)
    generator.appliesPreferredTrackTransform = true
    generator.requestedTimeToleranceBefore = .zero
    generator.requestedTimeToleranceAfter = CMTime(value: 1, timescale: 15)
    for (side, fps, length) in [(240, 10, 3.0), (200, 8, 3.0), (160, 8, 2.5), (128, 6, 2.0)] {
      let buffer = NSMutableData()
      let count = max(1, Int(min(duration, length) * Double(fps)))
      generator.maximumSize = CGSize(width: side, height: side)
      guard
        let writer = CGImageDestinationCreateWithData(
          buffer, UTType.gif.identifier as CFString, count, nil)
      else { throw unreadable }
      CGImageDestinationSetProperties(
        writer, [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFLoopCount: 0]] as CFDictionary)
      let properties =
        [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFDelayTime: 1.0 / Double(fps)]]
        as CFDictionary
      for index in 0..<count {
        let frame = try await generator.image(
          at: CMTime(value: Int64(index), timescale: Int32(fps)))
        CGImageDestinationAddImage(writer, frame.image, properties)
      }
      if CGImageDestinationFinalize(writer), buffer.length <= limit { return buffer as Data }
    }
    throw tooBig
  }
}

private struct AnimatedSticker: UIViewRepresentable {
  let image: UIImage
  func makeUIView(context: Context) -> UIImageView {
    let view = UIImageView()
    view.contentMode = .scaleAspectFit
    view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
    view.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
    return view
  }
  func updateUIView(_ view: UIImageView, context: Context) {
    if view.image !== image { view.image = image }
  }
}

struct ReactionBadge: View {
  let code: String
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var image: UIImage?
  @State private var moving = false

  var body: some View {
    if let sticker = Sticker.all.first(where: { $0.id == code }) {
      let style = sticker.motion
      VStack(spacing: 3) {
        Text(sticker.emoji).font(.largeTitle)
          .rotationEffect(
            .degrees(
              style == .spin
                ? (moving ? 360 : 0)
                : [.wiggle, .sway].contains(style) && !reduceMotion ? (moving ? 16 : -16) : 0)
          )
          .offset(
            x: style == .shake && !reduceMotion ? (moving ? 5 : -5) : 0,
            y: moving && style == .bounce ? -8 : moving && style == .drop ? 5 : 0
          )
          .scaleEffect(moving && style == .pulse ? 1.25 : 1)
        Text(sticker.caption).font(.caption.bold()).foregroundStyle(Color.ink)
      }.padding(7).background(Color.ivory, in: RoundedRectangle(cornerRadius: 14))
        .onAppear {
          guard !reduceMotion else { return }
          let speed = style == .spin ? 0.9 : style == .shake ? 0.09 : 0.35
          withAnimation(.easeInOut(duration: speed).repeatForever(autoreverses: style != .spin)) {
            moving = true
          }
        }
    } else if code.hasPrefix("img:") {
      Group {
        if let image {
          AnimatedSticker(image: image).frame(width: 88, height: 88)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        } else {
          ProgressView()
        }
      }.task(id: code) {
        let animate = !reduceMotion
        image = await Task.detached {
          StickerMedia.data(code).flatMap { StickerMedia.image($0, animate: animate) }
        }.value
      }
    } else {
      Text(code).font(.largeTitle)
    }
  }
}

private struct SavedSticker: View {
  let file: URL
  let send: (String) -> Void
  @State private var thumbnail: UIImage?

  var body: some View {
    Button {
      if let bytes = try? Data(contentsOf: file) { send("img:" + bytes.base64EncodedString()) }
    } label: {
      if let thumbnail {
        Image(uiImage: thumbnail).resizable().scaledToFit().frame(height: 80)
          .clipShape(RoundedRectangle(cornerRadius: 12))
      } else {
        Image(systemName: "photo").frame(height: 80)
      }
    }
    .accessibilityLabel("Send saved sticker")
    .task(id: file) {
      thumbnail = await Task.detached { [file] in
        guard let data = try? Data(contentsOf: file) else { return nil as UIImage? }
        return StickerMedia.image(data, animate: false)
      }.value
    }
  }
}

struct ReactionTray: View {
  @EnvironmentObject private var session: Session
  @Environment(\.dismiss) private var dismiss
  @State private var tab = 0
  @State private var files = StickerMedia.files()
  @State private var importing = false
  @State private var busy = false
  @State private var removing: URL?
  @State private var error: String?

  private func send(_ code: String) {
    session.react(session.me, code)
    dismiss()
  }

  var body: some View {
    VStack(spacing: 14) {
      Picker("Reactions", selection: $tab) {
        Text("😊 Emoji").tag(0)
        Text("🎞 GIFs").tag(1)
        Text("⭐ Mine").tag(2)
      }.pickerStyle(.segmented)
      ScrollView {
        LazyVGrid(
          columns: Array(repeating: GridItem(.flexible()), count: tab == 0 ? 5 : 3), spacing: 10
        ) {
          if tab == 0 {
            ForEach(reactions, id: \.self) { e in
              Button(e) { send(e) }.font(.title).frame(height: 44)
            }
          } else if tab == 1 {
            ForEach(Sticker.all) { sticker in
              Button {
                send(sticker.id)
              } label: {
                VStack(spacing: 2) {
                  Text(sticker.emoji).font(.title)
                  Text(sticker.caption).font(.caption.bold())
                }.frame(maxWidth: .infinity, minHeight: 64).background(
                  .white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
              }.accessibilityLabel(sticker.caption)
            }
          } else {
            Button {
              importing = true
            } label: {
              VStack {
                Image(systemName: "plus")
                Text("Add")
              }
              .frame(maxWidth: .infinity, minHeight: 80).background(
                .white.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
            }.accessibilityLabel("Add").disabled(busy)
            ForEach(files, id: \.self) { file in
              SavedSticker(file: file, send: send)
                .contextMenu { Button("Remove", role: .destructive) { removing = file } }
            }
          }
        }
        if tab == 2 {
          if busy { ProgressView("Preparing sticker…").padding() }
          Text(
            files.isEmpty
              ? "Add a picture, GIF or video from Files. Videos use the first three seconds."
              : "Tap to send · Touch and hold to remove"
          )
          .font(.footnote).foregroundStyle(.secondary).padding()
        }
      }
    }.padding().padding(.top, 10)
      .fileImporter(isPresented: $importing, allowedContentTypes: [.image, .movie]) { result in
        guard case .success(let url) = result else {
          if case .failure(let problem) = result { error = problem.localizedDescription }
          return
        }
        busy = true
        Task {
          defer { busy = false }
          do {
            try await StickerMedia.save(url)
            files = StickerMedia.files()
          } catch { self.error = error.localizedDescription }
        }
      }
      .confirmationDialog(
        "Remove this sticker from this device?",
        isPresented: Binding(
          get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible,
        presenting: removing
      ) { file in
        Button("Remove", role: .destructive) {
          do {
            try FileManager.default.removeItem(at: file)
            files = StickerMedia.files()
          } catch { self.error = error.localizedDescription }
        }
      }
      .alert(
        "Sticker", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })
      ) {
        Button("OK") {}
      } message: {
        Text(error ?? "")
      }
  }
}
