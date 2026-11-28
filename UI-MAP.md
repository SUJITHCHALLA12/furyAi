# FURY — UI map (v1.0 UI build)

Stack: Kotlin, XML layouts with ViewBinding, Material Components, minSdk 29, targetSdk 34.
Every screen reads live state. No screen keeps its own copy of a run: a run is owned by
`RunHub` in the process, so navigating away, rotating the phone, or reopening the app does
not stop or lose it.

## Navigation

    Home (MainActivity)
     ├─ Setup checklist (SetupActivity) ─ opens system settings / capture dialog / Model
     ├─ Model settings (ModelSettingsActivity)
     ├─ New task (NewTaskActivity) ─ live step feed while a run is on
     ├─ History and logs (HistoryActivity) ─ tap a run ─► Run steps (RunDetailActivity)
     └─ Safety and gates (SafetyActivity)

- Every sub-screen has an Up arrow to return to Home.
- Start, from Home or New task, goes through `RunHub.start`. If anything is not green the
  app shows a dialog that lists what is missing and offers "Open setup". Nothing starts
  with a prerequisite missing.
- While a run is on, the control capsule floats over other apps (Allow / Deny / Resume /
  Stop). Stop works from the capsule, Home, or New task. All three call `RunHub.stop()`.
- Returning from a system settings screen refreshes the checklist and Home (`onResume`).

## Screen 1 — Home (MainActivity)

Shows: Engine READY / NOT READY (n to fix) · Fury hands ON/OFF · Display over other apps ·
Screen capture · Model settings saved/not set · MIUI extras confirmed (of 3) · the current
or next task · live status while running, or the last outcome.

| Control | Does | Engine class |
|---|---|---|
| Big Start / Stop (`btnRunToggle`) | Stop when running. Otherwise start the saved task (`FurySettings.lastTask`). If none, open New task. | `RunHub.start` / `RunHub.stop` |
| Setup checklist | Opens Setup | — |
| Model settings | Opens Model settings | — |
| New task | Opens New task | — |
| History and logs | Opens History | — |
| Safety and gates | Opens Safety | — |

## Screen 2 — Setup checklist (SetupActivity)

Seven rows, each with a live state (✅ Done / ❌ Missing), a one-line explanation, and a button.

| Row | State read from | Button |
|---|---|---|
| Fury hands (Accessibility) | service is connected (`FuryAccessibilityService.instance`); the summary says "switched on, not connected yet" when the setting is on but the service has not bound | Open → Accessibility settings |
| Display over other apps | `Settings.canDrawOverlays` | Open → overlay permission for this app |
| Screen capture | `ScreenCapture.running` | Allow capture → MediaProjection dialog, then starts `CaptureService` |
| Model settings | base URL, model and key all saved | Open → Model settings |
| MIUI: Autostart | owner-confirmed (cannot be read by an app) | Open → this app's settings page; Mark done / Undo |
| MIUI: Battery saver = No restrictions | owner-confirmed | Open → app settings; Mark done / Undo |
| MIUI: Display pop-up windows | owner-confirmed | Open → app settings; Mark done / Undo |

The summary line at the top counts the rows still missing. Fury will not start until all
seven are green. The MIUI rows say plainly that the app cannot read them.

## Screen 3 — Model settings (ModelSettingsActivity)

| Control | Does | Engine class |
|---|---|---|
| Base URL, Vision model name | Edited as text; trimmed on save. Defaults shown: https://api.openai.com/v1 and gpt-4o-mini | `FurySettings` |
| API key (with the eye toggle) | Masked by default. Stored only in app-private storage. | `FurySettings` |
| Save | Writes the three values. Blank base URL or model falls back to the defaults. | `FurySettings` |
| Test connection | Makes one `GET {base}/models` request using the values in the boxes (not necessarily saved yet). Reports: Connected, key rejected (401/403), not found (404, with a hint), a plain HTTP code, or a network error. Refuses non-https addresses, because the manifest blocks cleartext. | `ModelClient.testConnection` |
| Forget key | Clears the key from the phone and the box. | `FurySettings` |

