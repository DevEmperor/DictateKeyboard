# Tabletop Typing — debug prototype

This is an experiment for two-handed touch typing on a **bare desk**, without a printed keyboard. A single rear camera cannot measure actual contact. The recognizer looks for an isolated finger moving away from the camera relative to its palm, then returning. It does not learn automatically.

## First run on the OPPO

1. Install `app/build/outputs/apk/debug/app-debug.apk`. Enable and select the debug Dictate Keyboard IME. Use a blank note, not a password field or private session.
2. Stand the phone between you and your hands, screen facing you, rear camera looking down at the desk at approximately 45°. Keep the lens clear of the cushion. Use even lighting. Landscape may make it easier to fit both wrists and all fingers.
3. Select **Tabletop · Rear camera** above the keyboard. Grant access, return to the note and select Tabletop again. Camera initialization can take several seconds. With both hands visible, fingertips should point up in the preview. If hands are cropped, raise the phone or move them farther away.
4. Hover just above the desk in ASDF JKL; position, thumbs near space, for two seconds. Keep your fingers slightly separated. The mint lines and coral tips should follow your hands. Letters mark estimated targets. **Reset** recalibrates; losing either hand also cancels typing.
5. Start in preview. Try slow, distinct taps, lifting to the same hover height after each one. Check the detected text at the bottom. **Type** explicitly arms insertion into the note; **Pause** disarms it. Only lowercase a–z and thumb space are recognized. **‹ Keys** returns to normal editing. No chords, punctuation, autocorrection or trained personalization yet.

## Samples for tuning

**Next drill** cycles prompts. **Record 15s** in preview captures only the camera view, timestamps, landmarks, current prompt and predictions. It never sends keys to the editor. Start with two seconds of home position. Try the home row, one short phrase, and a hover-only negative example. Include failures. Repeat in a separate session to measure whether changes generalize. Note any deviations from the prompt separately.

**Stop** ends a clip early. **Share ZIP** opens the Android chooser; **Delete** discards the archive. Leaving without sharing discards the session. No microphone or background upload. Clear private objects from the camera view before recording. A shared ZIP can remain in app cache for 15 minutes; after process death, stale files are swept on the next recording. Recipients control their copies.

Each ZIP pairs JPEGs in `frames/` with `capture.json` (v1). Each frame has `image`, `timeMs`, `hands` (MediaPipe order, normalized x/y and wrist-relative z), and nullable `key`. Frames can be dropped under load. The prompt describes intended text, **not** frame-level labels. A key is a guess emitted on release. Inspect clips and annotate actual contacts before training.

## Device checks still required

- Confirm ColorOS allows a visible keyboard to open the rear camera over another app. Test denial, busy camera, reopening, screen lock, app switch and keyboard hide. Check that Android's camera indicator turns off and normal Scan Text still works.
- Count missed taps and wrong keys separately for 60 deliberate taps; count insertions during 30 seconds of hovering. Compare preview and editor output. Note when calibration resets or tracking loses a finger.
- Check export on the phone and inspect timestamps and hand alignment. Don't submit real sensitive text.

## Development

Follow the repository's [build instructions](../README.md) including native prerequisites. Run:

```sh
./gradlew :app:testDebugUnitTest --tests 'dev.patrickgold.florisboard.tabletop.*' --tests '*KeyboardStateTest' :app:assembleDebug
```

[Camera and recognition sources](../app/src/debug/kotlin/dev/patrickgold/florisboard/tabletop/) and camera permission are debug-only. CameraX requests 640×480 with latest-frame backpressure. MediaPipe runs on CPU; actual resolution and FPS depend on the device. The bundled [Google Hand Landmarker float16 v1](https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task) has SHA-256 `fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1`. See the [model guide](https://ai.google.dev/edge/mediapipe/solutions/vision/hand_landmarker).
