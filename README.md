<p align="center">
  <img src="Fury%20logo.png" alt="Fury logo" width="240">
</p>

# Fury

Fury is an Android voice and text autopilot for personal, one-off tasks. You give it a
plain-language instruction; it reads the current screen and proposes one action at a time.
The Android app runs the control loop on the phone and sends screen context to the selected
Gemini or owner-configured OpenAI-compatible endpoint for planning. Fury does not use a
Fury-operated server. ADB is optional for developer installation and is never needed at
runtime.

The app is Kotlin with Jetpack Compose. It targets Android 10 (API 29) and newer. The
intended first device is the Redmi 9i with MIUI; device behavior is not considered verified
until the acceptance steps below have been completed on that phone.

## Features

- **Fury Core:** readiness indicators, live status, Arm/Disarm, manual Wake Fury, and a chat
  with typed or dictated messages and spoken text replies. The multi-line composer stays
  available while Fury speaks or executes; dictation fills the field but never sends
  automatically. Confirmation cards show the recipient and draft when available.
- **Voice:** optional on-device openWakeWord wake-word listening, Android speech recognition
  for commands and spoken confirmation, and Android TextToSpeech replies.
- **Accessibility:** reads visible UI nodes, taps, types, swipes, presses Back/Home, launches
  apps and performs one planner action per step.
- **Quick commands:** a whole-utterance single-step request such as "open WhatsApp",
  "go back" or "wait 5 seconds" is matched by a deterministic local layer and executed
  through the same safety gates without a planner call, so it needs no API key and no
  screen capture. The spoken app name is resolved to its installed package before the
  gate check, so blocked and browser apps stay blocked even when named by label.
  Anything longer, chained or ambiguous still goes to the planner.
- **Run controls:** a floating capsule shows live status and provides Allow, Deny, Take
  control and Stop while the service is armed. Overlay behavior needs device verification.
- **Screen capture:** Android 10 uses a user-approved MediaProjection foreground service;
  Android 11 and newer use the Accessibility screenshot API.
- **Safety gates:** blocked app targets, browser handoff, fail-closed behavior when the
  foreground app is unknown, takeover for password/sensitive screens, and human confirmation
  for sensitive actions. Password fields are refused by both the gate and the typing service.
- **Setup:** configures Gemini or an OpenAI-compatible endpoint, stores the planner
  key, tests the selected provider, links to system permissions, and controls speech speed
  and the optional post-task gratitude window.
- **Activity:** shows up to 100 recent process-memory events. It is not persistent run
  history or an audit log. Planner events report latency, approximate screenshot size and
  provider token counts when available; prompts and screenshots are not saved.
- **Chat history:** opens saved conversation transcripts from a dedicated History tab.
  Encrypted message records are stored in the app-private `files/furyAi/history/` directory.
  Common credential/code patterns and long tokens are omitted from saved content, but this
  conservative check cannot detect every private value.
- **Reusable skills:** after a run, the owner can review its action kinds, write a reusable
  goal in their own words, and save it. Saved skills can be edited or deleted; reuse submits
  the goal to the live planner and safety gates again. Common credential terms and numeric
  codes are blocked by a conservative check, but owners must still review saved text.
- **App-specific UI notes:** optional owner-maintained Markdown files are loaded only for an
  exact foreground package match and supplied as advisory context to the selected planner. Notes are
  capped at 4,000 characters and cannot override the deterministic safety gates.

The supported planner actions are `launch`, `tap`, `type`, `swipe`, `back`, `home`,
`long_press`, `double_tap`, `wait`, `takeover`, and `finish`. Coordinates are relative to the
whole display on a 0–1000 scale.

## Requirements

- JDK 17 or 21 (the pinned Kotlin build setup is not compatible with every newer JDK).
- Android SDK Platform 34 and Build-Tools 34.x.
- Included Gradle 8.7 wrapper, Android Gradle Plugin 8.5.2, Kotlin 2.0.20.
- Android 10 (API 29) or newer.

The Android project lives at the repository root. Its namespace is `com.example.furyai` and
its installed application ID is `com.fury.agent`.

## Installation

Choose the path that matches how you plan to use Fury.

### Development: get the source and build

Clone the repository:

```shell
git clone https://github.com/SUJITHCHALLA12/furyAi.git
cd furyAi
```

Or download the source ZIP from the repository's **Code → Download ZIP** menu on GitHub,
then extract it. Open a terminal in the extracted repository root. Install the development
requirements listed above, then build the debug APK:

```shell
./gradlew :app:assembleDebug
```

On Windows, run `gradlew.bat :app:assembleDebug`. The APK is written to
`app/build/outputs/apk/debug/app-debug.apk`. Copy it to an Android 10+ phone and open the
APK to install. For USB installation, run:

```shell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Android may ask you to allow installs from the app used to open the APK. ADB is optional
and is never needed at runtime.

### General use: install the APK

No source checkout, Android Studio, JDK or ADB is needed to use a published build. Download
[`furyai.apk` from the latest GitHub release](https://github.com/SUJITHCHALLA12/furyAi/releases/download/latest/furyai.apk)
on your Android 10+ phone and open it to install. If Android prompts you, allow the browser
or file manager you used to install unknown apps, then retry the APK. Only install APKs from
a source you trust.

After installing, follow [First setup](#first-setup). In Setup, choose a planner provider
and enter your own API key (and, for an OpenAI-compatible provider, its endpoint and model).
Fury does not include or provide an API key; provider usage may be subject to that provider's
terms and charges.

## Build

From the repository root:

```shell
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat`. The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`. Building compiles and packages the app; it does
not prove that microphone, Accessibility, screen capture, overlays or MIUI background
behavior work on a physical phone.

