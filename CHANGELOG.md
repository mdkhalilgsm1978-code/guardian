# Changelog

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
