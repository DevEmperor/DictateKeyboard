# Shepit architecture

Part 1 maps the upstream code the voice-notes work touches. Part 2 is the design that lands on it.
Symbols were checked against the code at the base commit in [upstream.md](upstream.md) on 2026-12-20. Search by symbol name: line numbers move with every upstream merge.

## 1. What is already there

All paths are under `app/src/main/kotlin/dev/patrickgold/florisboard/` unless they start with `lib/`.

### The controller

`dictate/DictateController.kt` is one Kotlin `object` of about 5,900 lines that owns every dictation: state, recording, transcription, rewording, output. Its sections are marked with `// --- Title ---` comments; `grep -n '// --- ' DictateController.kt` prints the table of contents.

| Symbol | What it is |
|---|---|
| `UiState` | The dictation state every surface renders: recording, transcribing, rewording, error and so on. Exposed as `DictateController.state`. |
| `OutputTarget` | Who owns the running dictation and where its text goes: `IME`, `OVERLAY`, `RECOGNITION_SERVICE`. Set by every start, never reset. |
| `sink(context)` | Maps `OutputTarget` to a `DictationSink`. |
| `startRecording`, `stopAndTranscribe`, `cancelRecording` | The recording lifecycle. |
| `stashRecording` | Ends a recording early and keeps its audio for a later resend. |
| `startFileTranscription`, `consumePendingFileTranscription` | Transcribe an audio file picked by the user: an existing "audio file in, text out" path. |

### Why a recording stops today

Both stops are deliberate upstream decisions, not Android limits.

- **Keyboard hidden.** `FlorisImeService.onWindowHidden()` and `onDestroy()` call `DictateController.stashRecordingOnHide`. It ends the dictation only when the keyboard owns it: `foreignDictationInFlight()` returns true for a running `OVERLAY` or `RECOGNITION_SERVICE` dictation, and those are left alone.
- **Screen off.** `DictateController.registerScreenOffReceiver` listens for `ACTION_SCREEN_OFF` while recording and calls `stashRecording` for every dictation, whoever owns it. The manifest also has no `WAKE_LOCK` permission.

The stashed audio goes to `filesDir/dictate_interrupted.wav` and is offered for resend when the keyboard returns.

### Seams the new code uses

| Seam | Where | Use |
|---|---|---|
| `DictationSink` | `dictate/DictationSink.kt` | Interface for "where the text goes". Three implementations: `ImeDictationSink`, `overlay/AccessibilitySink`, `recognition/RecognitionSink`. A note writer is a fourth destination. |
| `OutputTarget` and `foreignDictationInFlight()` | `DictateController.kt` | The existing notion of a dictation the keyboard does not own. A capture-service recording is one more owner. |
| Microphone foreground service | `dictate/overlay/DictateAccessibilityService.kt`, `startMicForeground()` | Working example of promoting a service to `FOREGROUND_SERVICE_TYPE_MICROPHONE`. It promotes a service the system already bound, which is why it avoids the background-start restriction; a new service does not get that for free. |
| `DictateScreenAwake` | `dictate/DictateScreenAwake.kt` | One pure rule for "keep the screen on", applied by each surface to its own window. Unrelated to wake locks; do not confuse the two. |
| Trampoline activity | `dictate/FileTranscriptionActivity.kt` | An invisible activity started by the keyboard, handing a file back through the cache directory because the IME process may die meanwhile. The same reasoning applies to `CaptureTrampolineActivity`. |
| Recorder | `dictate/audio/RecordingController.kt` | `start`, `stop`, `pause`, `resume`, `cancel`, `rotate` over `AudioRecord`, writing WAV. |
| Second-request refusal | `DictateController.RecognitionStart` (`STARTED`, `BUSY`, `REFUSED`) | Upstream already refuses a voice-input request while another dictation runs. The single coordinator extends this rule. |

### Supporting pieces

- **Providers and models:** `lib/dictate-core/src/main/kotlin/dev/patrickgold/florisboard/dictate/provider/` (`Providers.kt`, `ModelCatalog.kt`, `OpenAiCompatibleClient.kt`); account storage in `dictate/provider/ProviderAccount.kt`.
- **Preferences:** `app/AppPrefs.kt`, `inner class Dictate`, reached as `prefs.dictate`.
- **Settings screens:** `app/settings/dictate/`, entry `DictateScreen.kt`.
- **History:** `dictate/data/history/`, backed by Room. Room is a dependency; WorkManager is not and has to be added for the queue.
- **Manifest:** `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MICROPHONE` are declared. No `TileService` and no `AppWidgetProvider` exist.
- **Other voice surfaces:** `dictate/overlay/` (floating button over the accessibility service) and `dictate/recognition/` (system `RecognitionService` and a voice input method).

## 2. The voice-notes design

```
Start triggers
  keyboard record button ─┐
  Quick Settings tile ────┼─► CaptureTrampolineActivity
  app widget (optional) ──┘   (transparent, shown over the lock screen)
                                        │
                                        ▼
                              VoiceNoteCaptureService
                    (microphone foreground service, partial wake lock,
                     ongoing notification, one recording coordinator)
                                        │   state flow ◄── keyboard, tile, notification
                                        ▼
                              stop  (keyboard / tile / notification)
                                        │
                                        ▼
                         queue in filesDir/voice_queue/
                         PENDING_TRANSCRIPTION ─► provider
                                        │
                   ┌────────────────────┴────────────────────┐
                   ▼                                         ▼
          focused text field                     no field, or "save to file"
                   │                                         │
                   ▼                                         ▼
          insert the text                       new .md in the notes folder
          (as upstream)                         (PENDING_WRITE while unreachable)
```

Rules the design holds to:

- **One start path.** Every trigger goes through the trampoline, so the foreground-service start conditions are met the same way everywhere.
- **One coordinator.** Exactly one recording exists at a time, across the keyboard, the floating button, voice input and the capture service.
- **Own package.** New code goes in `dev.patrickgold.florisboard.dictate.capture`. The hooks into upstream files are: the two stop sites above, the manifest, the preferences and the settings entry.
- **Pure logic apart.** File naming, front matter and queue transitions are plain Kotlin with no Android types, so unit tests cover them.

Requirements, edge cases and acceptance scenarios: [spec.md](spec.md).
