# Fury UI map

This map describes the current Kotlin and Jetpack Compose app under `app/`. The app has
one `MainActivity` with three bottom-navigation tabs. The earlier XML/ViewBinding screen
map does not match this codebase.

## Navigation

```text
MainActivity
├── Fury Core
├── History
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
- Shows a chat thread with user messages on the right and Fury replies on the left, capped
  at the latest 100 messages in the active view. Both spoken commands and service-queued
  typed commands appear before execution; Fury's spoken lines also appear as reply bubbles.
  Messages are archived as encrypted, app-private records under `files/furyAi/history/`.
- The bottom composer accepts multi-line text and has separate microphone and send buttons.
  Android speech dictation checks for a recognition provider, requests microphone permission
  when needed, and fills the field without sending. The composer remains usable while Fury
  is speaking or executing; sending requires Fury to be armed.
- Non-task chat messages receive a short plain-text reply from the configured planner and
  are spoken aloud. Task-like commands still use the existing action planner and safety
  gates; standalone gratitude uses the existing spoken reply.
- **History** lists saved conversations and opens their full message transcript. A new chat
  action starts a separate conversation. Common credential/code patterns and long tokens
  are replaced with a notice before messages are archived; this conservative check cannot
  guarantee detection of every private value.
- **Take control** asks the agent to stop before its next action; a model response in flight
  is discarded before execution.
- A pending confirmation card shows the prompt and, when supplied by the planner, the
  recipient and message draft. Allow and Deny answer the active confirmation.
- `EdgeOrbOverlay` is the floating wake handle. `RunCapsuleOverlay` shows live task status
  and Allow, Deny, Take control and Stop controls while the service is armed.

## Activity

Implemented in `ui/screens/ActivityLogScreen.kt`.

- Displays up to 100 in-memory events with category, timestamp, title, and optional detail.
- Clear removes the current in-memory list.
- These events are not persistent run history or JSONL audit files. Some entries include
  action labels and short planner or service details. Successful planner action entries
  include request latency, approximate screenshot size and token counts when returned by
  the provider. Raw command text, screenshots and API keys are not added to event details.
- The last run shows action kinds and can be saved only after the owner writes a reusable
  goal. Saved skills can be reviewed, edited and deleted; running one sends that goal through
  the live planner and gates. Common credential terms and 4–19 digit-like values are blocked
  by a conservative goal check.

## Setup

Implemented in `ui/screens/SettingsScreen.kt`.

- Configures Gemini or an OpenAI-compatible planner; stores provider/model/endpoint settings
  and keys with show/hide and Save controls. Gemini and custom endpoint keys are encrypted
  when AndroidX EncryptedSharedPreferences is available, with a plain app-private fallback.
- Tests the selected provider with a small request.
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
- The run capsule provides Allow/Deny, Take control and Stop. Stop is also available from
  the foreground notification and cancels the active run before disarming the service.
- Successful planner responses add latency, approximate frame size and provider token use
  to the in-memory Activity feed when the provider reports those figures.
- Provider endpoint and model settings are held in `FuryPrefs`; keys are stored by
  `FuryPrefs` using EncryptedSharedPreferences when available, with a legacy/plain
  SharedPreferences fallback.

## Verification status

`:app:assembleDebug`, `:app:lintDebug`, and `:app:testDebugUnitTest` passed in the current
workspace using JDK 21 on 2026-11-29. Lint reports non-fatal warnings. Android 10
MediaProjection, Android 11+ screenshot capture, accessibility gestures, wake-word
recognition, overlay behavior, and MIUI background survival still require device checks.
