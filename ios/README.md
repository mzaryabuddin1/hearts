# Hearts for iOS

Open `Hearts.xcodeproj` in Xcode, select **Hearts** and an iPhone or iPad running iOS 17 or later, then press Run. Xcode resolves Firebase via Swift Package Manager on the first build. For a physical device, select your development team under Signing & Capabilities.

**Play offline vs bots** deals a four-player hand. Use **New game** to pick 3–6 seats and change the rules. Tap three cards and confirm the pass. Tap a playable card to play it, or tap early to queue it once the lead suit is known. The clock icon shows the last trick.

## Play with friends

1. In the same Firebase project used by Android, register an Apple app with bundle ID `com.mzaryabuddin1.hearts` or your chosen replacement.
2. Follow the shared [Firebase setup](../ONLINE_SETUP.md) for anonymous authentication, Realtime Database and rules. Download the Apple configuration after creating the database.
3. Save `GoogleService-Info.plist` in `ios/Hearts/`. From `ios/`, run `xcodegen generate` to include the file, or add it to the Hearts target in Xcode. Keep the plist private and out of Git. Check that it contains DATABASE_URL.
4. Create a room and share its code. Guests can enter the code, paste the hosted invitation URL, or open the included `hearts://join/ABC234` link. The original hosted page’s launch button targets Android. No hosting changes are required for manual joining.
5. Start with 3–6 players or fill to four with bots. Keep the host connected. Human turns time out after 30 seconds plus a short grace period. Rejoin with the same code and anonymous account after an interruption.

As on Android, the shared room contains all hands and the host runs the rules. Use trusted groups. Leaving as host closes the room. Guests leaving during a hand can stall passing.

## Verification

Use Product → Test or run from this directory with an installed simulator.

```sh
xcodebuild -project Hearts.xcodeproj -scheme Hearts -destination 'platform=iOS Simulator,name=iPhone 17 Pro,OS=26.1' -parallel-testing-enabled NO test
```

Engine tests cover game completion, legal moves, scoring, and Android JSON defaults. The UI test deals and passes cards, checks the live table, and starts a six-player game. To check cross-platform play with a configured project, host on each platform in turn and verify joining, passing, playing, reactions, host advancement and rejoining on the other device.

The source logo is in [Hearts/Assets.xcassets/Logo.imageset/Logo.png](Hearts/Assets.xcassets/Logo.imageset/Logo.png). The opaque 1024-pixel app icon is in the asset catalog. The checked-in project is generated from [project.yml](project.yml).
