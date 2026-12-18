# Changelog

## 1.7.0 — Exact design match (versionCode 14)
- Every screen rebuilt to the uploaded Safenest design files
  (25 artboards): Splash, Login, Create account, Forgot, Home,
  Home empty, Home dark, Devices, Shared, Shared empty, Profile,
  Children, Activity log, Edit profile, Update, Pairing, App rules,
  Bedtime, Safe zones, Reports, Alerts, Ask/Sign-out/Unpair/Limit
  sheets. Tokens: bg #F4F8F7, teal #0F766E/#0B4F4A, mint #DDF1EE,
  orange #F59E0B, 5-tab bottom nav with Alerts.
- New App rules + Bedtime screens and Daily limit sheet, wired to
  real app-block/schedule/limit rules. No fake controls: design
  items without backend (Google sign-in, lock-screen command,
  per-day bedtime, school/weekend limits, co-parent invite,
  delete account) omitted or honest info sheets.
- 1.6.2 (versionCode 13): in-app logo file renamed safenest_logo
  so the new teal logo ships in the APK (old blue logo removed).

## 1.6.1 — Safenest UI audit (versionCode 12)
- Mode chooser + splash: dark hero/gradient removed, light warm
  background, new teal logo, Safenest name/tagline, white 24dp
  choice cards (Parent teal, Child outlined).
- Auth (Login/Create/Forgot/Verify) headers match design
  (Welcome back / Create your account / Reset your password),
  20dp padding, 18dp inputs.
- Every Parent + Child screen audited vs design: 20dp screen
  padding, 24dp cards/dialogs/sheets, 18dp inputs, mint/teal/orange
  badges, child bottom nav matches parent, legal text renamed
  Safenest, old purple shield drawable recolored teal/orange.

## 1.6.0 — Safenest (versionCode 11)
- Renamed user-facing branding Guardian -> Safenest (launcher label,
  headers, notifications, dialogs); package and signing unchanged.
- Full UI update from Safenest design: deep teal #0B4F4A/#0F766E,
  mint, warm off-white #FAF9F5, orange-heart accent, dark theme,
  24dp cards, 18dp buttons, Inter-style typography.
- New logo (teal shield, family, orange heart): launcher icons all
  densities + adaptive foreground padded, in-app logo replaced.
- Bottom nav Home/Devices/Shared/Profile; Folder renamed Shared.
- New screens: Children, Activity log, Edit profile, App update,
  first-run welcome, sign-out/unpair/ask-to-share/screen-time sheets
  — all wired to existing real data, honest empty states.

## 1.5.1 — Clean empty states + profile (versionCode 10)
- No paired device: Folder, Gallery and Apps are completely empty;
  legacy cached media/gallery/synced-apps purged (paired-but-offline
  device keeps its files; only unlink/revoke/no-pair purges). Flows
  filter strictly to the active paired device.
- Update check: short "Up to date" / "Update available" only; rate
  limits silent, no raw errors or URLs.
- Home header: name full line on top, greeting below.
- Parent and Child name + photo edit (pick image, stored, synced
  display on both phones).
- Email verification refreshes on resume/button; Verified state
  shown, Send hidden once verified.
- Dedupe UI: single Pair button, clean centered Devices empty state,
  Connection duplicates removed (sync controls live once in Profile),
  Privacy/Terms buttons below Sign out. Layout/spacing pass, long
  text removed.

## 1.5.0 — Major redesign + fixes (versionCode 9)
- New design: deep-teal/indigo palette, rounded icons, uniform
  buttons/cards/spacing, short labels only. FAQ/support and long
  explanatory text removed app-wide; no own-device info shown.
- No device connected: remote features show off/unknown and command
  buttons are disabled until a device is online.
- Pending requests expire after 10 seconds without acknowledgement
  (processing/uploading is never cut); Clear also clears pending;
  old pending is cleaned on open.
