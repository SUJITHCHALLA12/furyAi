# Fury UI map

The current app uses a three-tab Jetpack Compose layout. All screens observe
`FuryStateHolder`; the tabs are Fury Core, Activity, and Setup.

The model executor accepts exactly these actions: `launch`, `tap`, `type`, `swipe`,
`back`, `home`, `long_press`, `double_tap`, `wait`, `takeover`, and `finish`.
Screen coordinates use the full display on a 0–1000 scale.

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
  exercised on a physical Android 10 device.

## Proposed next UI work

1. **Task composer and active-run screen:** accept a multiline task, show readiness
   blockers before Start, then show the current step and a clear Stop control.
2. **Human control capsule:** keep Allow, Deny, Resume, and Stop visible over other
   apps. Show why a gate fired and the action label being approved. Stop must also
   cancel an in-flight model request.
3. **Safety screen:** explain blocked apps, takeover triggers, confirmation triggers,
   and fail-closed behavior using the rules from code. Show blocked package names
   without offering a switch to disable the rules.
4. **Model setup:** let the owner select an OpenAI-compatible HTTPS endpoint and model,
   test the connection, and store the key in encrypted app-private storage.
5. **Run history:** persist only event type, timestamp, action, package, gate decision,
   and outcome. Exclude task text, typed text, screenshots, API keys, and model reasoning.
6. **Voice style:** retain the respectful address in every spoken response. A standalone
   "I appreciate it" should continue to receive the exact reply "Anytime for you, sir."

These are roadmap ideas, not implemented screens. The first release should keep setup
and permissions understandable, make every gate visible to the owner, and avoid adding
bulk automation or controls that weaken safety.
