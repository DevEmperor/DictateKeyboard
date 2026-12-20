# Shepit

A voice keyboard for Android that makes talking to your phone, and to the agents behind it, the easy way in.

Speak into any app instead of typing. Have the text cleaned up, translated or restyled by the model you choose. Capture a thought from the lock screen and find it as a Markdown note in your Obsidian vault. Bring your own provider keys or run a model on the device; Shepit has no server of its own.

Shepit is a fork of [Dictate Keyboard](https://github.com/DevEmperor/DictateKeyboard) by DevEmperor, which is built on [FlorisBoard](https://github.com/florisboard/florisboard).

## Status

Early. The code is upstream Dictate Keyboard plus the documentation and build setup in this repository; the Shepit features below are specified and not yet built. It is developed for one device, a Pixel 9 on Android 16 and 17, and is not published on any store.

## What Shepit adds

| | |
|---|---|
| **Recording that keeps going** | Start dictating from the keyboard, put the phone in your pocket, stop when you are done. The recording survives a hidden keyboard and a dark screen. |
| **Start from the lock screen** | A Quick Settings tile starts and stops a recording without unlocking. |
| **Notes as files** | A transcript becomes a new Markdown file in a folder you pick, such as the inbox of an Obsidian vault. Nothing is lost offline: audio waits in a queue and is transcribed when the network returns. |

The full description is in [docs/shepit/spec.md](docs/shepit/spec.md).

## What comes from upstream

Everything that already makes this a complete keyboard:

- dictation with cloud providers (OpenAI, OpenRouter, Google Gemini, Deepgram and others), a server of your own, or on-device models;
- real-time transcription and long-form dictation;
- rewording prompts driven by an LLM;
- a full typing keyboard with glide typing, prediction and autocorrect;
- a floating dictation button for use over another keyboard, and a system voice-input service.

Upstream's [README](https://github.com/DevEmperor/DictateKeyboard#readme) documents these in detail.

## Build

You need JDK 17 and an Android SDK. Two native libraries are fetched or built once per clone:

```sh
tools/fetch-sherpa-onnx.sh
tools/bergamot/build-android.sh
./gradlew :app:assembleDebug
```

Every pull request is built and unit-tested by GitHub Actions, and the debug APK is attached to the run. Details: [docs/shepit/build-and-verify.md](docs/shepit/build-and-verify.md).

## Documentation

| | |
|---|---|
| [AGENTS.md](AGENTS.md) | Start here if you are a coding agent, or a person who wants the rules in one page. |
| [docs/shepit/spec.md](docs/shepit/spec.md) | What Shepit adds and how it is accepted. |
| [docs/shepit/architecture.md](docs/shepit/architecture.md) | The upstream code it touches and the design on top. |
| [docs/shepit/research.md](docs/shepit/research.md) | Android restrictions, related forks, services considered. |
| [docs/shepit/upstream.md](docs/shepit/upstream.md) | How Shepit stays in step with upstream, and every place it differs. |
| [docs/shepit/build-and-verify.md](docs/shepit/build-and-verify.md) | Building, CI, and checking a build on the device. |
| [docs/shepit/glossary.md](docs/shepit/glossary.md) | The vocabulary. |

## Relationship to upstream

Shepit merges upstream regularly and keeps its own code apart from upstream's, so fixes and new speech models keep arriving. Parts of upstream that Shepit does not use, such as the paid credit service and the Wear OS app, remain in the tree unchanged.

If you want a polished, supported dictation keyboard, install [Dictate Keyboard](https://github.com/DevEmperor/DictateKeyboard) itself. Bugs in upstream features belong in the upstream tracker.

## License and attribution

Apache License 2.0, the same as upstream. See [LICENSE](LICENSE).

- Dictate Keyboard: Copyright DevEmperor.
- FlorisBoard: Copyright The FlorisBoard Contributors; original author Patrick Goldinger.
- On-device speech models, the Bergamot translation engine and the other bundled or downloaded components are credited in [NOTICE](NOTICE).
