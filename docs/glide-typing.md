# Enhanced glide typing

In **Settings → Gestures**, turn on **Learn from glide corrections**. This one switch enables glide typing, enhanced matching and the suggestion bar. It leaves general suggestions, word learning and dictionary settings unchanged. Turning learning off keeps glide typing available and reveals the separate basic and enhanced controls. The extra processing runs when you lift your finger. Live previews use the faster basic matcher, so the completed word may differ. Turning enhanced mode off keeps the capture fixes and basic recogniser.

- **Use sentence context** is on by default within enhanced mode. It needs suggestions and next-word prediction. A close match can get a small boost from the previous one or two words when the language has local context tables. Cold or missing tables leave the gesture score alone.
- **Learn from glide corrections** is off by default. If a swipe gives the wrong word, tap the intended alternative in the strip while the original is still selected for replacement. Accepting the first result or simply pressing backspace does not train the glide models.
- **Reset glide learning** clears correction preferences, positional calibration and the learned ranking weights for all layouts. Disabling learning pauses the models without erasing them. Personal dictionary entries and the separate word-learning history are managed in dictionary settings.

## Moving learning between installations

In **Settings → Gestures**, choose **Export glide learning** and save the `.dkglide` file outside the app, for example in Downloads. Keep it private. The checksum detects damage but the file is unencrypted. After reinstalling, choose **Import glide learning**, select the file and confirm replacement of all glide models. Turn on learning to use them. The model follows the language and character layout even if Android assigns a different subtype ID.

To transfer settings and vocabulary too, use the app’s full backup and restore screens. Select **Glide learning** on both screens in addition to the data you want. Merge keeps existing layouts and adds missing layouts up to the eight-layout limit. Erase replaces the glide models if the archive contains them. Older archives without glide data leave the models untouched.

Use a newer debug build from this repository’s Releases page for an in-place update. The build number in the release title determines the version code. A newly published APK from an older workflow run can still have a lower version code. A local debug key may differ from the shared CI key.

## On-device adaptation

Each layout gets up to 256 salted fingerprints of competing word pairs, region averages for start and end errors, and six online logistic ranking weights. The store retains at most eight layouts in Android's no-backup directory. Fingerprints obscure the words but are not encryption. The glide models persist no raw traces or sentence text. They are disabled in incognito, sensitive fields, internal search boxes and editors requesting no personalised learning.

Two consistent picks can change a close result. Four relevant examples are needed before a positional offset applies. A correction updates the ranker with the difference between the chosen and rejected features. It has no effect for the first five informative corrections and ramps up to a bounded contribution by twenty. No remote inference or model download is needed for learning.

## Evaluation

After preparing the Android toolchain and native dependencies as in the APK workflow, run

```sh
./gradlew :app:testDebugUnitTest \
  --tests 'dev.patrickgold.florisboard.ime.text.gestures.*' \
  --tests 'dev.patrickgold.florisboard.ime.nlp.latin.GlideContextTest'
```

The English replay in GlideAccentTest uses the bundled dictionary and an identical set of 200 traces per scenario for both modes. It reports top-1, top-3, shortlist recall and p95 matching time. Synthetic traces measure sensitivity to rounded turns, jitter and early lift. They do not estimate handset accuracy.

For a phone comparison, use the same layout, phrases and typing speed with enhanced mode off and on. Test clean and hurried strokes separately. Record first-choice errors, whether a correct alternative was available, and perceived delay on lift. Then enable context and learning separately. Use different phrases for training and evaluation, check consecutive glides, switch between layouts and verify that reset restores a cold model.
