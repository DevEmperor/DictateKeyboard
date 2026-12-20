# Shepit specification: voice notes

What Shepit adds on top of the upstream keyboard, and how to tell it is done.
Where it lands in the code: [architecture.md](architecture.md). Why the Android parts are shaped this way: [research.md](research.md). Order and status of the work: Beads epic `shepit-cf8`.

## Target

- Device: Google Pixel 9, Android 16 and 17.
- Speech: Russian and English mixed in one recording.
- Transcription: the existing OpenRouter provider with the user's own key, model `openai/gpt-4o-mini-transcribe`.
- Notes: a folder inside the owner's Obsidian vault, picked through the Storage Access Framework. A separate app syncs the vault with Git; Shepit only writes files.

## Capabilities

1. **Background recording.** A recording started from the keyboard continues while the keyboard is hidden, another app is in front, or the screen is off. The floating button and the accessibility service are not required.
2. **Lock-screen start.** A Quick Settings tile starts and stops a recording from the lock screen and from any app. An app widget doing the same is optional.
3. **Notes as Markdown.** A transcript is saved as a new `.md` file in the chosen folder. Audio and text wait in a persistent queue while the network or the folder is unavailable.

## Invariants

- Upstream behaviour stays: the classic dictation layout (record button, prompt row, edit row), provider setup, and inserting text into the focused field.
- Every capability sits behind a setting. With the settings off, the app behaves as upstream.
- The volume keys are left alone.
- The notes folder is append-only: Shepit creates new files and never rewrites or edits an existing one.
- No audio is lost: a recording is deleted only after its note is written, flushed and closed.
- API keys and folder paths come from settings, never from code.
- New code lives in its own package; edits to upstream files are the smallest possible hook (see [upstream.md](upstream.md)).

## Module A: capture service

A foreground service of type `microphone`, here called `VoiceNoteCaptureService`.

Why a separate service: upstream ends a keyboard recording when the keyboard window hides, and ends every recording when the screen turns off (both are deliberate, see [architecture.md](architecture.md)). The floating button's recording survives a hidden keyboard only because the accessibility service owns it.

- Manifest: add `WAKE_LOCK`; declare the service with `foregroundServiceType="microphone"`, not exported.
- On start it calls `startForeground` with `FOREGROUND_SERVICE_TYPE_MICROPHONE` and takes a `PARTIAL_WAKE_LOCK` with a safety timeout (60 minutes as a starting value), released in `finally` and in `onDestroy`.
- The recording survives a hidden keyboard, an app switch, the lock screen and `ACTION_SCREEN_OFF`.
- One recording coordinator: a second start never opens a second recorder. A tap on the tile, the notification or the record button while recording stops the current recording.
- An ongoing notification shows a timer and two actions visible on the lock screen: stop and save, cancel.
- Keyboard integration: with the setting on, the keyboard starts the service instead of recording itself, and observes the service state. Reopening the keyboard shows the running recording with its timer and lets the user stop or cancel it.
- Routing on stop: a focused text field receives the text, as upstream does. No field, or a recording started in "save to file" mode, produces a note.

## Module B: lock-screen start

- `DictateCaptureTileService`, a `TileService` with a toggleable tile.
- Android refuses to start a microphone foreground service directly from a tile click. The tile calls `startActivityAndCollapse(PendingIntent)` and opens `CaptureTrampolineActivity`: transparent, `showWhenLocked`, `turnScreenOn`, `excludeFromRecents`, `noHistory`.
- The trampoline, when nothing is recording: checks the microphone permission and the saved folder. Missing either, it asks to unlock and opens the settings screen. Otherwise it starts the capture service in "save to file" mode and finishes.
- The trampoline, when recording: sends stop-and-save to the service and finishes.
- The keyboard and the widget start the service through the same trampoline, so there is one start path.
- The tile shows active or inactive, with a subtitle, in step with the recording.
- Optional: an app widget with one start/stop button that fires the same `PendingIntent`. Off by default.

## Module C: Markdown notes and the queue

**Folder setting.** A settings section for voice notes: pick a folder with `OpenDocumentTree`, persist read and write permission, show the readable path and whether the folder is writable, and offer "test write" and "reset folder".

**File name.** `YYYY-MM-DD-HHmmss.md` in device local time. If the name exists, append `-2`, `-3`, and so on.

**File content.** UTF-8, LF line endings:

```markdown
---
origin: voice
captured: YYYY-MM-DD
created_at: YYYY-MM-DDTHH:mm:ss+HH:MM
---

<transcript>
```

**Transcription.** The existing provider client and the existing language and prompt settings. A rewording prompt for notes is optional and off by default.

**Queue.**

- A finished recording is stored at once under `filesDir/voice_queue/` and registered in persistent queue state.
- States: `PENDING_TRANSCRIPTION` → `TRANSCRIBING` → `PENDING_WRITE` → `DONE`, or `FAILED`.
- A provider error, no network or a timeout leaves the audio queued and schedules a retry that waits for a connection and backs off exponentially.
- A transcript that cannot be written keeps its text in `PENDING_WRITE`, so the retry writes the file without paying for transcription again.
- Settings show the number of queued items, the last error, "retry now" and "share" for the case of a folder that cannot be reached.

## Edge cases

1. **Incoming call or lost audio focus.** Finish the recording, queue what was captured, release the wake lock.
2. **Second tap while recording** on the tile, the notification or the record button. Stops and processes the current recording.
3. **Recording under one second, or an empty transcript.** No file; a short notice; the temporary audio is removed.
4. **Long recording.** Find the provider's size limit for the audio format in use, then either split into chunks and join the text, or cap the segment length with an automatic save and a notice. Pick the simpler one that loses nothing and say which in the code.
5. **Folder permission revoked or folder deleted.** The transcript stays in `PENDING_WRITE`; a notification leads to the folder setting.
6. **Battery optimisation.** The settings section shows whether the app is exempt and links to the system screen.
7. **Trampoline on the lock screen.** It leaves no entry in Recents and does not keep focus after the service starts.

## Acceptance scenarios

Run on the Pixel 9 by the owner; the protocol is in [build-and-verify.md](build-and-verify.md).

1. **Keyboard, screen off.** Start from the classic layout, hide the keyboard, keep the screen off for two minutes or more, then stop from the keyboard or the notification. The recording is complete; the text lands in the open field, or in a note.
2. **Lock screen, tile.** With the phone locked, pull the shade and tap the tile. Recording starts without unlocking or opening the app. A second tap, or the notification action, saves a note.
3. **Offline.** In flight mode, record and stop. The audio is queued and no note exists. With the network back, the note appears and the queued audio is removed, without opening the app.
4. **Regression.** Ordinary dictation into a text field from the classic layout works as upstream; the volume keys do what they did.

Covered by unit tests rather than by hand: file names and collisions, front matter, queue transitions, and the retry that writes a `PENDING_WRITE` item without a second provider call.