- Screenshot/photo/video: no full-screen timer/stop screen. Minimal
  silent notification only; auto-approve ON means no app
  notification (Android's own camera/consent indicators remain).
  Front/back camera choice for photo and video.
- Child apps list: uniform rows with only an Open button; Open
  launches the app on the child and starts live screen share with
  sound (playback capture/mic where Android allows) to the parent.
- Folder media is deleted when the device disconnects.
- Call audio fixed (audio routing before connect, signaling races,
  ICE dedupe, TURN fallback).
- Reconnect after disconnect fixed: re-pairing unhides the device
  and repairs stranded pairs. NOTE: republish
  backend/firebase/firestore.rules in the Firebase console.
- Keeps 1.4.2 battery checklist + drain fixes.

## 1.4.2 — Battery optimization tick (Realme) + battery drain (versionCode 8)
- Setup checklist "Battery optimization off" now actually completes on
  Realme/Oppo: Fix opens the Android battery-optimization list first
  (the per-app request intent landed on Realme "Battery details",
  where "No restrictions" never sets the whitelist, so the tick never
  came), with the request intent as fallback. Item text explains
  Realme/Oppo: No restrictions + Background autostart ON. If the
  system check still reads false, an "I did this" button stores a
  manual confirmation (prefs) that counts as done and syncs to the
  parent honestly labelled "confirmed on child phone" — never shown
  as system-verified. Same list-first order in Child Settings.
- Battery drain audit (Guardian showed 52.83% battery use) and cuts,
  keeping instant commands via the Firestore command listener:
  * Child phone no longer keeps live listeners on parent-only
    collections (location_shares, device_status echo, gallery_items
    with base64 thumbnails, synced_apps, sharing_sessions with base64
    screen frames) — it keeps commands, calls, messages,
    notifications, safety_rules only.
  * App-list sync (up to 200 Firestore doc writes) only uploads when
    the list changed (hash in prefs) or once a day; identical
    checklist ticks are no longer re-written on every screen resume.
  * Status+apps publish throttle 5 -> 15 minutes.
  * Child UI 1-minute safety loop runs only while the UI is
    foreground (the service loop covers background); lock ticker
    30s -> 60s.
  * Service periodic checks: 5 min screen-on, 15 min screen-off.
  * Location history/geofence fetch 10 -> 30 min, history record
    15 -> 30 min, reusing a recent cached fix instead of powering
    location hardware each cycle (parent-requested location is
    still a fresh fix). New-app scan 15 -> 60 min in background
    (still forced on app open); app-block usage scan 4 -> 10 min.
  * Website-filter DNS forward pool 4 -> 2 threads (blocking TUN
    read was already idle-friendly; WakeLock was already
    command-only with timeout+release; screen-share frames only
    run during a visible session).
- Trade-off, honestly: geofence enter/exit and new-app alerts can now
  lag up to ~30/~60 minutes in the background (instant on app open);
  commands, calls, messages and SOS are unchanged/instant.

## 1.4.1 — Duplicate devices + silent delete (versionCode 7)
- Devices list auto-dedupes: legacy duplicates (same model+name as a
  newer/online device, long-offline) are auto-hidden persistently;
  active child auto-switches to the online/newest device.
- Unlink/revoke/Folder delete always succeed locally and persist;
  cloud cleanup is best-effort, owned-docs only, silent with a quiet
  retry queue — no more raw PERMISSION_DENIED banner (legacy docs with
  missing/foreign ownerUid are skipped; rules unchanged, still
  owner-only delete).
- Devices UI compact: setup checklist collapsed (tap Show), plus a
  "Clean old devices" button when hidden duplicates exist.
- Notifications stay read/deleted: stable alert ids (local row = cloud
  doc), read flag synced to cloud (isRead/readAtMillis), read/deleted
  id sets persisted on-device so listeners never resurrect them,
  opening Notifications marks shown alerts read, per-item delete +
  Clear all, accurate unread badge, legacy duplicates collapsed.
- Command history no longer stays forever: per-item delete + Clear
  history (completed/failed), viewing Commands/Folder marks results
  seen and seen results leave history on next launch, failed commands
  auto-expire after 24h, deleted ids persisted so the cloud listener
  never resurrects them (cloud delete best-effort/silent). Pending/
  Processing never auto-deleted; Folder media unaffected.
- Mode switch never traps: visible "Switch mode" on Child home, setup
  and settings; unpaired switches freely (no code asked), paired needs
  the parent disconnect code; mode chooser has Back to previous mode
  (button + system back). No clearing app data, ever.

## 1.4.0 — Fixes + Folder + pairing + essentials (versionCode 6)

### Firebase console steps (required, do these once)
1. **Authentication > Sign-in method > Anonymous: Enable.** Child phones
   now sign in anonymously and link to the parent account — pairing
   fails without this.
2. **Firestore Database > Rules:** paste the updated
   `backend/firebase/firestore.rules` and **Publish** (device_links,
   pairing_codes/requests, remote_config, checklist in device_status,
   file_transfers delete for auto-delete). Email/Password sign-in stays
   enabled for the parent account.
3. No Firebase Storage / Blaze needed (unchanged): files move as
   Firestore chunks, 8 MB cap.

### Fixes from the v1.3.0 device test
- **Parent Folder**: every received screenshot/photo/video/voice/gallery
  file lands in a Folder tab (grouped, preview, download, delete),
  merged from `file_transfers` + command results, deduped by fileId.
- **Camera/screenshot auto-approve fixed**: auto-approved photo/video
  opens the visible in-app camera with countdown; stale requests expire
  visibly instead of firing hours later; results upload and appear in
  the Folder. Screenshot still needs Android's capture consent.
- **Pairing rebuilt, one-way**: parent generates a 6-digit code; child
  enters parent email + code (no parent password on the child phone,
  no reverse code). Child auth is anonymous, linked via
  `device_links/{childUid}`; stable deviceId, so the same phone never
  shows as multiple Connected devices. Parent auto-approves valid
  requests; revoke cuts the child off immediately.
- **Parent-only settings**: child settings are controlled from the
  parent phone (synced `safety_rules/remote_config`); changing them on
  the child phone needs the parent PIN. **Disconnect code**: parent
  generates a 6-digit code (only its PBKDF2 hash syncs); child needs it
  to disconnect or switch mode.
- **Website filter fix**: turning the filter on no longer needs a PIN
  first; VPN consent flow + retry button; desired state survives
  restarts and parent remote enable prompts the child in-app.
- **Approvals in-app only**: parent requests wait in the child Home
  Approvals inbox (badge + dialog) — no system notifications for
  approvals. Calls/dial requests still wake the phone.
- **Email verification**: parent register/login sends a real Firebase
  verification link; a blocking screen waits for "I verified"
  (resend + sign out). No fake OTP.
- **UI text cleanup**: clipped/hidden labels fixed across parent and
  child screens; version strings read from the installed build.

### Essentials (Part D)
- **Parent PIN/biometric lock**: set/change/remove in Profile >
  Security (PBKDF2 hash+salt, separate from vault PIN and disconnect
  code). Locks on app open and after a configurable background time
  (immediately/1/2/5/15 min/never; default 2). Fingerprint/face unlock
  when enabled + enrolled. Forgot PIN = account-password check
  (Firebase reauth, local account fallback), then set a new PIN.
  Child mode is unaffected.
- **In-app update check**: GitHub Releases API (public, no token),
  checked at most daily + manual "Check update" in Profile > Updates.
  Newer release shows a Home banner (dismissible per version);
  Download opens the signed `Guardian.apk` asset in the browser.
  Automatic failures are silent; manual failures show the reason.
- **Setup checklist (child)**: notifications, location, usage access,
  camera, microphone, photos/videos, battery-optimization exemption,
  background connection, filter VPN running, uninstall protection —
  each a real Android check with a Fix button (permission request or
  correct system settings). Ticks sync in
  `device_status/{deviceId}.checklist`; parent Devices shows them.
  Entry points: child Setup, Home > Permissions, Settings.
- **Auto-delete old data**: parent setting 7/30/90 days/never
  (default 30), synced to the child via remote_config. Daily
  WorkManager job + throttled on-open cleanup deletes old location
  history, Folder `file_transfers`+chunks and alerts (local + cloud)
  on both phones, with counts in Settings > Privacy and logcat.
  **Messages are never auto-deleted** (very old voice-message audio,
  being a Folder file, can expire). Rules change: file_transfers
  delete is now canAccess so the child side can clean up — republish
  rules (above).
- **Smaller APK**: release R8 `minifyEnabled` + `shrinkResources`
  with conservative keeps (Firebase/Hilt/WebRTC/Compose/Room/data
  classes) in `app/proguard-rules.pro` + `core/consumer-rules.pro`;
  legacy `:app-parent`/`:app-child` removed from
  `settings.gradle.kts` (folders kept, CI builds `:core`+`:app`);
  duplicate app-module `guardian_logo.png` removed (core copy is the
  one used). **R8 risk**: first minified build must be smoke-tested
  on a phone (login, pairing, Folder, call, filter) — if anything
  breaks, the debug APK in the same release is unminified.
- **Uninstall protection**: visible device admin "Guardian
  protection" (minimal policies, no wipe/lock/hide). Consent prompt
  in the setup checklist + child Settings; deactivating from Guardian
  needs the parent PIN first. Honest limit: Android's own device-admin
  screen cannot be PIN-locked by any app, so someone holding the
  phone can still deactivate it there — this makes removal harder,
  not impossible.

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
