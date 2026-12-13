# Guardian — Parental Safety & Device Management

Guardian is a premium, **consent-based** Android parental safety app.

**One APK for both phones** (`com.guardian.parental`, label "Guardian"):
install the same app on the parent phone and the child phone, then on first
launch choose **"I am a Parent"** or **"I am a Child"**. The choice is stored
on the device; Settings in both modes has **Switch mode** to return to the
chooser. (`:app-parent` / `:app-child` are legacy modules kept for reference;
the shipped app is `:app`.)

Both share a `:core` library (design system, Room database, security, device
providers, pairing, sync, Firebase gateway).

**No Firebase Storage / Blaze billing needed:** voice messages, screenshots,
photos/videos and gallery downloads transfer as base64 chunks through
Firestore (`file_transfers`, 8 MB cap per file; photos/screenshots compressed
to ~2 MB), and screen-share frames ride in the `sharing_sessions` doc.
Republish `backend/firebase/firestore.rules` in the Firebase console after
updating (see docs/FIREBASE_SETUP.md).

> **No stealth features.** Guardian has no hidden camera/microphone
> activation, no silent screen capture, no notification interception, and no
> deceptive disguises. Location and screen sharing are off by default, need
> explicit Android permission + an in-app toggle, show persistent indicators,
> and can be stopped by the device owner at any time.

## What's new in 1.4.0

Fixes from the v1.3.0 device test plus six essentials. **Parent Folder**
tab for every received screenshot/photo/video/voice/gallery file;
**one-way pairing** (parent code + email entered on the child phone,
anonymous child auth linked to the parent account, stable deviceId —
no duplicate Connected devices, no parent password on the child
phone); **parent-only child settings** with a parent PIN and a
**disconnect code** (hash-only sync); **website-filter** consent fix;
**in-app approvals** inbox (no system notifications); **email
verification** gate for the parent account; UI text cleanup.

Essentials: **parent PIN/biometric app lock** (configurable re-lock,
forgot-PIN via account password), **in-app update check** against
GitHub Releases (Home banner + Profile > Updates, downloads the
signed `Guardian.apk`), **child setup checklist** (10 real permission/
setting checks with Fix buttons, ticks synced to parent Devices),
**auto-delete old data** (7/30/90 days/never, default 30, both
phones, messages never deleted), **smaller APK** (R8 minify +
shrinkResources, legacy modules excluded from the build), and
**uninstall protection** (visible "Guardian protection" device admin,
parent-PIN gate in-app; Android's own admin screen cannot be
PIN-locked — see CHANGELOG).

**Firebase console steps for 1.4.0:** enable **Anonymous** sign-in
(Authentication > Sign-in method) and **republish**
`backend/firebase/firestore.rules` (Firestore > Rules > Publish).
Pairing and child-side auto-delete need both. See
[docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md) and
[CHANGELOG.md](CHANGELOG.md).

## Features

**Parent app** — splash, register/login/forgot password (local PBKDF2 account,
Firebase Auth when configured), biometric login, dashboard with device status
(ONLINE / OFFLINE / SYNCING / PERMISSION REQUIRED), battery/screen-time/app
usage/location/last-sync cards, pairing by expiring 6-digit code or QR
(generate, scan, approve, remove, revoke), device overview, location with
history + retention, screen time with daily/weekly charts and limits/bedtime,
installed apps with restriction rules, alerts, shared files (Storage Access
Framework), screen-share requests with near-live preview, real WebRTC voice calls,
remote commands with honest Pending → Completed status (call-a-number request with prefilled dialer, flashlight,
screenshot, photo/video request, open app on child, gallery browse +
download), in-app text + voice messages, personal
encrypted vault, connection manager, full settings (account, devices, privacy,
theme, language, notifications, security), privacy policy and terms.

