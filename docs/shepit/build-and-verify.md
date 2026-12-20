# Building and verifying Shepit

Three levels of proof, cheapest first. A change is verified at the highest level its behaviour needs.

| Level | Proves | Where |
|---|---|---|
| Unit tests | Pure logic | CI, or locally |
| Debug build | It compiles and packages | CI, or locally |
| Device run | Microphone, screen-off, lock screen, tile, Doze | The owner's Pixel 9 |

Owner's decision, 2026-12-20: CI is GitHub Actions and the device is the owner's own phone; no rented environment. The alternatives considered are in [research.md](research.md).

## CI

`.github/workflows/ci.yml` runs on every pull request and on every push to `main`. It builds the debug APK, runs the unit tests and uploads the APK as the artifact `shepit-debug-apk`.

A machine without the Android toolchain verifies through CI: push the branch, open the PR, then `gh pr checks --watch`.

The two native libraries are cached in CI. The cache key covers `tools/fetch-sherpa-onnx.sh`, `tools/bergamot/` and `gradle/tools.versions.toml`; a change to any of them rebuilds Bergamot, which takes several minutes.

## Local build

Toolchain: JDK 17, and an Android SDK with the NDK and CMake versions named in `gradle/tools.versions.toml`. Point `ANDROID_HOME` at the SDK or set `sdk.dir` in `local.properties`.

Once per clone, and again when the scripts change:

```sh
tools/fetch-sherpa-onnx.sh          # downloads the speech runtime
tools/bergamot/build-android.sh     # compiles the translation engine for arm64
```

The build refuses to start without their output, and names the script to run.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :lib:android:testDebugUnitTest :lib:compose:testDebugUnitTest \
          :lib:dictate-core:testDebugUnitTest :lib:snygg:testDebugUnitTest :lib:kotlin:test
```

The APK lands in `app/build/outputs/apk/debug/`. Gradle is configured for a 6 GB heap (`gradle.properties`).

## Getting the APK onto the phone

Today: download `shepit-debug-apk` from the CI run (`gh run download <run-id> -n shepit-debug-apk`) and install it. CI signs with a throwaway debug key, so a build from another run installs only after the previous one is uninstalled, and the settings go with it.

Planned (`shepit-37o`): CI publishes the APK to a GitHub pre-release, signed with one stable key, so updates install over each other.

Until the rename (`shepit-hen`) the debug build's application ID is `net.devemperor.dictate.debug`.

## Device verification

Anything that depends on the microphone, the screen turning off, the lock screen, the tile or battery optimisation is verified on the Pixel 9 by the owner. The agent cannot run it and does not claim it.

1. The agent writes a checklist in the Beads task, in Russian: numbered steps, the expected result of each, and where to get the APK. The acceptance scenarios in [spec.md](spec.md) are the source.
2. The owner runs it and answers in the task.
3. Until the owner confirms, the task says "built and unit-tested, device run pending", never "verified".
4. A failed step goes back into the same task with what was seen.
