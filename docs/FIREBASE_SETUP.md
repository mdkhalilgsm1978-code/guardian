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
- `google-services.json` is not a secret and is committed (`app/`,
  `app-parent/`, `app-child/`) so CI can build; each owner should still use
  their own Firebase project.
- Call media / screen-share frame transport additionally needs a WebRTC
  signalling channel (Firestore `sharing_sessions` is reserved for this) and a
  TURN server for production use.

## 7. v1.2.0: republish Firestore rules (Storage NOT required)

Screenshot/photo/video/gallery downloads and voice messages transfer as
base64 chunks through Firestore (`file_transfers/{id}` + `chunks`
subcollection), and screen-share frames are a base64 field on the
`sharing_sessions` doc. **Firebase Storage is not used and the paid Blaze
plan is not needed.** File cap: **8 MB per file** (photos/screenshots are
compressed to ~2 MB first); larger videos/gallery files fail with a clear
in-app message.

1. **Firestore Database → Rules**: paste the updated
   `backend/firebase/firestore.rules` (adds `gallery_items`, `synced_apps`,
   `calls` + ICE candidate subcollections, `file_transfers` + `chunks`)
   → Publish.
2. `app/google-services.json` is committed to the repo (Firebase Android
   config is not a secret; data is protected by Auth + Firestore rules),
   so CI builds work without extra secrets.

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

## 9. v1.4.0: anonymous child auth + republish rules (required)

Pairing changed in v1.4.0: the child phone signs in **anonymously**
(no parent password on the child phone) and links to the parent
account via `device_links/{childUid}` after entering the parent email
+ 6-digit code. Two console steps are required, once:

1. **Authentication > Sign-in method > Anonymous > Enable.**
   (Email/Password stays enabled for the parent account, which also
   gets a real email-verification link on register/login.)
2. **Firestore Database > Rules:** paste the updated
   `backend/firebase/firestore.rules` and **Publish**. This covers
   `pairing_codes`, `pairing_requests`, `device_links`,
   `device_pairs`, parent-only `safety_rules/remote_config`
   (disconnect-code hash + retention), the setup checklist inside
   `device_status/{deviceId}.checklist`, and `file_transfers` delete
   = canAccess so auto-delete retention can run on the child phone.

No new collections and no Firebase Storage/Blaze are needed for the
v1.4.0 essentials (app lock, update check, checklist, auto-delete,
uninstall protection are on-device or reuse the collections above).
