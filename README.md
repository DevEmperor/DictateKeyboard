<p align="center">
  <a href="https://dictatekeyboard.com"><img src="img/race.gif" width="720" alt="The same message on two phones. Typed, it takes 32 seconds. Spoken with Dictate, it is sent after 11."></a>
</p>

# Dictate Keyboard

An Android keyboard that writes down what you say, in any app. It listens with the speech service of your choice or with a model on the phone itself, tidies up the text if you ask it to, and is a complete keyboard for everything you would rather type.

<a href="https://play.google.com/store/apps/details?id=net.devemperor.dictate&referrer=utm_source%3Dgithub%26utm_medium%3Dbadge%26utm_campaign%3Dreadme"><img src="img/google-play.png" width="200" alt="Get it on Google Play"></a>

You pay for the app once and get every update. There is no subscription, and there are no ads and no tracking.

[Website](https://dictatekeyboard.com) | [Guide](https://github.com/DevEmperor/DictateKeyboard/wiki) | [Releases](https://github.com/DevEmperor/DictateKeyboard/releases) | [Discussions](https://github.com/DevEmperor/DictateKeyboard/discussions)

## What it does

<p>
  <img src="img/rewording.webp" width="24%" alt="An email that was dictated angrily and reworded politely with one tap">
  <img src="img/voice-message.webp" width="24%" alt="A voice message of 29 seconds, turned into text">
  <img src="img/floating-button.webp" width="24%" alt="The floating button recording above Gboard">
  <img src="img/offline.webp" width="24%" alt="A sentence dictated with the offline engine on a Galaxy A55">
</p>

- **Dictation** in about a hundred languages, with punctuation. The text can appear [while you speak](https://github.com/DevEmperor/DictateKeyboard/wiki/Realtime-and-live-preview) or when you are done, and a recording can be [as long as you like](https://github.com/DevEmperor/DictateKeyboard/wiki/Long-form-dictation).
- **[Rewording](https://github.com/DevEmperor/DictateKeyboard/wiki/Rewording-and-prompts)** with one tap: politer, shorter, as a list, in another language. Write your own prompts or take them from the community library.
- **[Voice messages and recordings](https://github.com/DevEmperor/DictateKeyboard/wiki/Transcribe-files)** become text when you share them with Dictate.
- **[A floating button](https://github.com/DevEmperor/DictateKeyboard/wiki/Floating-button)** for people who want to keep their keyboard. Dictate can also be the [voice input](https://github.com/DevEmperor/DictateKeyboard/wiki/Voice-input-for-other-apps) behind another keyboard's microphone key.
- **[Offline](https://github.com/DevEmperor/DictateKeyboard/wiki/On-device-transcription)**: speech recognition and [translation](https://github.com/DevEmperor/DictateKeyboard/wiki/Translation-bar) both run on the phone if you want them to.
- **A full keyboard** with [autocorrect](https://github.com/DevEmperor/DictateKeyboard/wiki/Typing-and-suggestions), [glide typing](https://github.com/DevEmperor/DictateKeyboard/wiki/Glide-typing-and-gestures), [clipboard history](https://github.com/DevEmperor/DictateKeyboard/wiki/Clipboard), [emoji, GIFs and stickers](https://github.com/DevEmperor/DictateKeyboard/wiki/Emoji-GIFs-and-stickers), and [themes](https://github.com/DevEmperor/DictateKeyboard/wiki/Themes-sounds-and-vibration) that include high contrast and e-ink.
- **[Wear OS](https://github.com/DevEmperor/DictateKeyboard/wiki/Wear-OS)**: dictate on your watch, with or without the phone nearby.

The [guide](https://github.com/DevEmperor/DictateKeyboard/wiki) explains every feature and every setting.

## Who does the listening

You decide during setup and can change it at any time.

| | What happens to your voice | What it costs |
|---|---|---|
| **[On the phone](https://github.com/DevEmperor/DictateKeyboard/wiki/On-device-transcription)** | Stays on the phone. You download a speech model once, for example Whisper or Parakeet. | Nothing |
| **[Your own API key](https://github.com/DevEmperor/DictateKeyboard/wiki/Transcription-providers)** | Goes straight to the provider you picked. | You pay the provider |
| **[Your own server](https://github.com/DevEmperor/DictateKeyboard/wiki/Transcription-providers#your-own-server)** | Goes to any server that speaks the OpenAI API. | Nothing |
| **[Dictate Cloud](https://github.com/DevEmperor/DictateKeyboard/wiki/Dictate-Cloud)** | Passes through a server of mine that stores neither the recording nor the text. | Prepaid minutes from Google Play |

These providers work with your own key:

- **Dictation and rewording:** OpenAI, Google Gemini, Groq, xAI, Mistral, OpenRouter, Scaleway, OVHcloud, SiliconFlow
- **Dictation:** Deepgram, AssemblyAI, ElevenLabs, Soniox, Azure Speech
- **Rewording:** Anthropic, DeepSeek, Together AI, DeepInfra, Ollama

Dictate Cloud is the only one of the four that involves a server of mine, so its source is part of this repository, in [`cloud/`](cloud/). What it records about a dictation can be read in [`meter.ts`](cloud/src/meter.ts): the account's random ID, the time and duration, the model, the cost and whether it worked. Never the recording and never the text. An account has no name and no email address. What happens to your data in general is in the [privacy policy](PRIVACY_POLICY.md).

## Building it yourself

You need JDK 21 and the Android SDK. The app runs on Android 8 and newer.

```bash
git clone https://github.com/DevEmperor/DictateKeyboard.git
cd DictateKeyboard
./gradlew :app:installDebug
```

The debug build installs next to the version from Google Play and leaves it alone.

## Contributing

Bug reports and ideas are welcome as [issues](https://github.com/DevEmperor/DictateKeyboard/issues), questions in the [discussions](https://github.com/DevEmperor/DictateKeyboard/discussions). [CONTRIBUTING.md](CONTRIBUTING.md) says what makes a report or a pull request easy to work with. Please report security problems [privately](https://github.com/DevEmperor/DictateKeyboard/security/advisories/new), as described in [SECURITY.md](SECURITY.md).

## Credits and licence

Dictate Keyboard is a fork of [FlorisBoard](https://github.com/florisboard/florisboard) by [Patrick Goldinger](https://github.com/patrickgold) and [the FlorisBoard contributors](https://github.com/florisboard/florisboard/graphs/contributors). Layouts, theming, gestures, clipboard and much of the rest of the keyboard are their work. Thank you!

Both projects are under the [Apache License 2.0](LICENSE), see also [NOTICE](NOTICE). The speech and translation models and other parts that come from elsewhere are listed in [CREDITS.md](CREDITS.md).

## Support

I build Dictate in my spare time. You can support it by [buying the app](https://play.google.com/store/apps/details?id=net.devemperor.dictate&referrer=utm_source%3Dgithub%26utm_medium%3Dsupport%26utm_campaign%3Dreadme), by [sponsoring me on GitHub](https://github.com/sponsors/DevEmperor) or [with PayPal](https://paypal.me/DevEmperor). Thank you to everyone who does!

<!-- SPONSORS:START -->
<p>
  <a href="https://github.com/cnfatman"><img src="https://github.com/cnfatman.png" width="72" alt="Codename: Fatman" title="Codename: Fatman — Dictate's first sponsor 💖"></a>
  <a href="https://github.com/george1612"><img src="https://github.com/george1612.png" width="72" alt="george1612" title="george1612"></a>
  <a href="https://github.com/nichu42"><img src="https://github.com/nichu42.png" width="72" alt="nichu42" title="nichu42"></a>
  <a href="https://github.com/4kaimar"><img src="https://github.com/4kaimar.png" width="72" alt="4kaimar" title="4kaimar"></a>
</p>
<!-- SPONSORS:END -->
