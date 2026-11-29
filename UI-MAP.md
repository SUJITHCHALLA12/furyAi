# Fury UI map

This map describes the current Kotlin and Jetpack Compose app under `app/`. The app has
one `MainActivity` with three bottom-navigation tabs. The earlier XML/ViewBinding screen
map does not match this codebase.

## Navigation

```text
MainActivity
├── Fury Core
├── Activity
└── Setup
```

The running agent and the wake-word listener are owned by `WakeWordService`; the Compose
screens observe `FuryStateHolder.state`. Screen navigation does not own the task loop.

## Fury Core

Implemented in `ui/screens/FuryCoreScreen.kt`.

- Shows the current phase, a visual orb, and readiness chips for microphone, Accessibility,
  screen capture, wake-word model, and API keys.
- **Arm furyAi / Disarm** starts or stops `WakeWordService` after requesting microphone and,
  on Android 13+, notification permission.
- **Wake Fury** requests a manual wake while armed.
- The command field supports typed commands, Android speech dictation, and submission to
  the service. Dictation checks for a speech provider, requests microphone permission when
  needed, and fills the field without sending; submission remains a separate action.
- **Take control** asks the agent to stop before its next action; a model response in flight
  is discarded before execution.
- A pending confirmation card shows the prompt and, when supplied by the planner, the
  recipient and message draft. Allow and Deny answer the active confirmation.
- `EdgeOrbOverlay` is a separate floating wake handle while the service is armed. It is not
  a floating Allow/Deny/Stop control capsule.

## Activity

Implemented in `ui/screens/ActivityLogScreen.kt`.

- Displays up to 100 in-memory events with category, timestamp, title, and optional detail.
- Clear removes the current in-memory list.
- These events are not persistent run history or JSONL audit files. Some entries include
  action labels and short planner or service details; raw command text is not currently
  added by the service's event calls.

## Setup

Implemented in `ui/screens/SettingsScreen.kt`.

- Stores Picovoice and Gemini keys, with show/hide and Save controls.
- Tests the currently saved Gemini key with a small request to the fixed Gemini endpoint.
- Controls speech rate and the optional post-task gratitude follow-up.
- Links to Android Accessibility settings and app settings.
- Shows microphone, Accessibility, and capture readiness. Android 10 (API 29) requests a
  MediaProjection session; Android 11+ uses Accessibility screenshots.
- Offers a system battery-optimization exemption request. MIUI autostart, battery policy,
  overlay permission, and background popup settings are not all independently detected.

## Run and safety behavior

- `AgentEngine` makes one planner request per step, then passes the proposed action through
  `AgentGates` before execution.
- Optional files in `app/src/main/assets/skills/<package>.md` provide owner-maintained hints
  for one exact foreground package. The prompt treats them as untrusted context and gates
  remain authoritative. Notes are capped at 4,000 characters and require a rebuild to edit.
- Supported actions are `launch`, `tap`, `type`, `swipe`, `back`, `home`, `long_press`,
  `double_tap`, `wait`, `takeover`, and `finish`.
- Banking/authenticator/crypto targets are blocked; recognized browser targets hand off;
  unknown foreground apps, password fields, and sensitive screen text require takeover;
  sensitive actions require confirmation.
- Stop listening is available from the foreground notification. Take control is exposed in
  Fury Core. The current app does not provide an always-visible floating Stop/Resume
  capsule.
- The planner endpoint/model are fixed in `AgentEngine`; the Gemini key is stored by
  `FuryPrefs` using EncryptedSharedPreferences when available, with a legacy/plain
  SharedPreferences fallback.

## Verification status

`:app:assembleDebug` and `:app:lintDebug` have passed in the current workspace using JDK 21.
Lint reports non-fatal warnings. Unit tests and device behavior have not been re-run in this
work session. Android
10 MediaProjection, Android 11+ screenshot capture, accessibility gestures, wake-word
recognition, overlay behavior, and MIUI background survival still require device checks.
