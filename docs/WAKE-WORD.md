# Wake word: openWakeWord

Fury's wake word runs on [openWakeWord](https://github.com/dscripka/openWakeWord)
(Apache-2.0): fully on-device, no account, no licence key, no network. It
replaced Picovoice Porcupine, which is enterprise-only now — its free tier was
discontinued and a personal Console account cannot train or download models.

## How it works

`voice/OpenWakeWord.kt` ports openWakeWord's streaming pipeline to Kotlin and
runs three ONNX models through ONNX Runtime:

1. `oww/melspectrogram.onnx` — audio (16 kHz, 80 ms frames) to a mel spectrogram
2. `oww/embedding_model.onnx` — 76-frame windows to speech embeddings
3. a wake-word model over the last 16 embeddings; a score above the threshold
   (0.5) is a detection

The two feature models and the stand-in wake model below are downloaded from
openWakeWord's pinned v0.5.1 release at build time (see `downloadWakeModels`
in `app/build.gradle.kts`); they are git-ignored, not committed.

## Current state: stand-in model

Until a custom model is added, the bundled stand-in is openWakeWord's
pretrained **"Hey Jarvis"** model — say "Hey Jarvis" to wake Fury. Everything
after the wake (speech recognition, the planner, the safety gates) is
unchanged.

## Train the real "Fury" model (free, ~30–60 minutes)

Training uses openWakeWord's official automatic training notebook, which
generates synthetic speech for the phrase, so no recordings are needed:

1. Open the notebook in Google Colab:
   https://colab.research.google.com/github/dscripka/openWakeWord/blob/main/notebooks/automatic_model_training.ipynb
2. Set the target phrase to `fury` where the notebook asks for the wake word.
3. Run all cells. Training runs on the free Colab GPU and produces ONNX and
   TFLite models.
4. Download the generated `.onnx` file and rename it to `fury.onnx`.

## Install the trained model

1. Put the file at `app/src/main/assets/oww/fury.onnx` (the GitHub web
   "Upload files" page works — it is a binary).
2. Commit and push to `main`. CI downloads the shared models as usual and
   packages `fury.onnx` with them.
3. The app prefers `oww/fury.onnx` automatically when it exists
   (`OpenWakeWordDetector.CUSTOM_MODEL_ASSET`); the Settings screen then shows
   "Custom wake model loaded ✓" and the Core tab's "Fury model" chip lights up.

No code change is needed for the swap, and the stand-in stays as a fallback
only when `fury.onnx` is absent.

## Tuning

- Detection threshold: the `threshold` argument of
  `OpenWakeWordDetector.create` (default 0.5). Raise it if the stand-in or the
  custom model false-triggers on TV speech; lower it if "Fury" is missed at a
  distance.
- After a detection the buffers reset, so the word must be spoken again for
  the next wake — same behaviour as before.
- A custom model trained only on synthetic voices can underperform for a
  specific speaker. If that happens, the same notebook supports adding a small
  set of real recordings of the phrase to improve it.
