# Build & release

## Requirements
- JDK 17, Android SDK 35, Gradle 8.9 (wrapper generated on first use).

## Local build
```bash
gradle wrapper --gradle-version 8.9   # once; CI does this automatically
./gradlew :core:testDebugUnitTest :app-parent:testDebugUnitTest :app-child:testDebugUnitTest
./gradlew lintDebug
./gradlew :app-parent:assembleDebug :app-child:assembleDebug
```
Outputs:
- `app-parent/build/outputs/apk/debug/app-parent-debug.apk`
- `app-child/build/outputs/apk/debug/app-child-debug.apk`

## CI (GitHub Actions)
`.github/workflows/android.yml` runs on pushes/PRs to `main`, manual dispatch,
and `v*` tags: JDK 17 → Gradle 8.9 → wrapper → unit tests → lint → debug APKs
→ artifacts (`Guardian-Parent-debug.apk`, `Guardian-Child-debug.apk`). On a
`v*` tag it also creates a GitHub Release with both APKs.

To release: bump `versionCode`/`versionName` in both app `build.gradle.kts`
files, commit, then tag:
```bash
git tag v1.0.0 && git push origin v1.0.0
```

## Release signing
`assembleRelease` uses a real keystore when these environment variables are
set, and falls back to the debug key otherwise (installable for testing —
**never** ship a debug-signed build to Google Play):

| Variable | Meaning |
| --- | --- |
| `KEYSTORE_PATH` | Path to the `.jks`/`.keystore` file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias (default `upload`) |
| `KEY_PASSWORD` | Key password |

In CI, store the keystore as a base64 secret, decode it to a temp file, and
export the variables above. Keep one permanent upload key per app and back it
up securely; losing it blocks Play updates.

## Google Play notes
- Build app bundles for Play: `./gradlew :app-parent:bundleRelease :app-child:bundleRelease`.
- Complete the Data Safety form honestly: location (only when sharing is on),
  app activity/usage, messages, and files the user selects; vault data stays
  on-device. Declare the parental-control purpose and prominent in-app
  disclosure/consent flows.
- `PACKAGE_USAGE_STATS`, foreground-service media projection, and location
  permissions need Play policy declarations with clear justification videos.
- Add your Firebase configuration before submitting a cloud-enabled build
  (see FIREBASE_SETUP.md), and test on real devices: pairing, permission
  denial paths, offline queueing, screen-share start/stop, SOS, vault
  lock/unlock, and revoke behaviour.
