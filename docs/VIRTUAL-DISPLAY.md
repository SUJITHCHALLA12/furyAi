# Virtual-display operation — evaluation (issue #20)

**Question:** can Fury operate apps on a background virtual display on an
Android 12+ device, so the owner keeps using the phone while Fury works?

**Short answer:** not on stock Android, with a third-party app, today. The
capture half is possible; the control half is not. This document records the
requirements and the exact platform limits, so the idea can be revisited if
the deployment ever changes (privileged install, rooted lab device, or a new
public API). The Redmi 9i / API 29 path is unaffected either way.

## What would be needed

- A device on Android 12 (API 31) or newer — the 9i is Android 10, so any
  prototype needs a second device.
- A virtual display the app owns, created with `DisplayManager.createVirtualDisplay`
  or through a `MediaProjection` session.
- The target app rendered into that display, Fury's eyes reading its frames,
  and Fury's hands (accessibility gestures and typing) acting on it, while the
  default display stays free for the owner.

## Platform limits found

1. **Capture is fine.** A virtual display created by Fury can be mirrored and
   read back (ImageReader / MediaProjection), the same way the current
   Android 10 capture works.
2. **Launching apps into the display is restricted.** Starting an activity on
   a non-default display (`ActivityOptions.setLaunchDisplayId`) is unreliable
   for third-party apps and is blocked or ignored on many OEM builds; the
   target app may simply open on the default display instead.
3. **Gestures cannot be injected into a virtual display.** AccessibilityService
   `dispatchGesture` acts on the default display. The general input-injection
   API (`InputManager.injectInputEvent`) requires the `INJECT_EVENTS`
   permission, which is signature/privileged-only — a Play-store-style install
   cannot hold it.
4. **The accessibility tree follows the interactive display.** Even where
   window lists include other displays on newer APIs, focus, actions and text
   entry are built around the display the user is interacting with, so the
   gate inputs Fury depends on (foreground package, focused password field)
   are not dependable for a background display.

## Verdict

- **Do not ship or enable a virtual-display mode.** It would silently break
  the safety model: Fury's gates assume the screen it sees is the screen it
  acts on, on the one display the owner can watch and take over.
- The deterministic gates, confirmations and takeovers all remain designed for
  the default display, on API 29 first.
- Revisit only if one of these changes: a future device is deployed with a
  privileged/system install of Fury, a rooted lab device is used purely for
  experiments, or Android exposes a public per-display gesture API.

## Prototype status

No prototype was built: criteria 2–4 above show the control path is blocked
by the platform, and no Android 12+ test device is available. If a 12+ device
becomes available, the cheapest useful experiment is capture-only (create a
virtual display, render a test surface, verify frames) to confirm limit 1 in
practice — without touching the shipped code paths.
