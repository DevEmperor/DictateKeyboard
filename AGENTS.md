# Shepit

Android voice keyboard in Kotlin and Jetpack Compose: dictation into any app, LLM rewording, and voice notes saved as Markdown into an Obsidian vault. A fork of `DevEmperor/DictateKeyboard` that keeps merging upstream; almost all code in the tree is upstream's.

Tasks: Beads, prefix `shepit-`; the owner reads them on `https://work.morar.dev/p/shepit`. What is done and what is next lives there (`bd ready`, `bd list`), not in the docs.

## Before you change

- Feature work: `docs/shepit/spec.md` says what to build and how it is accepted; `docs/shepit/architecture.md` says where it lands in upstream's code.
- A file that exists upstream, or an upstream merge: `docs/shepit/upstream.md`.
- Foreground services, the lock screen, the tile, or a choice of provider or test service: `docs/shepit/research.md`.
- Building, CI, or handing a build to the owner: `docs/shepit/build-and-verify.md`.
- An unfamiliar term: `docs/shepit/glossary.md`.

## Commands

JDK 17 and an Android SDK; versions in `gradle/tools.versions.toml`.

- Once per clone: `tools/fetch-sherpa-onnx.sh` and `tools/bergamot/build-android.sh`. The build stops without their output.
- Build: `./gradlew :app:assembleDebug`.
- Unit tests: the task list is in `docs/shepit/build-and-verify.md`.
- No toolchain on this machine: push the branch and let CI build and test it (`gh pr checks --watch`).

## Done means

- CI is green on the PR.
- New logic has unit tests. Keep it in plain Kotlin, free of Android types, so it can.
- Behaviour that depends on the microphone, screen-off, the lock screen or the tile: a device checklist is in the Beads task, and the task says "device run pending" until the owner confirms.
- Every upstream file the PR edits is in the ledger in `docs/shepit/upstream.md`.
- The agent merges its own PR once CI is green (owner, 2026-12-20), then hands the task over as `ready_to_review`.

## Constraints

- Language: English for everything in the repository and on GitHub: code, comments, docs, commits, PRs. Russian for Beads tasks (owner, 2026-12-20).
- One Beads task, one branch, one PR. Commit subjects are an English sentence in the imperative, as upstream writes them.
- New code goes in its own package, `dev.patrickgold.florisboard.dictate.capture` for voice notes. An edit to an upstream file is the smallest hook that calls into it.
- Leave upstream's out-of-scope parts as they are: `cloud/`, `wear/`, Play Billing, `PRIVACY_POLICY.md`. The full list is in `docs/shepit/upstream.md`.
- Keep the code package `dev.patrickgold.florisboard`, and keep `LICENSE` and `NOTICE` intact.
- API keys, keystores and the owner's folder paths stay out of the repository and out of Beads tasks; the task data is public.
