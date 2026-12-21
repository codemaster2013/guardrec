# GuardRec — Build Guide (v1.1.1)

GuardRec is a native Android app (Kotlin) with two features:

1. **Screen recorder** — captures the screen with Android's MediaProjection API and saves MP4 files to the app's Movies folder. Optional microphone audio, and a quality selector (720p / 1080p with 4–20 Mbps bitrate). Recordings can be played, shared, or deleted from inside the app.
2. **App lock** — set a 4–6 digit PIN, pick apps to lock, and GuardRec shows a full-screen PIN prompt whenever a locked app is opened. It uses an Android AccessibilityService to detect the foreground app.

## What's new in v1.1.1 (build fix)

- **This is a native Android (Kotlin + Gradle) project — not Expo / React Native.** Do **not** run `npm install` or `eas build`; there is no `package.json`. That is the error in the screenshot (`ENOENT: no such file or directory, open '...package.json'`).
- **Gradle wrapper included** (`gradlew`, `gradlew.bat`, `gradle/wrapper/`), so you can build from a terminal with `./gradlew assembleDebug` without installing Gradle first.
- **GitHub Actions workflow included** (`.github/workflows/build-apk.yml`): push the folder to a GitHub repo and the APK is built for you and attached to the run as `guardrec-debug-apk` — no Android Studio needed.

## What's new in v1.1.0

- **Lock timeout** — choose how long an unlocked app stays unlocked after the screen turns off: immediately, 1, 5, or 15 minutes, or never.
- **Recording quality selector** — 720p / 1080p with 4, 8, 12 or 20 Mbps bitrate.
- **PIN recovery** — a "Forgot PIN?" link on the lock screen opens recovery with three options: a recovery password, an email one-time code, or fingerprint.
- **Clean removal** — "Remove lock and uninstall" clears the PIN, recovery settings and all locked apps, then opens Android's uninstall screen. A package-removed receiver also drops any locked app that gets uninstalled.

## Requirements

- Android Studio (Ladybug or newer recommended) with Android SDK 35 installed
- A physical Android phone (Android 8.0 / API 26 or newer) with USB debugging enabled
- No third-party accounts, API keys, or backend are needed

## Build the APK

1. Open Android Studio and choose **Open**, then select the `guardrec_v3` folder (the folder that contains `settings.gradle.kts`).
2. Wait for Gradle sync to finish (it downloads dependencies on first run).
3. Connect your phone by USB and allow USB debugging.
4. Click **Run** to install directly, or use **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
5. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

From the command line (with the Android SDK and JDK 17 installed), the wrapper is already included:

```bash
cd guardrec_v3
./gradlew assembleDebug
```

### Build the APK without Android Studio (GitHub Actions)

1. Create a GitHub repository and push the contents of `guardrec_v3` to it.
2. Open the repo's **Actions** tab → **Build GuardRec APK** → **Run workflow**.
3. When it finishes, download the `guardrec-debug-apk` artifact and install `app-debug.apk` on your phone (allow "Install unknown apps" for your file manager/browser).

### Common build error

- `ENOENT: no such file or directory, open '...package.json'` — you ran `npm install` / `eas build` on this project. It is a native Android project; use Android Studio or `./gradlew assembleDebug` instead.

## First-run setup

### Screen recorder

1. Open the **Screen recorder** tab.
2. Pick a **Recording quality** (720p or 1080p, with bitrate).
3. Tap **Start recording**. Android shows a system consent dialog — tap **Start now**.
4. A persistent notification appears while recording. Tap **Stop recording** in the app or **Stop** in the notification.
5. The MP4 appears in the **Recordings** list. Use **Play**, **Share**, or **Delete**.

Notes:
- The first time you enable **Record microphone audio**, Android asks for microphone permission.
- On Android 13+, the app also asks for notification permission so the recording notification can be shown.
- DRM-protected content (for example, some streaming apps) appears black in recordings. This is enforced by Android and cannot be bypassed.

