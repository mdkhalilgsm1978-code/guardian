# Firebase setup

Guardian works in local/offline mode without Firebase. To enable cross-device
sync (messages, commands, location, device status), email verification/reset,
and FCM push, connect your own Firebase project:

## 1. Create the Firebase project
1. Go to the [Firebase Console](https://console.firebase.google.com/) and create a project (e.g. `guardian`).
2. Add **two Android apps** to the project:
   - `com.guardian.parental` (Guardian Parent)
   - `com.guardian.parental.child` (Guardian Child)
3. Download `google-services.json` (it contains both apps).

## 2. Add the config file
Place `google-services.json` in **both** `app-parent/` and `app-child/`.
It is git-ignored on purpose — do not commit it. In CI, decode it from a
repository secret before building if you want cloud-enabled builds.

Then enable the Google Services Gradle plugin:
- Add `googleServices = "4.4.2"` to `gradle/libs.versions.toml` versions,
  a plugin entry `google-services = { id = "com.google.gms.google-services", version.ref = "googleServices" }`,
  `alias(libs.plugins.google.services) apply false` in the root `build.gradle.kts`,
  and `alias(libs.plugins.google.services)` in both app modules.

Guardian's `FirebaseGateway` detects the configuration at runtime
(`FirebaseApp.initializeApp(...) != null`). No code changes are needed —
`isConfigured` flips to true and auth/Firestore/FCM calls start working.

## 3. Enable services
- **Authentication** → Email/Password sign-in.
- **Cloud Firestore** → create database (production mode).
- **Cloud Messaging** → enabled by default.
- **App Check** → register Play Integrity for both apps (the
  `firebase-appcheck-playintegrity` dependency is already included).

## 4. Deploy security rules and indexes
```bash
firebase deploy --only firestore:rules,firestore:indexes
```
using `backend/firebase/firestore.rules` and
`backend/firebase/firestore.indexes.json` (point `firebase.json` at them, or
paste the rules into the console). The rules enforce owner-only access,
approved/unexpired pairing, and immediate loss of access on revoke.

## 5. Deploy Cloud Functions (optional but recommended)
```bash
cd backend/functions
npm install
firebase deploy --only functions
```
`sendCommand` requires authentication, verifies a valid device pair, and
rate-limits commands to 30/user/hour.

## 6. Data model
Collections: `users`, `devices`, `device_pairs`, `device_status`,
`location_shares`, `screen_time`, `app_usage`, `guardian_messages`,
`notifications`, `safety_rules`, `remote_commands`, `sharing_sessions`,
`pending_sync_events`. Every document carries `ownerUid` (and `deviceId` where
relevant) for the security rules.

## Notes
- Never commit service-account keys or other private credentials.
- `google-services.json` itself is not a secret, but this repo keeps it out of
  git so each owner uses their own project.
- Call media / screen-share frame transport additionally needs a WebRTC
  signalling channel (Firestore `sharing_sessions` is reserved for this) and a
  TURN server for production use.

## 7. v1.2.0: enable Storage + republish rules (required for new features)

Screenshot/photo/video/gallery downloads, voice messages and screen-share
frames use **Firebase Storage**:

1. Firebase console → **Build → Storage → Get started** (production mode,
   same region as Firestore if offered).
2. **Storage → Rules**: paste `backend/firebase/storage.rules` → Publish.
3. **Firestore Database → Rules**: paste the updated
   `backend/firebase/firestore.rules` (adds `gallery_items`, `synced_apps`,
   `calls` + ICE candidate subcollections) → Publish.

Without step 1, uploads fail with a clear in-app message telling you to
enable Storage; everything else keeps working.


## 8. Background connection & FCM wake-up (v1.2.0)

- Child mode runs a foreground service with a minimal silent "Guardian"
  notification (Android requires it; it cannot be hidden). It keeps the
  Firestore command listener alive with the screen off. The child can turn
  it off in Settings > Background connection (then requests arrive only
  when the app is open / ~15-minute WorkManager check).
- The app contains only the FCM *receiving* side. Sending FCM needs the
  `sendCommand` Cloud Function (deploy `backend/functions`); never embed a
  server key in the app. The child publishes its FCM token in
  `device_status/{deviceId}.fcmToken`.
- For reliable screen-off delivery on the child phone: allow ignoring
  battery optimizations and (Android 14+) full-screen notifications for
  Guardian — buttons are in Child Settings > Background connection.
