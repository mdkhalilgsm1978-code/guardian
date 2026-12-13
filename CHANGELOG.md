# Changelog

## 1.3.0 — Premium UI + safety-rule cloud sync (versionCode 4)
- **Premium design system**: new blue/navy palette (primary `#2563EB`, dark navy `#0B1220`, light background `#F4F7FC`), full light + dark Material 3 schemes, bold headlines / semibold titles, 20dp cards with 1dp borders and subtle shadow, 14dp buttons, status pills. All existing components restyled (same names/signatures); new components: `StatusPill`, `CommandStatusPill` (Pending/Sent/Processing orange, Completed green, Failed red), `SectionHeader`, `QuickControlCard`, `ProgressRing`, `BarChart`, `AvatarInitial`, `SettingRow`.
- **Theme choice**: System default / Light / Dark (`themeMode` preference; the legacy dark-mode toggle still works and stays in sync). Mode chooser and splash restyled with the navy hero.
- **English + Bangla strings**: `GuardianStrings.t(lang, key)` table (83 keys: navigation, dashboard, settings, child home) with English/key fallback. Screens adopt it gradually — not every label is translated yet.
- **Safety rules & config now sync**: editing a rule pushes it to the Firestore `safety_rules` collection and the other phone applies it live (no echo loop). Last write wins; rule values are stored as strings. Alerts continue to use the existing `notifications` collection — no new collections. `firestore.rules` header/comments updated and `safety_rules` write rules tightened (ownerUid immutable) — **republish the rules in the Firebase console**; sync also works with the previous rules, which already allowed owner-only `safety_rules`.
- **New preferences** for upcoming features: notification sound/vibration, active device, known-apps set (new-app detection), last low-battery alert day, geofence state, location-history toggle (default on), web-filter VPN toggle (default off).
- Honest limitations: no new dependencies; rule sync needs both phones signed in to the same Firebase account (as before) and is last-write-wins with no conflict UI; seeded default rules only sync after they are first edited.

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