## First setup

1. Install and open Fury.
2. In **Setup**, grant microphone access and enable the Fury Accessibility service in Android
   Settings.
3. On Android 10, tap **Allow** for Screen capture and accept Android's MediaProjection
   prompt. Capture permission is session-scoped and must be granted again after the capture
   service/process stops. Android 11+ uses Accessibility screenshots instead.
4. Allow **Display over other apps** for the floating wake handle and run-control capsule.
   Fury does not currently read this setting as a readiness check.
5. Choose Gemini or the OpenAI-compatible provider in Setup. Enter its model and API key;
   for the custom provider, also enter its endpoint. Select **Test connection** for the
   selected provider. Gemini defaults to `gemini-3.8-flash`.
6. Hands-free wake runs on openWakeWord (free, on-device, no key). Out of the box the
   bundled stand-in model answers to "Hey Jarvis"; train the real "Fury" model and add
   it at `app/src/main/assets/oww/fury.onnx` as described in `docs/WAKE-WORD.md`. The
   manual Wake Fury control and typed command entry always work.
7. Arm Fury. On MIUI, also enable Autostart, set Battery saver to **No restrictions**, allow
   background pop-ups if offered, and lock Fury in Recents. MIUI menu labels vary.

The typed command field still requires Fury to be armed. Dictation checks for an installed
speech recognition service, requests microphone permission when needed, reports cancellation
or recognition errors, and never submits the recognized text automatically. Voice
recognition requires a compatible recognition service on the phone. On Android 13+, Android
may also request notification permission for the foreground service.

### App-specific notes

To add UI guidance for a known app, create
`app/src/main/assets/skills/<exact.package.name>.md`. See
[`app/src/main/assets/skills/README.md`](app/src/main/assets/skills/README.md) for the format
and constraints. Notes are bundled with the APK; changing them requires another build and
install. The app does not have an in-app notes editor.

## Safety and privacy

- The model proposes actions; deterministic code in `AgentGates` decides whether an action
  is blocked, handed off, requires takeover, requires confirmation or can proceed.
- Fury hard-blocks a configured set of banking, authenticator and crypto app package names.
  The list is incomplete. Recognized browsers are handed back to the owner; Fury does not
  automate within them.
- Password fields and screens with login, OTP, PIN, CAPTCHA or card-related indicators
  require manual takeover. Never use Fury to enter passwords, OTPs, PINs, CAPTCHA answers or
  payment-card details.
- Sensitive actions require approval. The spoken question and the in-app Allow/Deny card
  race; the first answer decides. Silence or a negative spoken answer denies the action.
  Allow/Deny is available in Fury Core and the floating capsule.
- **Take control** stops before the next action, or discards a planner response that arrives
  while a request is in flight. **Stop** is available from the capsule and foreground
  notification; it cancels the active run and disarms the listener.
- Screen text and screenshots are sent to the selected provider for planning. API keys
  are stored in app-private preferences using AndroidX EncryptedSharedPreferences when it
  is available. Current code falls back to plain app-private SharedPreferences if encrypted
  storage cannot be opened; that fallback is not encrypted.
- Android backup is disabled and cleartext network traffic is disabled in the manifest.
- Activity entries exist in memory only and do not persist across process death. Current
  event calls do not save screenshots, API keys or raw command text.
- Chat history is separately encrypted at rest in app-private storage. Messages matching
  common credential/code patterns or long tokens are replaced before saving; review messages
  before using chat because automatic privacy filtering is not exhaustive.
- Saved skills persist their owner-written goal and action-kind trace in app-private
  preferences. They do not store the original task, typed values or screenshots. Review the
  goal before saving and each time before reuse.
- Package checks cannot recognize every sensitive app or web service. The app's package
  list and screen-word rules are not a guarantee that every risky screen will be detected.

## Verification status

The current workspace passed `:app:lintDebug` and `:app:testDebugUnitTest` with JDK 21 on
2026-12-02. Lint may report non-fatal warnings.
Physical-device acceptance checks have not been run; no Android device is currently
connected. Test Android 10 MediaProjection, Android 11+ screenshots, accessibility gestures
and typing, app launching, confirmation, stop behavior, wake accuracy and MIUI background
survival on the target phone. See
[`PHASE-PLAN.md`](PHASE-PLAN.md) for the test ladder and acceptance criteria.

## Release signing

Release signing reads `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`
from the build environment. Keep the keystore and credentials outside the repository. Use
the same application ID and signing key for updates; uninstalling before an update can erase
app-private data. Increase `versionCode` for each release.

```shell
./gradlew :app:assembleRelease
```

The GitHub Actions workflow runs unit tests, builds a signed release and publishes an APK
to the GitHub release named `latest`. That workflow requires the configured keystore and
signing secrets.

## License

The Fury project code is available under the MIT License. See [`LICENSE`](LICENSE). Third
party libraries, the openWakeWord models, provider services and trademarks remain
subject to their own licenses and terms.

## Contributors

- Sujith Kumar Challa — project owner.
- OpenAI Codex — AI contributor; assisted with Android compatibility fixes and project
  documentation.