The notice on screen says the key goes only to the endpoint typed on this screen.

## Screen 4 — New task (NewTaskActivity)

| Control | Does | Engine class |
|---|---|---|
| Task box (multi-line) | The task. Saved as the draft when the screen closes. Locked while a run is on. | `FurySettings.lastTask` |
| ▶ Start | Calls `RunHub.start`, the same path as Home. | `RunHub.start` |
| ■ Stop | Asks the agent to stop between steps and cancels a model call in flight. | `RunHub.stop` |
| Status line | Live status while running; last outcome when idle. | `RunHub.state` |
| Live step feed | One line per event: task start, 📸 screenshot taken, the step (action, label, gate, app), ↳ result, ✋ denied, ⚠ unparseable / no coordinates, ↷ ignored self-tap, ⛔ model error, ✅ finished, ■ stopped. Colour follows the gate: green allow, amber confirm/takeover, red block. | `RunHub.state.feed` ← `Agent` events |

## Screen 5 — History and logs (HistoryActivity)

| Control | Does | Engine class |
|---|---|---|
| Run list | Date and time, step count (results), outcome. Newest first. Runs without a recorded time show "earlier". | `RunLog.runs` |
| A run row | Opens its steps | — |
| Clear all logs | Confirmation dialog, then deletes the JSONL files. Refused while a run is on. | `RunLog.clear` |

Outcomes: `finished: …`, `stopped by you`, `blocked — …`, `step limit reached (40)`,
`model error: …`, `interrupted` (the process was killed before the run ended), and
`in progress` (the current run).

## Screen 6 — Run steps (RunDetailActivity)

The same feed as New task, rebuilt from the run's own log lines (start to end). Read-only.

## Screen 7 — Safety and gates (SafetyActivity)

