# Fury

Fury is a standalone Android autopilot - give it a command in plain words and it operates your phone itself, no PC or ADB needed.
It sees the screen, taps and types through accessibility, plans each step with Gemini 2.5 Flash, and keeps banking apps blocked and sensitive actions behind your approval.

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

Run the JVM safety, action-parser, and persona checks with:

```shell
./gradlew :app:testDebugUnitTest
```

## Release signing

Release builds use a stable signing key. Keep the same key and `applicationId`
(`com.fury.agent`) for every update, and increase `versionCode` for each
release. Android preserves app-private data when a signed update is installed
over the existing app; uninstalling first can erase it.

The release key is stored outside the repository at
`%USERPROFILE%\.android\keystores\fury-release.jks`. Signing credentials are
stored as Windows user environment variables and are read by Gradle; never
commit the key or credentials. Back up the keystore and credentials securely
outside this computer. Losing the key prevents future in-place updates signed
with it. Signing does not replace app-data backup or migration.

After restarting Android Studio so it can read the signing environment, build
a signed release with `:app:assembleRelease`.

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
MediaProjection and MIUI behavior have not yet been verified on a physical
device. Do not use this build for passwords, OTPs, PINs, card details,
payments, or other high-risk tasks.
