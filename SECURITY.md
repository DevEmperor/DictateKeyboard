# Security

Shepit is a keyboard. It sees what you type, holds the provider API keys you give it, and records audio when you ask it to.

It is a personal build of [Dictate Keyboard](https://github.com/DevEmperor/DictateKeyboard) with additions, distributed as source and as test builds. There are no supported releases and no response-time promise.

## Reporting

- **A problem in code that also exists upstream** (the keyboard, providers, the floating button, Dictate Cloud, the Wear OS app): report it to the upstream project through its [private advisory form](https://github.com/DevEmperor/DictateKeyboard/security/advisories/new). Shepit receives the fix with the next upstream merge.
- **A problem in Shepit's own code** (anything under `dev.patrickgold.florisboard.dictate.capture`, the files listed as added in [docs/shepit/upstream.md](docs/shepit/upstream.md)): contact the repository owner through their [GitHub profile](https://github.com/dimamorar). Please do not publish details before a fix exists.

## What Shepit changes about the trust model

- Shepit operates no server. Audio and text go to the provider you configure, or stay on the device with an on-device model.
- Voice notes are written only into the folder you pick, and only as new files.
- Upstream's [privacy policy](PRIVACY_POLICY.md) describes upstream's published app and its paid service. Shepit is not that app. The client code for that service is still in the tree, unused and unsupported here.