Plain-language explanation of: Block (hard-blocked apps, no override), Takeover (logins,
CAPTCHAs, one-time codes, PINs, card screens, password fields), Confirm (sends, pays, posts,
buys, orders, deletes, books, subscribes; or the model's own flag), Allow (everything else),
fail-closed, and Stop.

Read from the code at runtime:
- the blocked package list (`Gates.blockedPackages`);
- the takeover and confirm word rules (`Gates.takeoverPattern`, `Gates.sensitivePattern`).

## Engine changes (what was added, and why)

| File | Change | Why |
|---|---|---|
| `Agent.kt` | Optional `onEvent` callback; every log line is also sent to it. Each event carries `ts`. New `frame` and `result` events. `run_end` carries `outcome`. A tap, long press or swipe with missing coordinates is fed back to the model instead of acting. | Live feed and history need timestamps, per-step results and outcomes. **Bug fixed:** a missing `x`/`y` defaulted to 0,0, so the tap would land in the top-left corner. |
| `ModelClient.kt` | `testConnection()`: a single GET to `/models`, with plain-language results. https only. | Settings "Test connection". |
| `Gates.kt` | `blockedPackages` is public (read-only list); `takeoverPattern` and `sensitivePattern` expose the regex sources. No logic change. | Safety screen shows the code's real rules, not a retyped copy. |
| `Actions.kt`, `FuryAccessibilityService.kt`, `ScreenCapture.kt`, `Overlay.kt` | Unchanged. | — |

New app-side files (no engine behaviour): `RunHub.kt` (process-level run owner; replaces the
run ownership that lived in MainActivity), `Permissions.kt` (live checks), `FurySettings.kt`
(same preference file and keys as v1), `RunLog.kt` (JSONL reader), `FeedFormat.kt` (event →
line), `Adapters.kt`, `Ui.kt`, and the six screens above.

## Manifest, build and dependencies

- Manifest: six new `Activity` entries (`exported=false`). `MainActivity` is unchanged in
  its launcher role. `allowBackup=false` and `usesCleartextTraffic=false` are unchanged.
- `build.gradle.kts`: `buildFeatures { viewBinding = true }`; `recyclerview:1.3.2` and
  `lifecycle-runtime-ktx:2.8.4`. Both are small AndroidX libraries (no Compose, no heavy
  dependency).

## Known limits and open items (not papered over)

- **API key storage** is still plain app-private SharedPreferences (AGENTS.md section 8,
  open item). EncryptedSharedPreferences is the planned fix.
- **Accessibility state** is shown as "connected" only once the service has bound, which can
  lag the toggle by a moment. The row says so.
- **MIUI rows are self-reported.** An app cannot read Autostart, battery or pop-up settings.
  Ticking them is the owner's statement, and the screen says so.
- **Process death.** A run is still an in-process coroutine (AGENTS.md item: foreground
  service in v1.1). If MIUI kills the process, the run ends and history shows `interrupted`.
- **Task text in logs.** The `start` event records the task so history can show it. The
  log still holds no screenshots, keys or typed text. Whether the task itself should be
  logged is a decision for the owner; it is easy to remove.
- **Screen capture** resets when the process restarts. Start stays blocked until step 3 is
  granted again. That is intended.
- **Phase-plan wording.** PHASE-PLAN.md describes the v1 single screen ("step 1 / 2 / 3"
  buttons). The same checks now live on Setup; the on-device tests still apply unchanged.

## Verification status

- Static consistency check (done): every binding, view ID, string, colour, style and manifest
  entry referenced by the Kotlin exists in the resources; every activity is declared.
- **Not compiled.** The build environment for this work had no Android SDK, so
  `:app:assembleDebug` and `:app:lintDebug` have not been run. The first real build is the
  next step.
- **Not run on a device.** The on-device checks are in PHASE-PLAN.md Phases 3–7, plus these
  UI checks: Setup rows go green in order; Start is blocked with the dialog when a row is red;
  Test connection gives each of the five messages; History lists a finished run with its
  outcome and step count; a run's steps open from History; Stop works from the capsule, Home,
  and New task; Safety lists the blocked packages from the code.

## v4 changes: confirm card, disambiguation, Take control, browser hand-off

**Confirm card (sends).** Before a send, the capsule shows the action, the recipient
(`to`, from the model, or the last one it named) and the message text, up to 240 characters.
Allow or Deny decides that exact content. The model is asked to name the recipient in
`"to"` and put the message in `"text"`. Calls and other non-send actions show the same card
with their label.

**Disambiguation stop.** When a search shows more than one match, the prompt tells the model
to reply with `takeover` and a reason such as "choose which: A or B". The phone goes to you,
the capsule shows the reason, and Resume continues. The action vocabulary is unchanged. After
you choose and resume, the model continues from what is on screen, so pick the chat or contact
on the phone itself.

**Take control.** A button on the capsule, on Home (shown while a run is on), and on New
task. It sets a flag that the agent honours before its next action: the phone is handed to
you (the capsule shows Resume), and the step is logged as `took_control`. If the model is
still thinking when you press it, that reply is discarded, not acted on. The hand-off happens
when the current model call returns, so a slow call delays it by that long. Stop still works
while you have control.

**Browser hand-off.** A new Gates rule, `HANDOFF`, placed right after the hard block. If a
browser is in front, or a launch targets one, the run stops and the task goes to you. The run
ends with the outcome `handed to you — <package> is a browser…` and logs a `handoff` event.
The list is `Gates.handoffPackages`, shown on the Safety screen. This stops a run; it does not
block the app. If you want Fury to open Chrome for some tasks, remove the package from the list.

## Engine changes in v4

| File | Change |
|---|---|
| `Actions.kt` | `Action.to` (recipient), parsed from `"to"`. |
| `Gates.kt` | `Decision.HANDOFF`; `handoffPackages`, `isHandoff`; checked after `BLOCK`. Block logic unchanged. |
| `Agent.kt` | `takeControlRequested` flag, checked at the top of each step and again when a model reply returns; draft tracking (recipient and typed text); `HANDOFF` branch; `Human.confirm` now takes the draft. |
| `Overlay.kt` | Rewritten: confirm card, Take control button, wider capsule. Ownership and gating behaviour unchanged. |
| `ModelClient.kt` | Prompt: recipient in `"to"`, disambiguation via `takeover`, edit by retyping. |
| `RunHub.kt` | Passes Take control to the capsule; `takeControl()` for every screen. |

## Still to check

- AGENTS.md rule 10 asks for mirroring gate changes into `fury/gates.py` and `fury/actions.py`.
  Those files are not in the bundle, so the Python reference has drifted: `HANDOFF` and
  `to` are missing there. Update them before relying on the reference.
- Not compiled. The static checks (bracket balance, XML, binding IDs, resource names, the
  `Decision` branch, and the `confirm` and `Overlay` signatures) pass. A real `assembleDebug`
  is still needed.
- On-device: the confirm card shows the right recipient and text for a WhatsApp send; Deny
  skips the send; a two-contact search stops and waits; Take control hands over and Resume
  continues; opening Chrome stops the run with the hand-off outcome.

## v5 changes: voice wake ("Fury") with Porcupine and the edge orb

**What it does.** When voice wake is on, a foreground service listens on-device for the
keyword "Fury". On a hit it wakes the screen for a few seconds, shows an orb at the right
edge with a status line, takes one spoken command, and starts it as a normal task. Every gate
still applies. Tapping the orb does the same as saying "Fury". If a task is already running,
the orb says it is busy and nothing starts.

**Screen off.** The wake word works while the screen is off, but Fury cannot act on a locked
phone. The wake only brings the screen up. You unlock with your PIN or fingerprint, which
Fury never automates. The orb may not show over the lock screen on Android 10. That is
unverified on the Redmi 9i.

**Kill switch.** The service runs with a notification titled "Fury is listening", which has a
"Stop listening" button. That turns voice wake off and is always available.

**Setup (optional items, never block a typed task).** Four rows on the Setup checklist:
- Microphone: runtime permission.
- Picovoice AccessKey: entered once, stored on this phone.
- Wake word model: the trained `fury_android.ppn` must be in `app/src/main/assets`. The
  placeholder folder has a note explaining it.
- Voice wake listening: Turn on / Turn off. Turning it on checks the three items above first.

**Restart.** If voice wake was on and everything it needs is still in place, it starts again
when the app opens. It does not start itself after a reboot.

**Engine and app changes:**

| File | Change |
|---|---|
| `WakeEngine.kt` (new) | Porcupine wrapper. Copies the keyword file out of assets, builds the manager with the AccessKey. |
| `ListenService.kt` (new) | Foreground service (`microphone` type on Android 11+). Wake → screen wake → orb → one spoken command → `RunHub.start`. The wake engine is stopped while the recognizer runs, because only one can hold the mic. |
| `EdgeOrb.kt` (new) | Edge overlay handle: orb, status line, listening colour. |
| `Permissions.kt` | Four optional checks, excluded from `problems()`, so they never block a task. |
| `FurySettings.kt` | `accessKey`, `wakeOn`. |
| `SetupActivity.kt` | Mic permission launcher, AccessKey dialog, model help, wake on/off. |
| `MainActivity.kt` | Optional-aware counts; restarts wake on open when ready. |
| `AndroidManifest.xml` | `ListenService`, `RECORD_AUDIO`, `WAKE_LOCK`. |
| `build.gradle.kts` | `ai.picovoice:porcupine-android:3.0.2`. |

**Before building, check these:**
1. **Porcupine version.** I wrote 3.0.2 without being able to check Maven Central. Use the
   latest 3.x there.
2. **The keyword file.** Without `fury_android.ppn` in assets, the wake word does nothing.
   This is the step only you can do: create it in the Picovoice console.
3. **The AccessKey.** Free from the console; entered in Setup.
4. **Speech recognition needs the Google app.** `SpeechRecognizer` is what turns your command
   into text. On the Redmi 9i that depends on Google's speech service being present.
5. **Battery and size.** Porcupine adds a native library to the APK, and a mic-listening
   service costs battery. Check it over a full day on the phone.

**Not verified:** the orb over the lock screen; whether MIUI keeps the microphone service
alive; the wake accuracy with your voice and in a noisy room; `foregroundServiceType` values
on Android 10 (the manifest declares `microphone`, which Android 10 may ignore; the service
still runs).