**Child app** — friendly transparent home: connection status, connected
parent, location-sharing toggle with persistent indicator, screen time vs
limit, safety rules, permission status with grant buttons, SOS, request more
time, messages with parent, share-location-now, screen sharing via
MediaProjection (Android permission dialog + persistent notification + stop),
incoming-call screen, personal vault, settings with disconnect.

**Offline-first** — Room + DataStore + WorkManager. Cached data is labelled as
cached; events queue in `PendingSyncEvent` and sync when connectivity and
Firebase configuration allow. Outdated data is never presented as live.

**Security** — PBKDF2 password/PIN hashing with per-account salt, AES-256/GCM
vault with an Android Keystore key, biometric unlock, role-based access rules
mirrored in Firestore security rules, TLS by default, no plain-text secrets.

## Honest limitations (read this)

This repository is configured for the owner's Firebase project
(`guardian-9c5e2`); forks should attach their own `google-services.json`
(see [docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md)).

- ✅ Works fully offline/locally today: accounts, pairing records, dashboard,
  real on-device battery/usage/apps/location, messages/alerts/commands stored
  locally, vault, files, SOS recording, child screen-share capture service.
- ⏳ Activates after adding your `google-services.json`
  (see [docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md)): cross-device sync of
  messages/commands/location/status, email verification + reset emails, FCM
  push, and the transport for call media / screen-share frames (WebRTC
  signalling). Until then those actions are **queued with honest status text**
  — Guardian never fakes a successful sync, call, or command.

## Project structure

```
guardian/
├── app-parent/          Guardian Parent (com.guardian.parental)
├── app-child/           Guardian Child (com.guardian.parental.child)
├── core/                Shared library (com.guardian.core)
│   ├── designsystem/    Theme, reusable Compose components, EN/BN strings
│   ├── data/            Room entities/DAOs, DataStore prefs, repository
│   ├── security/        PBKDF2, PIN, AES/GCM vault crypto, biometrics
│   ├── device/          Battery/storage/network, UsageStats, location, apps
│   ├── pairing/         Expiring codes + QR generation
│   ├── sync/            WorkManager sync worker + scheduler
│   ├── firebase/        Guarded Firebase gateway (Auth/Firestore/FCM)
│   ├── notifications/   Guardian notification channels/alerts
│   ├── logic/           Pure screen-time/access/format logic (unit-tested)
│   ├── di/              Hilt module
│   └── ui/              Shared screens (vault, messages, connection, legal)
├── backend/
│   ├── firebase/        firestore.rules + firestore.indexes.json
│   └── functions/       sendCommand Cloud Function (auth + rate limit)
├── docs/                Firebase setup, privacy/permissions, build/release
└── .github/workflows/   CI: tests, lint, debug APKs, release on tag
```

## Tech stack

Kotlin, Jetpack Compose, Material 3, MVVM + StateFlow, Navigation Compose,
Room, DataStore, Hilt, WorkManager, Firebase (Auth, Firestore, FCM, App
Check), Play Services Location, GMS Code Scanner, ZXing. Gradle Kotlin DSL
with a version catalog (`gradle/libs.versions.toml`). compileSdk/targetSdk 35,
minSdk 26, Java 17.

## Build

```bash
# Generate the wrapper once (CI does this automatically):
gradle wrapper --gradle-version 8.9

./gradlew :core:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleRelease
```

APKs land in `app/build/outputs/apk/debug/` and
`app/build/outputs/apk/release/`. GitHub Actions builds the debug APK
(`Guardian-debug.apk`, unminified) and the signed release APK
(`Guardian.apk`, R8-minified) on every push to `main`; pushing a `v*`
tag creates a GitHub Release with both. `:app-parent`/`:app-child`
are legacy folders, excluded from `settings.gradle.kts`. See [docs/BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md)
for signing and Play submission notes.

## Docs

- [Firebase setup](docs/FIREBASE_SETUP.md)
- [Privacy & permissions](docs/PRIVACY_AND_PERMISSIONS.md)
- [Build & release](docs/BUILD_AND_RELEASE.md)
- [Changelog](CHANGELOG.md)
