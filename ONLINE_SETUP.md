# Setting up online play (Firebase)

Offline play works without any of this. Online play ("Play with friends") needs a free
Firebase project. You do these steps once, with your own Google account.

## 1. Create the Firebase project

1. Open https://console.firebase.google.com and click **Create a project**.
   Name it e.g. `hearts-game`. Google Analytics is optional; you can turn it off.
2. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable → Save.**
   Players sign in anonymously; nobody needs an account.
3. **Build → Realtime Database → Create database.** Pick a location near you and
   **Start in locked mode** (the rules below open exactly what the game needs).

## 2. Add the Android app

1. In **Project settings → General → Your apps**, click the **Android** icon.
2. Package name: `com.example.hearts` (it must match `applicationId` in `app/build.gradle.kts`).
3. Click **Register app**, then **Download google-services.json**.
4. Put the file in the `app` folder:
   `C:\Users\Zaryab\AndroidStudioProjects\Hearts\app\google-services.json`
   (Do step 1.3 first, so the file includes your database address.)
5. In Android Studio: **File → Sync Project with Gradle Files**, then run the app.
   The build picks up the file automatically.

## 3. Deploy the database rules and the invite page

The `firebase` folder holds the security rules and the small web page that invite links open.

```powershell
npm install -g firebase-tools
firebase login
cd C:\Users\Zaryab\AndroidStudioProjects\Hearts\firebase
firebase deploy --only database,hosting
```

(`firebase/.firebaserc` already points at the `hearts-game-bcbff` project.)

Invite links then look like `https://<your-project-id>.web.app/join/K7QM2X`. The page shows
the code and an **Open in Hearts** button that opens the app with the code filled in.

## How it works

- **Create a room** gives a unique 6-character code. **Share invite** sends the code and link
  through any app (WhatsApp, SMS, …). Friends tap the link, or enter the code under **Have a code?**
- Up to 4 people per room. When the host taps **Start game**, bots take any empty seats.
- The host's phone runs the game and the bots; the others send their moves to it.

## Known limits (fine for friends, worth fixing before a public release)

- **Hands are visible in the database.** A technically minded player could read others' cards.
  The fix is moving the game logic to Cloud Functions so each player only receives their own hand.
- **The host must stay in the app.** If the host leaves, the room closes. If the host's app is
  killed mid-game, reopening it and rejoining the same code resumes from the last saved state.
- **A guest who drops out mid-game** stalls the table on their turn until they rejoin with the code.
- **Old rooms are not cleaned up automatically.** They're tiny; a scheduled cleanup can come later.
