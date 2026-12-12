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
