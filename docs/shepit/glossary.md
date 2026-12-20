# Shepit glossary

Words used in this repository's docs, tasks and code with a meaning a newcomer would not guess.

| Term | Meaning |
|---|---|
| **Shepit** | This product: a voice keyboard for Android that also captures voice notes. The repository is `dimamorar/shepit`. |
| **Upstream** | [DevEmperor/DictateKeyboard](https://github.com/DevEmperor/DictateKeyboard), also called Dictate. The app Shepit is forked from and keeps merging. |
| **FlorisBoard** | The open-source keyboard Dictate is forked from. It is why the code package is `dev.patrickgold.florisboard`. |
| **IME** | Input method editor: Android's term for a keyboard app. `FlorisImeService` is the keyboard's service. |
| **Classic layout** | Upstream's dictation layout: a large record button, a row of prompts, a row of edit actions. Called "legacy" in code (`DictateLegacyLayout`). |
| **Dictation** | One pass from starting the microphone to text landing somewhere. |
| **Rewording** | Sending a transcript through an LLM prompt to fix, translate or restyle it. |
| **Prompt** | A saved rewording instruction, shown as a button in the prompt row. |
| **Provider** | A speech or LLM service the app calls: OpenRouter, OpenAI, a local model and others. |
| **BYOK** | Bring your own key: the user enters their own provider API key; no server of ours is involved. |
| **Sink** | Where a dictation's text is written. `DictationSink` in code. |
| **Floating button** | Upstream's overlay bubble for dictating while another keyboard is open. It needs the accessibility service. Shepit's capture path does not depend on it. |
| **Stash** | Upstream's word for ending a recording early while keeping its audio for a resend (`stashRecording`). |
| **Capture service** | Shepit's planned foreground service that owns a recording independently of the keyboard window (`VoiceNoteCaptureService`). |
| **FGS** | Foreground service: an Android service the user can see as a notification, allowed to keep running in the background. A microphone FGS has its own start restrictions. |
| **Wake lock** | A request that keeps the CPU running with the screen off. Different from "keep screen awake", which keeps the display on. |
| **Trampoline** | A transparent activity that exists only to start something the caller is not allowed to start itself, then finishes at once. |
| **Tile** | A Quick Settings tile in the notification shade, reachable from the lock screen. |
| **SAF** | Storage Access Framework: Android's folder picker and the permission to write into the picked folder. |
| **Notes folder** | The SAF folder the user picked for voice notes. For the owner it is the `raw/` inbox of an Obsidian vault. Append-only for Shepit. |
| **Queue** | The persistent list of recordings waiting for transcription or for their file to be written. |
| **Slice** | One independently shippable step of an epic: one Beads task, one branch, one PR. |
| **Ledger** | The list in [upstream.md](upstream.md) of every place Shepit differs from upstream. |
| **Device run** | A check performed by the owner on the physical Pixel 9. |
