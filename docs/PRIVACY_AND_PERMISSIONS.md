# Privacy & permissions

Guardian is consent-based. This document maps every permission to its purpose
and the user control that governs it.

## Principles
- No stealth/hidden monitoring, hidden camera/microphone, silent screen
  capture, notification interception, or deceptive disguises.
- Sharing features are **off by default**, require the Android permission
  **and** an in-app toggle, show persistent indicators, and stop immediately
  when turned off or revoked.
- Pairing requires approval on **both** devices; codes expire in 10 minutes.
- Revoked devices lose access immediately (enforced in Firestore rules).
- The personal vault is local-only, AES/GCM-encrypted with an Android
  Keystore key, and never uploaded automatically.
- Cached/offline data is labelled as such; nothing stale is shown as live.

## Permissions

| Permission | App | Purpose | User control |
| --- | --- | --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | both | Sync, connection status | Cloud-sync toggle pauses optional sync |
| `POST_NOTIFICATIONS` | both | Guardian safety alerts, sharing indicator | Runtime permission + settings toggle |
| `ACCESS_FINE/COARSE_LOCATION` | both | Consent-based location sharing | Runtime permission + in-app sharing toggle |
| `PACKAGE_USAGE_STATS` | both | Real screen-time/app usage via UsageStatsManager | Granted manually in Android Settings; Guardian links there |
| `CAMERA`, `RECORD_AUDIO` | both | Voice/video calls; QR scanning uses GMS scanner | Runtime permission; only active during accepted calls |
| `USE_BIOMETRIC` | both | Biometric login / vault unlock | Settings toggle, verified by a prompt when enabling |
| `VIBRATE` | both | Alert feedback | System settings |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | child | Screen-share capture with persistent notification | Started only after MediaProjection consent dialog; stop button + notification action |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` (API 33+), `READ_EXTERNAL_STORAGE` (≤32) | both | Child gallery index (metadata + thumbnails) after child grants permission and taps "Share gallery index"; originals upload only for items the parent requests | Runtime permission in Child app; revoke anytime in Android Settings |
| `CAMERA` (flash) | child | Flashlight remote/local toggle | Visible notification while on; stop in Child app |
| `MODIFY_AUDIO_SETTINGS` | both | WebRTC call audio routing | Only during accepted calls |

Gallery access is permission-gated and index-only until a specific original
is requested; shared files still use the Storage Access Framework. Guardian does not query all installed packages (launcher
apps only, via `<queries>`), and cannot silently toggle Wi-Fi/mobile data —
the connection toggle only pauses Guardian's own cloud sync.

## Data handling
- Local: Room database + DataStore in the app sandbox; passwords/PINs stored
  only as salted PBKDF2 hashes; vault files AES/GCM with a Keystore key.
- Cloud (only when the owner configures Firebase): Firestore documents carry
  `ownerUid`/`deviceId`; security rules allow owner-only access and re-check
  pairing validity on every device-scoped operation. Temporary pairing codes
  expire; command creation is rate-limited in Cloud Functions.
- Retention: location history retention is configurable (1–90 days) and old
  records are deleted automatically.
- Deletion: removing/revoking a device, deleting shared/vault files, and
  clearing app data remove the corresponding local data.

## Platform limitations (honest list)
- App restriction rules are stored and synced; hard enforcement needs Android
  parental-control mechanisms (e.g. supervised-device / DevicePolicyManager
  enrollment) and is not silently applied.
- Cross-device live data, push, call media and screen-share frame transport
  require the owner's Firebase configuration (see FIREBASE_SETUP.md); until
  then actions queue locally with clear status.

## v1.2.0 remote actions — consent model
- Flashlight / open-app / alert / message / reminder: visible notification on
  the child device (open-app may need a tap on that notification).
- Screenshot, photo, video, screen share, call: approval dialog on the child
  device first; screenshot/screen-share also need Android's MediaProjection
  dialog every session; camera opens visibly via the system camera app.
- Gallery: nothing is read until the child grants media permission and shares
  the index; downloads upload only the requested item.
- Voice messages record only while the user records in the chat.
