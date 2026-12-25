# Contributing

Thank you for wanting to help. Dictate Keyboard is a spare-time project of one person, so the more you can say
up front, the sooner something comes of it.

## Reporting a bug

Open an [issue](https://github.com/DevEmperor/DictateKeyboard/issues/new) and include:

- the version of Dictate (**Settings → About → Version**, tap to copy it), your phone and its Android version
- what you did, what you expected and what happened instead
- for a problem with dictation: the provider and model you use, and the full error text (tap the message to see it)

A screenshot or a short screen recording often says more than a page of text. Please don't post API keys or
anything private. The [troubleshooting page](https://github.com/DevEmperor/DictateKeyboard/wiki/FAQ-and-troubleshooting) covers the most common problems.

Found a security problem? Report it [privately](https://github.com/DevEmperor/DictateKeyboard/security/advisories/new),
see [SECURITY.md](SECURITY.md).

## Suggesting a feature

Describe the situation you were in and what was missing. That helps more than a finished design, because there is
often a way that fits what is already there. One idea per issue, please.

## Sending a pull request

- For anything bigger than a small fix, open an issue first, so that nobody writes code that can't be merged.
- Keep it to one topic, and say in the description why the change is needed and how you tested it.
- Whatever can be tested without a phone belongs in `lib/dictate-core`, which is plain Kotlin with unit tests.
- Run the tests before you push:

  ```bash
  ./gradlew :app:testDebugUnitTest :lib:dictate-core:testDebugUnitTest
  ```

- New texts go into `app/src/main/res/values/strings.xml` in English. Translations are welcome too;
  [docs/zh-TW-ui-contribution.md](docs/zh-TW-ui-contribution.md) shows how a complete one was done.
- By contributing you agree that your work is published under the [Apache License 2.0](LICENSE).

## Where things are

| Path | What lives there |
|---|---|
| `app/` | the Android app: keyboard, dictation, on-device engine, settings |
| `lib/dictate-core/` | providers, their wire formats, prompts, the watch protocol |
| `lib/*` | FlorisBoard's own modules |
| `wear/` | the Wear OS app |
| `cloud/` | the Dictate Cloud server (TypeScript, Cloudflare Workers) |
| `tools/` | scripts for dictionaries, model checks and generated files |

The website is on the `website` branch and the community prompts are on `prompt-library`.
