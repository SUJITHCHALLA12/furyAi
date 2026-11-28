# Fury

Fury is a standalone Android autopilot that operates your phone from a plain-language command - no PC, no ADB, everything runs on the device itself.
It sees the screen through MediaProjection capture, acts through an Accessibility Service, and plans each step with Gemini 2.5 Flash, taking typed commands or hands-free wake-word control.
Deterministic safety gates guard every action: banking and authenticator apps are hard-blocked, sensitive actions ask for approval first, and logins, CAPTCHAs and password fields hand control straight back to you.
Built for Android 10 and above (application ID com.fury.agent), with Fury Core, Activity and Setup screens and a live activity log of everything it does.

## Build

- JDK 17 or newer
- Android SDK Platform 34 and Build-Tools 34.x
- Android Gradle Plugin 8.5.2, Kotlin 2.0.20, Gradle 8.7 (the wrapper is included)
- `minSdk 29`, `targetSdk 34`, application ID `com.fury.agent`

From the project root:

```shell
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat :app:assembleDebug`. The APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

## First run

1. Open Setup and enter the Gemini API key. The optional Picovoice AccessKey and
   custom `fury_android.ppn` model enable wake-word detection; the model file is
   not included.
2. Grant microphone permission and enable Fury's Accessibility Service.
3. On Android 10, use Setup to grant screen capture. Android presents its
   MediaProjection consent dialog. The capture service shows a persistent
   notification and can be stopped from Setup.
4. Return to Fury Core and arm the assistant, use Wake Fury, or enter a typed
   command.

## Safety and data

The app refuses a small set of blocked apps, hands off when it detects login or
secret-related screen text, refuses password-field typing, and asks for voice
approval before sensitive actions. Unknown foreground apps and unavailable or
blank capture frames stop the run. Activity entries do not include command text,
model reasoning, API responses, or screenshots.

The Gemini endpoint and model are currently fixed in the app. API keys are stored
in app-private SharedPreferences, which are not encrypted. Activity history is
currently in memory and is not a persistent JSONL audit log. There is no
Allow/Deny control capsule yet; sensitive actions use the voice confirmation
flow. The blocked package list is incomplete.

The project has compiled with the included Gradle 8.7 wrapper. Android 10
MediaProjection, MIUI behavior, and the Redmi 9i have not yet been verified on a
physical device. Do not use this build for passwords, OTPs, PINs, card details,
payments, or other high-risk tasks.
