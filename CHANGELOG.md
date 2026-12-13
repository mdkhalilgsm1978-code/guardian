# Changelog

## 1.2.0 — Live sync + remote tools (consent-based)
- **Call a number request**: parent sends a number (or one-tap "Call me"); child phone wakes with a Call/Decline dialog and the dialer opens prefilled — the child presses Call themselves, never silent dialing.
- **Receive side built**: Firestore snapshot listeners merge messages, commands, alerts, locations, device status, gallery index, synced apps, screen-share frames and call signals into Room on both apps. Child app now signs in with the parent account during pairing so sync actually flows.
- **Flashlight**: parent turns child flashlight on/off remotely (visible notification + stop in Child app); child local toggle.
- **Screenshot**: parent requests, child approves + accepts Android's MediaProjection dialog, one frame transfers through Firestore chunks and appears in Parent with download.
- **Open apps**: child syncs its launcher app list; parent taps "Open on child" — app opens visibly with a notification (tap-to-open notification if Android blocks background start).
- **Gallery browse + download**: after the child grants media permission and shares the gallery index (metadata + thumbnails only), parent browses images/videos and downloads originals on request (child uploads the specific file; >8 MB refused with a clear message).
- **Photo/video request**: child approves, visible system camera opens, capture transfers through Firestore chunks (photos compressed to ~2 MB, videos capped at 8 MB), parent previews/downloads.
- **Voice messages**: record (max 60s, only on button press), send, receive live, play/pause in chat.
- **Screen sharing**: near-live frames (~1 fps, JPEG base64 in the sharing_sessions Firestore doc) shown in Parent; persistent child notification + stop.
- **Voice calls**: real WebRTC audio with Firestore signaling + STUN; mic only after accept; CONNECTED only when ICE connects. Networks needing TURN may fail honestly.
- **No Firebase Storage / Blaze billing needed**: voice, screenshot, photo/video and gallery files transfer as base64 chunks through Firestore `file_transfers` (8 MB cap per file, clear in-app message over the cap). Firestore rules updated (gallery_items, synced_apps, calls, file_transfers + chunks) — **republish Firestore rules in the console** (docs/FIREBASE_SETUP.md). `app/google-services.json` is committed so CI can build.
- DB version 2 (destructive migration: local cache resets, cloud data re-syncs).

## 1.0.0 — Initial release
- Guardian Parent (`com.guardian.parental`) and Guardian Child (`com.guardian.parental.child`) apps sharing a `:core` library.
- Premium dark/light Material 3 design system with the Guardian palette.
- Local accounts (salted PBKDF2), biometric login, PIN-protected encrypted vault (AES/GCM, Android Keystore).
- Consent-based pairing with expiring 6-digit codes and QR (generate, scan, approve, revoke, remove).
- Real on-device data: battery/storage/network, UsageStats screen time and per-app usage, installed launcher apps, Fused Location when permitted and sharing is on.
- Messages, safety alerts, remote commands (Pending until confirmed), shared files via Storage Access Framework, SOS, screen-time requests.
- Child screen sharing via MediaProjection with persistent notification and stop action.
- Offline-first Room + DataStore + WorkManager sync queue.
- Firebase-ready: Auth/Firestore/FCM/App Check dependencies and a guarded gateway; activates when the owner's `google-services.json` is added (see docs/FIREBASE_SETUP.md).
- Firestore security rules, indexes, and a rate-limited `sendCommand` Cloud Function.
- GitHub Actions CI: unit tests, lint, debug APKs for both apps, release on tag.
