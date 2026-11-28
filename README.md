# Fury

Fury is an Android voice and text autopilot. You give it a task in plain language, and it uses Android Accessibility to inspect and operate the foreground app one action at a time. It runs on the phone; ADB is only relevant to optional developer installation.

The current app is a Kotlin and Jetpack Compose prototype. Its planner is fixed to Gemini 2.5 Flash, and risky actions require a spoken approval. Read [UI-MAP.md](UI-MAP.md) for the current screens and the next UI proposals.

## Current features

- **Fury Core:** readiness chips and live state, Arm/Disarm, Wake Fury, a floating edge orb, typed/dictated command entry, a Take control button, and an in-app Allow/Deny confirmation card. The card displays the recipient and draft text when the planner provides them.
- **Activity:** the current process's recent events, stored in memory.
- **Setup:** Picovoice and Gemini keys, a Gemini connection check, permission links, wake-model status, voice speed, and the post-task thank-you setting.
- Optional on-device Porcupine wake-word listening when a Picovoice AccessKey and `fury_android.ppn` model are supplied.
- A foreground listening notification with a Stop action. A tap on the edge orb requests a voice command.
- Android Accessibility screenshots on Android 11 and later. Android 10 uses a user-approved MediaProjection capture service.
- One JSON action at a time, using this vocabulary: `launch`, `tap`, `type`, `swipe`, `back`, `home`, `long_press`, `double_tap`, `wait`, `takeover`, and `finish`.
- Deterministic app and sensitive-screen checks, password-field typing refusal, spoken confirmation and an in-app approval card for sensitive actions, plus a user-requested handoff between steps.
- The current gate hands the task back to the owner when a recognized browser package is active or targeted for launch; Fury does not automate inside those browsers.

## Requirements

- JDK 17 or newer
- Android SDK Platform 34 and Build-Tools 34.x
- Gradle 8.7 (the wrapper is included), Android Gradle Plugin 8.5.2, Kotlin 2.0.20
- Android 10 (API 29) or newer; `minSdk = 29`, `targetSdk = 34`

The Gradle namespace is `com.example.furyai`; the installed application ID is `com.fury.agent`.

## Build and run checks

From the repository root:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat` in place of `./gradlew`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The unit tests cover action parsing, gate decisions, and persona responses. A passing build does not verify Accessibility, MediaProjection, wake-word audio, or MIUI behavior on a phone.

## First setup

1. Install the debug APK. For a developer install over USB, use `adb install -r app/build/outputs/apk/debug/app-debug.apk`; ADB is not used by the app at runtime.
2. In **Setup**, grant microphone permission and enable Fury's Accessibility service in Android Settings.
3. On Android 10, tap **Allow** for Screen capture and accept Android's MediaProjection prompt. The permission ends when the capture service/process stops. On Android 11+, Accessibility provides screenshots, so there is no separate capture permission row.
4. To show the edge orb, allow Fury to **Display over other apps** in Android's special app access settings. The Setup screen does not report this permission's state.
5. Enter and save the Gemini API key, then use **Test connection**. It sends a minimal request using the currently saved key. The Gemini endpoint and model are currently fixed in code.
6. Return to **Fury Core**, arm the service, then use **Wake Fury**, the edge orb, typed entry, or the dictation icon. Continuous wake-word detection also needs a Picovoice AccessKey and a custom `fury_android.ppn` model at `app/src/main/assets/fury_android.ppn`; that model is not included.
7. On MIUI, open Fury's app settings and enable Autostart, set Battery saver to **No restrictions**, allow background pop-up windows if needed, and lock Fury in Recents. Menu labels vary by MIUI version.

Fury uses Android TextToSpeech for replies and Android SpeechRecognizer for voice commands and confirmations. Voice recognition depends on a compatible recognition service installed on the device. A typed command still requires Fury to be armed.

## Safety and data handling

- The executor accepts only the eleven action names listed above; coordinates use a 0–1000 scale over the full display.
- Gates block a hard-coded set of app packages and names, hand control back for password or sensitive-screen indicators, require spoken approval for sensitive actions, and stop when the foreground app cannot be identified. The package list is incomplete; a banking website inside a browser is not blocked by package name.
- Fury refuses typing into a focused password field. Never use it to enter passwords, OTPs, PINs, CAPTCHA answers, or payment-card details.
- The app manifest disables Android backup and cleartext traffic. Keys use AndroidX EncryptedSharedPreferences when its keystore-backed store is available, with migration from the older plain preferences. The current implementation falls back to plain app-private SharedPreferences if encrypted storage cannot be opened; that fallback is not encrypted.
- Activity entries are in memory and are not a persistent JSONL audit trail. They do not include screenshots, API response bodies, or command text.
- The floating orb is a wake/listening handle, not the full control capsule described in the original product plan. Allow/Deny is shown inside Fury Core, so it is not available when Fury is outside that screen. Spoken confirmation still races the card; silence and a negative response deny the action.
- Take control stops before the next action, or discards a planner reply if one is in flight. Stop listening is also available from the foreground notification.
- The browser handoff list is package-based and incomplete. Banking websites are not individually identified; browser automation is avoided by handing off for recognized browser apps.
- MediaProjection on Android 10 may capture the app's own UI. Rotation handling is not verified; current interaction is intended for portrait use.

The previous local version passed `:app:assembleDebug` and `:app:testDebugUnitTest`. The latest GitHub changes still need a fresh build and test run. The app has not yet been installed and exercised on the Redmi 9i. Treat device compatibility and MIUI background behavior as unverified until the on-device phase checklist is completed.

## Release signing

The Gradle release signing configuration reads `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` from the build environment. Keep the keystore and its credentials outside the repository and back them up securely. Use the same application ID and signing key for updates; uninstalling before updating can erase app-private data. Set a higher `versionCode` for each release.

After configuring those environment variables, build with:

```shell
./gradlew :app:assembleRelease
```
