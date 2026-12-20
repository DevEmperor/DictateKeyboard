# Shepit research notes

Facts gathered from outside the repository, each with the date it was gathered. They go stale: before building on one, check it again and update the date.

## Android restrictions on the Pixel 9

Gathered 2026-12-20 from Android documentation and issue trackers. None of it has been confirmed on the device yet; scenarios 1 and 2 in [spec.md](spec.md) are that confirmation.

- **Lock screen.** No third-party widget slot next to the clock, and the two bottom shortcuts come from a fixed list. Android 16 QPR2 and later on Pixel has a widget panel reached by swiping left on the lock screen (Settings → Display & touch → Lock screen → Widgets on lock screen). The fastest native entry is the shade and a Quick Settings tile.
- **Microphone foreground service from a tile.** Calling `startForegroundService()` with type `microphone` from `TileService.onClick()` is blocked on Android 14 and later with `SecurityException` or `ForegroundServiceStartNotAllowedException` (Google issue 377528724). The working pattern is `startActivityAndCollapse(PendingIntent)` into a minimal activity that starts the service and finishes.
- **Microphone foreground service from the keyboard.** The active input method is exempt from the background-start restriction ([Android documentation](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)). The while-in-use check for `RECORD_AUDIO` on Android 14 and later is stricter, and a start with no visible activity may still throw `SecurityException`. Starting through the same trampoline activity avoids the question.

## Forks of the upstream

Gathered 2026-12-20; 149 forks existed. No fork combines screen-off recording, a lock-screen start and Markdown files, and none uses `showWhenLocked`. Use these as references, not as a base.

| Repository | Useful for |
|---|---|
| [pshaddad89/DictateKeyboard](https://github.com/pshaddad89/DictateKeyboard) | A `TileService` in this same codebase (based on 6.5.0). Main reference for the tile. |
| [trevornk/ramblr](https://github.com/trevornk/ramblr) | A separate project: microphone foreground service with a partial wake lock for screen-off recording. Main reference for the capture service. |
| [Luxx1993/unisono-diktat](https://github.com/Luxx1993/unisono-diktat) | An app widget. Reference for the widget idea only; the fork has drifted far from upstream. |
| [Ivan-Malinovski/slim-dictate](https://github.com/Ivan-Malinovski/slim-dictate) | A slimmed fork centred on the floating pill. Background reading. |
| [DovieW/android-dictation](https://github.com/DovieW/android-dictation) | Start by holding volume down. Not used: Shepit leaves the volume keys alone. |

## Transcription model

Gathered 2026-12-20. `openai/gpt-4o-mini-transcribe` through OpenRouter, about $0.18 per hour of audio, chosen for keeping Latin-script terms intact inside Russian speech. The size limit for one audio request is not yet established; edge case 4 in [spec.md](spec.md) depends on it.

## Build and test environments

Gathered 2026-12-20 from a web search, mostly vendor pages; prices and features were not verified first-hand. The decision taken from it is in [build-and-verify.md](build-and-verify.md).

Three separate needs: (A) build and unit tests, (B) an emulator for the tile, the lock screen and foreground services, which needs KVM, (C) a real Pixel for Doze and screen-off recording.

| Service | Covers | Notes |
|---|---|---|
| [GitHub Actions](https://github.com/ReactiveCircus/android-emulator-runner) | A, B | Hosted runners; the emulator runs through `android-emulator-runner` with KVM. |
| [Depot CI](https://depot.dev/blog/now-available-nested-virtualization-on-depot-ci) | A, B | Nested virtualisation on by default; at least 4 vCPUs advised for the emulator. |
| [Limrun](https://limrun.com/kb/android-emulator-for-ai-agents/) | B | Android 14 to 17 emulators reached over MCP, a CLI or an ADB tunnel. |
| [Genymotion SaaS](https://www.genymotion.com/ai-agents-genymotion/) | B | Cloud emulators with a CLI, ADB and an HTTP API. |
| [PillDrops](https://pilldrops.com/cloud-android-emulator) | B | Emulators in microVMs; Android 14 only, below the target versions. |
| [Emuly](https://www.everydev.ai/tools/emuly) | B | An emulator inside a GitHub Codespace, open source. |
| [TestMu AI](https://www.testmuai.com/support/docs/audio-injection/) | C | Real Pixel 9 with audio injection; from $199 a month billed yearly. |
| Firebase Test Lab | C | Physical devices; published prices disagree between sources. |
| [Orgo](https://orgo.ai/pricing) | none | Linux and Windows desktops for agents, no Android. The $29 plan has 1 vCPU and 4 GB of RAM, too small for this build. |
| Daytona, Modal | A | KVM only on request, so no emulator out of the box. |
