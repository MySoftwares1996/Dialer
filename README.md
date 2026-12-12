# Dialer

A **React Native** Android phone app (bare React Native 0.76, TypeScript, Hermes; no Expo or WebView) that can
become the device's **default dialer**, with **over-the-air updates** delivered through GitHub Releases.

The UI is React Native. The parts Android only allows in native code (the `InCallService` call engine,
default-dialer role, recording service, notifications and the APK installer) are Kotlin and talk to
JavaScript through one native module, `Dialer`.

> Default-dialer is Android-only: iOS does not let third-party apps replace the system Phone app.

## Features
- Keypad with T9 contact suggestions, long-press `0` for `+`, long-press backspace to clear
- Recents (call log) and searchable Contacts; tap to call
- Full in-call UI (`InCallService`): answer/decline, mute, speaker, hold, DTMF keypad, call timer,
  lock-screen full-screen incoming-call notification
- Handles `tel:` links and `ACTION_DIAL` from other apps
- Settings → request the default-dialer role, check for / install updates

## Architecture
```
index.js            registers two React roots: "Dialer" (MainActivity) and "InCall" (InCallActivity)
src/                TypeScript UI: screens/, incall/, components/, logic/ (pure, unit-tested)
src/native.ts       typed calls into the native "Dialer" module + native events
android/app/src/main/java/com/mysoftwares/dialer/
  bridge/   DialerModule (React methods), BridgeEvents (callState / callAudio / callEnded / ... events)
  call/     CallService (InCallService) → CallManager (StateFlow) → InCallActivity, CallNotifier
  data/     Repository (CallLog, Contacts), AppPrefs (settings shared with JS)
  update/   UpdateManager (GitHub Releases → download → SHA-256 → PackageInstaller), UpdateCheckWorker
```
Telecom plays the ringtone itself, so the incoming-call notification channel is intentionally silent.

## OTA update flow
1. You push a tag `vX.Y.Z`.
2. `.github/workflows/release.yml` builds a **signed** APK + AAB, writes a `.sha256`, and creates a GitHub Release.
3. Installed apps check `releases/latest` (daily via WorkManager on unmetered Wi-Fi, or manually in Settings),
   compare semver with their `versionName`, download the APK, verify the checksum, and install with
   `PackageInstaller`. The user taps one system confirmation; the first time they must also allow
   "Install unknown apps" for Dialer.

Requirements: the repo must be **public** (the updater calls the unauthenticated GitHub API), and every release
must be signed with the **same key** — Android rejects updates otherwise.

### Signing (one-time)
```bash
keytool -genkeypair -v -keystore release.jks -alias dialer -keyalg RSA -keysize 2048 -validity 36500
base64 -w0 release.jks   # paste into the secret below
```
Add repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
`ANDROID_KEY_PASSWORD`. **Back the keystore up** — losing it means existing installs can never update.

### Releasing
```bash
git tag v1.0.0 && git push origin v1.0.0
```
`versionCode` = `major*1_000_000 + minor*1_000 + patch`.

## GitHub Actions
There is one workflow: `.github/workflows/release.yml`. It runs only when you publish an over-the-air update
(Actions tab > Release (OTA) > Run workflow, with a version like `1.2.0`). Before building it runs TypeScript,
ESLint, Jest and the Kotlin unit tests; if any check fails, nothing is published. Nothing runs on push.

## Local development
```bash
npm ci
npm run typecheck && npm test
cd android && ./gradlew testDebugUnitTest assembleDebug   # needs JDK 17 + Android SDK 35
adb install app/build/outputs/apk/debug/app-debug.apk
npx react-native start                                  # optional: Metro for fast refresh
```
Test calls on a real device or an emulator with a telephony image. If you publish to Google Play instead,
remove `REQUEST_INSTALL_PACKAGES` and the update code — Play forbids self-updating APKs.
