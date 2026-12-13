<div align="center">

<img src="img/Icon_512x512_2_round.png" alt="Dictate Keyboard logo" width="120">

# Dictate Keyboard

### Speak instead of type — in any app.

A powerful AI keyboard for dictation, real-time transcription and typing — with Whisper and many
more speech engines, in the cloud or on your phone.

<p>
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/license-Apache--2.0-30B7E6?labelColor=1b1e2b"></a>
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%206%2B-30B7E6?labelColor=1b1e2b">
</p>

<p>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white">
</p>

</div>

---

## 🍴 About this fork

This is [johnsonjsyuen/DictateKeyboard](https://github.com/johnsonjsyuen/DictateKeyboard), a fork of
[DevEmperor/DictateKeyboard](https://github.com/DevEmperor/DictateKeyboard). It tracks upstream
(currently v6.4.0), so everything below about Dictate still applies. What is different for you as a user:

- **More on-device (offline) speech models.** They are under **Settings → AI providers → On-device
  (offline)**, next to everything upstream offers (see the table below).
- **Most of the new models need a 64-bit ARM phone.** Granite, Cohere, Qwen3 and Moonshine run on a
  separate native engine that only exists for ARM64. They are hidden on other devices. Parakeet
  Unified and Nemotron run everywhere upstream's models do.
- **Faster on recent phones.** That engine automatically uses a faster build on processors with
  ARMv8.2 dot-product support (most phones from about 2018 on) and falls back to a compatible one
  on older chips.
- **Newer speech runtime.** sherpa-onnx 1.13.8 instead of upstream's 1.13.3. Among other fixes, it
  repairs live decoding for NVIDIA's streaming models.
- **Big downloads, more memory.** These models are 0.2–2.3 GB each and need at least that much free
  RAM while transcribing. Speed depends heavily on the phone, so try a smaller one first if a large
  one feels slow.
- **Downloads come from Hugging Face.** The new models are fetched from their Hugging Face
  repositories, not from upstream's GitHub mirror. Upstream's privacy policy does not mention this.
  As with every on-device model, your audio never leaves the phone. If you want the whole dictation
  workflow offline, also disable any cloud rewording you have configured.
- **Installable test builds, not the Play Store.** This fork is not on Google Play; see
  [Getting the APK](#getting-the-apk) below.

### Models in this fork

Each is downloaded separately from the APK. Model files and native runtime revisions are pinned
(Hugging Face commits, CrispASR v0.8.57), and every file is verified by size and SHA-256 before
installation. After that, transcription runs without a network connection.

| Model | Download | Languages | Notes |
|---|---|---|---|
| Granite Speech 4.1 2B (IBM) | ~2.27 GB | en, fr, de, es, pt, ja | Open ASR avg 5.33, punctuated output. ARM64. |
| Cohere Transcribe 2 (Q4_K) | ~1.25 GB | 14 | Verbatim text with automatic or manual language selection. ARM64. |
| Cohere Transcribe 2 Nano (Q4_K) | ~284 MB | 14 | Same language options and output mode in a smaller model. ARM64. |
| Cohere Transcribe | ~1.51 GB | 14 | Open ASR avg 5.42. Cannot detect the language: set your input language, or it assumes English. ARM64. |
| Qwen3-ASR 1.7B (Q5_K / Q4_K) | ~1.74 / 1.49 GB | 30 | Detects the language itself; Q5_K is slightly more accurate. ARM64. |
| Qwen3-ASR 0.6B (Q4_K) | ~0.63 GB | 30 | About a third of the 1.7B's compute. ARM64. |
| Parakeet Unified English (NVIDIA) | ~0.66 GB | en | Open ASR avg 5.91 at Parakeet speed (sherpa-onnx). |
| Moonshine Medium | ~0.19 GB | en | Small and fast. ARM64. |
| Nemotron 3.5 Streaming (NVIDIA, live) | ~0.68 GB | 28 | Live transcription while you speak (sherpa-onnx). |

All except Nemotron are batch models: they return text after recording stops. Working RAM exceeds
the download size; latency and memory use depend on the phone.

### Getting the APK

**Download:** [main debug builds](https://github.com/johnsonjsyuen/DictateKeyboard/releases).
Each successful push to `main` publishes a separate prerelease with `DictateKeyboard-debug.apk` and
its SHA-256 checksum. Open the newest main debug build and download the APK from its assets. A push
containing several commits builds the tip commit.

These are debuggable development builds, signed with a fixed public CI-only key. They install as
`net.devemperor.dictate.debug` alongside the official app, so the two don't share settings or
history, and each CI build can update the previous one. If you already have a locally signed debug
build, uninstall it first (this deletes its app data).

Pull requests targeting `main` build their head commit. PRs from this repository also create a
clearly labeled **PR prerelease**, and CI downloads its APK to check publication before merging. Fork
PRs are build-only, and PR prereleases never become the latest stable release. The
[workflow](.github/workflows/android-apk.yml) runs once it is on `main` and GitHub Actions is
enabled; repository policy must allow its release job `contents: write` permission.

### Building it yourself

The GGUF models (Granite, Cohere, Qwen3, Moonshine) run on a native CrispASR/ggml runtime that is
built twice: a baseline armv8-a library and an ARMv8.2 dot-product + fp16 one, which the app loads
when `/proc/cpuinfo` shows every core supports it.

Build prerequisites:
- JDK 21: a standard OpenJDK (GraalVM's jlink failed the Android SDK image transform).
- Android SDK and build-tools 36.
- NDK 27.0.12077973 for the standalone native build. Gradle uses the project's own NDK declaration
  independently; the native library is prebuilt with the pinned NDK below.
- CMake 3.22+, a C/C++ compiler, Git and Python 3.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.0.12077973"
# Set JAVA_HOME to a standard installed JDK 21.
tools/fetch-sherpa-onnx.sh
tools/build-qwen-native.sh android
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-configuration-cache --max-workers=2 \
  -Dorg.gradle.jvmargs=-Xmx2048m -Pkotlin.compiler.execution.strategy=in-process
```

`tools/build-qwen-native.sh` downloads the pinned CrispASR source into the ignored
`build/qwen-native/source`. It builds only the Qwen3-ASR, Granite Speech, Cohere and Moonshine
backends and their CPU dependencies, then copies both ARM64 libraries (`libdictate-crispasr.so`,
`libdictate-crispasr-dotprod.so`) into `jniLibs`. `CRISPASR_SOURCE` may point to a clean checkout of
the exact pinned revision. The libraries statically link ggml and the C++ runtime and use 16 KB ELF
alignment, and the build fails clearly if they are missing. Other ABIs keep the existing engines and
do not offer the GGUF models.

Native host regression tests: `tools/test-qwen-native.sh`.
- **Qwen check:** with a downloaded model and a little-endian float32 mono 16 kHz fixture,
  `tools/test-qwen-native.sh MODEL.gguf AUDIO.f32` runs two transcriptions with the same loaded
  model. The JFK smoke test was validated on the build host.
- **Any backend:** `build/qwen-native/host/crispasr-smoke BACKEND MODEL.gguf AUDIO.f32 [language]`.
- For either Transcribe 2 size, use backend `cohere-v2`. Omit the language for detection or pass a code such as `en`.
- **On a phone:** the Android ARM64 library is cross-compiled, so inference on a physical device is
  a separate acceptance check.

The local debug APK is `app/build/outputs/apk/debug/app-debug.apk` (package
`net.devemperor.dictate.debug`). It updates an existing debug installation only when the signing
certificate matches. Runtime and model attributions and licenses are in [NOTICE](NOTICE) and the
APK's `assets/licenses/qwen-native.txt`.

---

## 🎬 See it in action

<table>
  <tr>
    <td width="330" align="center">
      <img src="img/dictate_demo.gif" alt="Dictate in action" width="300">
    </td>
    <td valign="middle">
      <h3>Speak, and it's typed.</h3>
      Tap the mic, talk naturally, and watch clean, punctuated text land in <b>any</b> app —
      in real time. Prefer keys? Glide-type with word suggestions and autocorrect. Need it
      more formal, translated or summarised? Hand it to an AI rewording prompt.
    </td>
  </tr>
</table>

<br>

## 📸 Screenshots

<table>
  <tr>
    <td><img src="img/banner_01_en-EN.png" width="175" alt="Dictating into a note: the keyboard shows the running recording time"></td>
    <td><img src="img/banner_02_en-EN.png" width="175" alt="The dictated paragraph in the note, punctuated automatically"></td>
    <td><img src="img/banner_07_en-EN.png" width="175" alt="The floating dictation button recording in a note, above the keyboard"></td>
    <td><img src="img/banner_04_en-EN.png" width="175" alt="The AI prompts panel, with the paragraph translated into French"></td>
  </tr>
  <tr>
    <td><img src="img/banner_03_en-EN.png" width="175" alt="The AI providers screen, with one provider for transcription and another for rewording"></td>
    <td><img src="img/banner_05_en-EN.png" width="175" alt="Editing a custom rewording prompt"></td>
    <td><img src="img/banner_06_en-EN.png" width="175" alt="The keyboard in light mode, with its tool panel: clipboard, emoji, floating button, one-handed mode"></td>
    <td><img src="img/banner_08_en-EN.png" width="175" alt="Dictating on a Wear OS watch"></td>
  </tr>
</table>

<br>

## 📲 Installation

Install the APK from this fork's releases — see [Getting the APK](#getting-the-apk) above.

<br>

## ✨ What is Dictate?

**Dictate** is an easy-to-use keyboard for transcribing and dictating. The speech engine is
yours to choose — OpenAI's [Whisper](https://openai.com/index/whisper/) and newer transcription
models, Google Gemini, Deepgram, Soniox, ElevenLabs and many more, or a model that runs on the
phone itself — with accurate results in over a hundred languages, complete with punctuation —
plus custom AI rewording powered by leading models from OpenAI, Anthropic, Google Gemini and many
other providers.

Instead of pecking at keys, just tap the microphone — or hold it like a voice message and
let go to send — and watch your words appear in real time as clean, formatted text in any
app, online or entirely offline. Prefer to type? Dictate is a complete keyboard too, with
glide typing, next-word prediction and an autocorrect that reads your fingers rather than
your typos. Need the text more formal, translated, summarised, or fixed-up? Hand it to a
rewording prompt and let the model do the work. With the floating button you can even
dictate straight into apps while another keyboard is open.

There are three ways to power it, and you pick one during setup: **your own API key** with the
provider of your choice, **a server of your own**, or **a model on the device** with no network at
all.

<br>

## 🎤 Features

- **Voice dictation with the engine you choose** — Whisper, Gemini, Deepgram, Soniox, ElevenLabs and more: highly accurate speech-to-text in over a hundred languages, with automatic punctuation. It's so sensitive you can literally *whisper* and still get a clean transcription.
- **Push to talk** — hold the mic key and speak, let go and it's sent, like a voice message. Slide left to throw the recording away, drag up to lock it hands-free. A quick tap still works the way it always did.
- **Use Dictate from any keyboard** — Dictate registers as a system-wide voice input, so the mic key in other keyboards and apps can transcribe through Dictate, with your provider, prompts and on-device models. No accessibility permission needed, so it also works in apps that block it.
- **Dictation with a screen reader** — TalkBack finds the mic and the other Smartbar buttons by name and presses them with a double tap. Transcribing, rewording, retries and errors are read out, and the start of a recording is felt as a vibration rather than spoken over your first words. Typing on the letter keys with a screen reader is not there yet.
- **Real-time transcription** — watch your words appear live as you speak, streaming from OpenAI, Google Gemini, Deepgram, Soniox, AssemblyAI, ElevenLabs or xAI. Deepgram's **Flux** models decide for themselves when a turn has ended instead of waiting out a silence timer.
- **On-device transcription — now live, too** — dictate completely offline with a downloadable model: no internet needed and nothing ever leaves your phone. Streaming models write as you speak in ten languages, and for one-shot accuracy there is Whisper, NVIDIA Parakeet (25 European languages), Canary (English, German, French and Spanish in a third of the space) and models specialised in English, German, Russian or Chinese — German and English among them at around 140 MB, with their own punctuation. **Dolphin** adds 40 Eastern languages — Hindi, Arabic, Persian, Thai, Vietnamese, Bengali, Tamil, Urdu and more — in 105 MB, where Whisper answers Hindi in the wrong script. Hold the send button to run just one dictation locally without switching providers, and models free their memory again when idle. Models keep downloading in the background even if you leave the app.
- **Share a voice message and read it** — Dictate is in the share sheet for audio and video, so a voice message from any app can be handed straight to it. A screen opens and starts transcribing by itself; the result is searchable, and long files are handled in pieces rather than turned away.
- **Transcription history** — every dictation is saved to a searchable history you can re-insert, replay, re-transcribe or pin, with full control over how long audio is kept. Point it at a folder and each new dictation is written there as a plain text file the moment it is finished, optionally with its recording — Dictate only writes the files, so whatever already syncs that folder (a cloud client, a script, your own tooling) picks them up without an account or a token ever being handed over.
- **Long-form dictation** — speak for as long as you like: long recordings are transcribed in the background in segments, so you get your text sooner and never hit a length limit. An optional on-device Smart Turn model cuts at finished thoughts instead of at every pause.
- **Glide typing, suggestions & autocorrect** — Dictate is a complete typing keyboard too: swipe across the keys to type whole words, with dictionaries for over forty languages — Arabic, Bengali, Finnish, Hindi, Indonesian, Tamil and Urdu among them — spell check and an autocorrect that decides from where your fingers actually landed rather than from the finished word. How eagerly it corrects is yours to set, the word the space bar is about to take is marked in your accent colour, and backspace right after a correction gives back exactly what you typed. It offers the next word before you type it — weighing the two words before the cursor, in every language it ships data for, not just English — and any word can be added to your dictionary with a long press. It also **learns the words you type** (on by default, switchable): a name or term no dictionary knows is kept once you have typed it often enough, so it stops being marked as a mistake — on this device only, never from incognito mode, password fields or dictation, and all of it in a list you can read and prune.
- **Classic keyboard-free dictation layout** — bring back the pure, voice-first screen from Dictate 3: lock it in, or keep it just a swipe away from the full keyboard — now with a fully customizable action row (drag & drop), an Enter-key symbol popup and long-form controls.
- **Wear OS keyboard** — dictate straight from your watch, tethered through your phone or fully standalone.
- **Floating dictation button** — dictate straight into **any** app, even when another keyboard is active. Pick from six styles (Pill, Ring, Orb, the audio-reactive Cloud and the new Aurora and Lattice orbs), watch a live waveform while you speak, drag it anywhere with edge-snapping, set its color and size, and long-press for rewording — or for a **freeform voice command**: just say what you want and the AI does it, using any selected text as context.
- **AI rewording & rewriting** — turn a selection into something more formal, casual, translated, summarised, or anything you define with custom prompts, with adjustable reasoning effort. Give it a command word and you stop reaching for a button at all: a dictation that opens with it — “Jarvis, make this more formal” — is the instruction, not the text.
- **Prompt library** — browse a built-in collection of rewording prompts and install them in a tap.
- **Dictation statistics** — track how much you've dictated and typed, with milestones and a home-screen overview.
- **Cleaner transcripts, cheaper uploads** — long silences are trimmed out of a recording before it is sent, and it can be sped up without your voice going higher: providers bill by audio length, so a recording a third shorter costs a third less. Long dictations are packed rather than refused, and can be split into paragraphs automatically at sentence boundaries.
- **Contact names, without the address book** — put your contacts' names into the personal dictionary so the keyboard stops underlining them and starts suggesting them. Dictate never asks for contacts permission: you pick the names through a picker, or import a vCard. Nothing is read that you did not hand over.
- **Find & replace rules** — automatically fix recurring words, names or phrases in every transcript.
- **Single-call multimodal mode** — let one audio-capable AI model transcribe *and* format in a single request, for lower latency and cost.
- **Custom prompts & snippets** — build your own reword actions; reusable text snippets (a prompt written in `[square brackets]`) are inserted instantly without an API call. Give a snippet a typing shortcut and it expands as you type: `r5` plus a space becomes the whole block, and one backspace puts the shortcut back.
- **GIF search** — search and insert GIFs right from the keyboard, powered by [KLIPY](https://klipy.com). Add your own free KLIPY API key (bring-your-own-key, like the AI providers); search terms are only sent while the GIF panel is open.
- **Your own stickers** — point the keyboard at a folder of your own images and insert them straight into a chat. Subfolders become tabs, long-press pins a favourite or deletes the file, and nothing leaves the device. Share a sticker to Dictate from WhatsApp, Telegram or anywhere else and it lands in the folder.
- **Scan text** — photograph an IBAN, a serial number or an address on an envelope and tap the part of it you want in the field. Recognition runs on the device, no camera permission is asked for, and the photo is deleted as soon as it has been read.
- **Offline translation** — tap Translate in the Smartbar, type in your language and the translation appears in the text field as you go; press Enter and it is sent. Runs entirely on the phone with Mozilla's Firefox Translations models: 49 languages including Hindi, Japanese and Arabic, downloaded one at a time (30–75 MB each), and nothing you type leaves the device.
- **Searchable settings** — find any option by name and jump straight to it, no digging through menus.
- **Backup & restore** — take your whole setup to a new phone: preferences, rewording prompts, personal dictionary and learned words, themes, layouts. You choose what goes in, and an archive can be made **without** your API keys or passwords — so it can be handed to someone else or attached to a bug report without leaking anything.
- **Bring your own key & provider** — use your own API key with OpenAI, Google Gemini, Groq, Mistral, OpenRouter, Anthropic, xAI, Soniox, Deepgram, AssemblyAI, ElevenLabs, Azure Speech and other compatible endpoints, so you stay in control of usage and cost. xAI's Grok Voice Transcribe costs ten cents an hour of audio, and twenty streamed live. Azure runs Microsoft's own MAI-Transcribe, which detects across 60 languages and follows a switch mid-sentence. Gemini transcribes with Google's dedicated speech-to-text models rather than a chat model under instruction, and if you speak more than one language you can say which ones instead of picking one and hoping. Where a provider runs its data where you are — Soniox has projects in the EU, Japan and India, OpenRouter an EU entry point — the region is a field in the provider editor, and it moves live streaming with it rather than leaving that one request on another continent. For audio and text that never leave the EU at all, **Scaleway** (Paris) and **OVHcloud** (Gravelines) transcribe and reword in France, under the GDPR and with zero data retention.
- **Self-hosting friendly** — point Dictate at a server of your own for transcription, rewording and even live streaming, and let it wake a sleeping GPU machine before the first request arrives.
- **A real, full keyboard** *(courtesy of the FlorisBoard base):*
  - Huge variety of keyboard layouts and easy language/subtype switching, including **phonetic Russian** (ЯШЕРТЫ) beside ЙЦУКЕН
  - **French finds its accents from the plain letters** — `ho` reaches *hôte* and *hôtel*, and an unaccented spelling still gets its accent back
  - **Chinese input** with Pinyin and a candidate row, alongside the Zhengma shape-based method
  - Full theme customization with day/night presets and automatic switching, plus bundled themes of our own: **Glass** and **Glass Clear** (translucent, so the app you are in tints the keyboard), **Sand**, **Deep**, and an **E-Ink** pair whose flat monochrome suits an e-reader panel
  - A **high-contrast** day/night pair behind one switch on the theme screen, for anyone who needs the keyboard to be readable rather than pretty: every letter, icon and hint measured at **7:1 or better** (WCAG AAA for body text) against the surface it is actually drawn on, outlined keys, nothing translucent, and no accent colour allowed to weaken it. The numbers are held by a test, not by an opinion
  - Emoji keyboard with search in **51 languages** — look for "heart", "心" or "قلب" and land on the same emoji — plus **emoji suggestions while you type** in about fifty languages and an optional row of your pinned and recent emojis
  - A searchable clipboard that offers what you just copied, tracking parameters stripped from pasted links, an inline calculator, a selection counter, jumps to the start and end of the field, and an incognito mode that remembers nothing
  - A **text editing panel** — a cursor pad that repeats when held, a *Select* key that turns the arrows into a selection, and cut/copy/paste next to them, so fixing a typo in the middle of a paragraph does not mean aiming at it with a fingertip
  - **Your own symbol pages** — put the symbols you actually use on both symbol pages, each key with long presses of your choosing: tap a key in a picture of the page, pick from a palette or paste anything, an e-mail address included. A layout can be shared as a file and travels in the backup with your settings
  - One-handed / compact mode, a **split keyboard** for two thumbs on a tablet or an unfolded foldable, gesture actions, customizable key sound & haptic feedback
- **Privacy-respecting by design** — no tracking, and your audio goes only to the provider you configure. Whether you choose a key, a server of your own or an on-device model, Dictate never talks to us at all.

<p align="center"><i>Bring your own API key — Dictate works with:</i></p>
<p align="center">
  <b>Dictation &amp; rewording</b><br>
  <img alt="OpenAI" src="https://img.shields.io/badge/OpenAI-412991?logo=openai&logoColor=white">
  <img alt="Google Gemini" src="https://img.shields.io/badge/Google%20Gemini-4285F4?logo=googlegemini&logoColor=white">
  <img alt="Groq" src="https://img.shields.io/badge/Groq-F55036">
  <img alt="xAI" src="https://img.shields.io/badge/xAI-000000?logo=x&logoColor=white">
  <img alt="Mistral" src="https://img.shields.io/badge/Mistral-FA520F">
  <img alt="OpenRouter" src="https://img.shields.io/badge/OpenRouter-6467F2">
  <img alt="Scaleway" src="https://img.shields.io/badge/Scaleway-4F0599">
  <img alt="OVHcloud" src="https://img.shields.io/badge/OVHcloud-123F6D">
  <img alt="SiliconFlow" src="https://img.shields.io/badge/SiliconFlow-7C3AED">
</p>
<p align="center">
  <b>Dictation only</b><br>
  <img alt="Deepgram" src="https://img.shields.io/badge/Deepgram-13EF93?labelColor=101820">
  <img alt="AssemblyAI" src="https://img.shields.io/badge/AssemblyAI-5D5DFF">
  <img alt="ElevenLabs" src="https://img.shields.io/badge/ElevenLabs-111111">
  <img alt="Soniox" src="https://img.shields.io/badge/Soniox-2A6DF4">
  <img alt="Azure Speech" src="https://img.shields.io/badge/Azure%20Speech-0078D4?logo=microsoftazure&logoColor=white">
</p>
<p align="center">
  <b>Rewording only</b><br>
  <img alt="Anthropic" src="https://img.shields.io/badge/Anthropic-D97757?logo=anthropic&logoColor=white">
  <img alt="DeepSeek" src="https://img.shields.io/badge/DeepSeek-4D6BFE">
  <img alt="Together AI" src="https://img.shields.io/badge/Together%20AI-0F6FFF">
  <img alt="DeepInfra" src="https://img.shields.io/badge/DeepInfra-111111">
  <img alt="Ollama" src="https://img.shields.io/badge/Ollama-111111?logo=ollama&logoColor=white">
</p>
<p align="center"><i>…or a server of your own, or a model on the phone that needs no key at all.</i></p>

<br>

## 🖥️ Using your own server

Dictate speaks the plain OpenAI API, so any server that does too can handle your dictation —
[Speaches](https://github.com/speaches-ai/speaches), faster-whisper-server, `whisper.cpp`'s server,
vLLM, or something you wrote yourself. Nothing is hardcoded about it:

1. **Settings → AI providers → Add your own server**
2. **Base URL** — the address of your server *including the trailing `/v1/`*, e.g.
   `http://192.168.1.20:8000/v1/`. Dictate appends `audio/transcriptions` and `chat/completions`
   to it. Plain `http://` on your own network is fine.
3. **API key** — leave it empty if your server does not ask for one. No `Authorization` header is
   sent then.
4. **Transcription model** — browse your server's `/v1/models`, or just type the model id by hand.
   Servers that expose no catalog, or a non-standard one, work fine that way.
5. Pick it as the active provider for transcription, rewording, or both.

Two things worth knowing: **`localhost` means the phone, not the machine your server runs on** —
use its address on your network. And if your server also speaks the OpenAI *realtime* protocol
under `/v1/realtime`, switch on **Real-time streaming** in the same editor to dictate live.

**A server that sleeps between jobs** — a GPU machine woken on demand, or one that unloads its
model when idle — can be told so: switch on **Wake up early**, and Dictate sends it an empty
`/models` request as soon as it knows the server will be needed — when a recording starts if it
transcribes, when a rewording is certain if it rewords. It then has the length of your dictation
to come up, instead of you waiting for it.

**Ollama is a special case.** It serves no `/v1/audio/transcriptions`, so it can only reword. Run a
speech server next to it for dictation — or use the on-device engine below and skip servers
entirely.

**No server at all:** Dictate can also transcribe **fully on your device** with a downloadable
model (Whisper, Parakeet, FastConformer, Canary, GigaAM, SenseVoice, Dolphin, Cohere Transcribe 2 Nano
on ARM64, or a live-typing Kroko model). No account, no network, no audio leaving the phone.
Find these options in the setup wizard and under *Settings → AI providers → On-device (offline)*.

<br>

## 🧱 Built on FlorisBoard

Dictate Keyboard is a fork of [**FlorisBoard**](https://github.com/florisboard/florisboard),
an open-source, privacy-respecting keyboard created by
[Patrick Goldinger](https://github.com/patrickgold) and
[The FlorisBoard Contributors](https://github.com/florisboard/florisboard/graphs/contributors).
Their work provides the entire keyboard foundation — layouts, theming, gesture handling,
clipboard tools and the IME plumbing — on top of which Dictate adds its voice-dictation and
AI-rewording layer.

Huge thanks to the FlorisBoard team. FlorisBoard is licensed under the Apache License 2.0;
see [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE) for full attribution.

<br>

## 🤝 Contributing

The best way to help right now is to **open an issue** in this repository
with bug reports, ideas or feedback. Full contribution and community guidelines will be
published as the project matures. Thank you! 🙏

**Found a security problem?** Please don't open a public issue for it — report it privately as
described in [`SECURITY.md`](SECURITY.md), which also says what is in scope, what isn't, and what
to expect.

<br>

## 📄 License & attribution

Dictate Keyboard is released under the terms of the
[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

- This project is a fork of **FlorisBoard** — Copyright © The FlorisBoard Contributors,
  licensed under Apache-2.0.
- See [`LICENSE`](LICENSE) for the full license text and [`NOTICE`](NOTICE) for required
  attribution notices.
- On-device transcription uses [OpenAI Whisper](https://openai.com/index/whisper/) (MIT),
  NVIDIA's [Parakeet](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3),
  [Canary](https://huggingface.co/nvidia/canary-180m-flash) and
  [FastConformer](https://huggingface.co/nvidia/stt_de_fastconformer_hybrid_large_pc) models,
  moondream's [Parakeet Ultra](https://huggingface.co/moondream/parakeet-ultra) post-train and the
  primeline German fine-tune (CC-BY-4.0),
  [GigaAM](https://github.com/salute-developers/GigaAM) for Russian (MIT),
  [Dolphin](https://github.com/DataoceanAI/Dolphin) by DataoceanAI and Tsinghua University for 40
  Eastern languages (Apache-2.0),
  and — for live transcription — the [Kroko ASR](https://huggingface.co/Banafo/Kroko-ASR)
  community models by Banafo (CC-BY-SA). They are exported to ONNX by
  [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) — except Parakeet Ultra, whose weights are
  substituted into sherpa-onnx's own Parakeet graph, since upstream publishes no ONNX build.
- The Lattice button design is ported from
  [thinking-orbs](https://github.com/Jakubantalik/thinking-orbs) by Jakub Antalik (MIT).
- Offline translation uses Mozilla's [Firefox Translations](https://github.com/mozilla/translations)
  models and its Bergamot engine (MPL-2.0), built on [Marian NMT](https://marian-nmt.github.io) (MIT).
- GIF search is powered by [KLIPY](https://klipy.com); GIFs are served by KLIPY under their terms.
