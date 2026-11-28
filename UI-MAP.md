# Fury UI map

The current app uses a three-tab Jetpack Compose layout. All screens observe
`FuryStateHolder`; the tabs are Fury Core, Activity, and Setup.

## Fury Core

- Fury name, current phase badge, and readiness chips for microphone, accessibility,
  screen capture, wake-word model, and API key.
- Animated status orb and current goal / latest spoken response card.
- Arm/Disarm and Wake Fury controls.
- Single-line typed command field with a send action. Commands are enabled while
  Fury is armed.
- The Setup shortcut opens the Setup tab.

## Activity

- In-memory event list, newest first, with category, time, title, and optional
  detail.
- Clear button removes the current process's entries.
- User command text, model reasoning, API response bodies, keys, and screenshots
  are not written to activity entries.

## Setup

- Masked Picovoice and Gemini key fields with a save action.
- Permission status and links for microphone, Accessibility, screen capture, and
  battery optimization.
- On Android 10, the Screen capture row opens the MediaProjection consent dialog.
  Once granted, it shows Ready and offers Stop. Screen capture uses a foreground
  service and notification.
- Wake model availability, voice speed, post-task follow-up, and an always-on
  safety summary. The sensitive-action confirmation switch was removed so the
  user cannot disable that check.

## UI and flow limits

- There is no separate task editor, live step feed, persistent run history,
  safety-rules screen, or floating Allow/Deny/Resume/Stop capsule yet.
- Sensitive-action approval is currently voice-based. The app has not been
  exercised on the Redmi 9i or another Android 10 device.