### App lock

1. Open the **App lock** tab.
2. Tap **Set or change PIN** and choose a 4–6 digit PIN.
3. Tap **Enable app lock service**. Android opens Accessibility settings. Find **GuardRec App Lock** and turn it on.
4. Return to GuardRec and tick the apps you want to lock.
5. Open a locked app. GuardRec shows the PIN screen. Enter the PIN to continue; pressing Back returns to the home screen.

Notes:
- The accessibility service only reads which app is in the foreground. It does not read screen content.
- After unlocking an app, it stays unlocked until you switch to a different app, or until the **Re-lock after screen off** timeout expires.
- If you disable the accessibility service, app locking stops until you enable it again.

### Lock timeout

In the **App lock** tab, under **Re-lock after screen off**, choose:

- **Immediately** — unlocked apps re-lock as soon as the screen turns off.
- **After 1 / 5 / 15 minutes** — unlocked apps stay unlocked for that long after the screen turns off, then re-lock.
- **Never** — unlocked apps stay unlocked until you switch to another app.

### PIN recovery

In the **App lock** tab, tap **Set up recovery** to configure any of:

- **Recovery password** — a secret password you can enter on the recovery screen.
- **Email code** — a 6-digit code sent to your email. This uses your own SMTP account: enter the SMTP host (e.g. `smtp.gmail.com`), port (587), username/sender address, and password or app password. For Gmail, use an App Password.
- **Fingerprint** — allow the device fingerprint sensor to recover the PIN.

On the lock screen, tap **Forgot PIN?** to open the recovery screen, use one of the configured methods, then set a new PIN.

### Removing the lock / uninstalling

In the **App lock** tab, tap **Remove lock and uninstall**. This clears the PIN, recovery settings and all locked apps, then opens Android's uninstall screen. If you uninstall GuardRec normally, Android also removes its stored PIN and locked-app list with the app's data.

## Project structure

```
guardrec/
├── app/src/main/java/com/darshil/guardrec/
│   ├── MainActivity.kt                 # Bottom navigation host
│   ├── RecorderFragment.kt             # Screen recorder UI + recordings list
│   ├── AppLockFragment.kt              # PIN setup, app picker, timeout, recovery
│   ├── ScreenRecorderService.kt        # MediaProjection foreground service
│   ├── AppLockAccessibilityService.kt  # Foreground-app detection + screen-off timeout
│   ├── LockOverlayActivity.kt          # PIN prompt over locked apps
│   ├── RecoveryActivity.kt             # Recovery password / email OTP / fingerprint
│   ├── MailSender.kt                   # SMTP sender for the recovery code
│   ├── LockCleanupReceiver.kt          # Drops uninstalled apps from the lock list
│   ├── Prefs.kt                        # PIN hash, locked apps, options, recovery
│   └── RecorderState.kt                # Shared recording state
├── app/src/main/res/                   # Layouts, strings, theme, icons
└── app/src/main/AndroidManifest.xml
```

## Permissions used

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Keep screen recording alive while you use other apps |
| `POST_NOTIFICATIONS` | Show the ongoing recording notification (Android 13+) |
| `RECORD_AUDIO` | Optional microphone audio in recordings |
| Accessibility service binding | Detect when a locked app opens |
| Biometric (library) | Fingerprint recovery of the PIN |

## Troubleshooting

- **Recording does not start:** make sure you tapped **Start now** in Android's screen-capture consent dialog. On some phones, battery optimization may stop background services — set GuardRec to "Unrestricted" in battery settings.
- **App lock does not trigger:** confirm **GuardRec App Lock** is switched on in Accessibility settings, and that the app is ticked in the locked-apps list.
- **Email code not arriving:** check the SMTP host, port, username and password/app password. Gmail requires an App Password and 2-step verification.
- **Build fails on SDK version:** install Android SDK Platform 35 in Android Studio's SDK Manager.
