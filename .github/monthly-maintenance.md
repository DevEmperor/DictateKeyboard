Monthly upkeep for {{MONTH}}, opened automatically on the 1st. Nothing here runs by itself: the provider check needs the maintainer's own keys and is started by hand. Tick what was done and note the outcome below, so this issue is the record of the month.

### Cloud providers and their models

- [ ] Run the provider check and go through what differs from the model catalog: models that are new or gone, reasoning values that are refused or newly accepted, audio formats, real-time
- [ ] Vendor retirement pages: OpenAI deprecations, Scaleway's end-of-life table
- [ ] Models a vendor is retiring (deprecated, closed to new users, given a shutdown date): listed here with the date. Whoever still has one selected should hear it from the app before it stops working, instead of taking it for a broken app
- [ ] Lists kept by hand because the vendor has no usable model list: ElevenLabs, AssemblyAI, Deepgram
- [ ] Catalog changes committed one by one, each with its reason; wiki provider pages updated

### On-device models

- [ ] `python3 tools/check_on_device_models.py --against origin/main`: every model in `models/on-device-models.json` can still be downloaded, and no source has a newer version of one
- [ ] Look for new speech models that could run on a phone (TinyASR and sherpa-onnx releases, Hugging Face, new Whisper, Parakeet, Canary or SenseVoice builds): size, languages, speed, licence
- [ ] Anything worth testing is listed here with a link. A new or updated model is a change to the catalog file alone and reaches every phone without a release, see `docs/on-device-models.md`

### What new users are offered first

The setup wizard and the page "Set up rewording" name models, a provider, prices and steps. All of that goes out of date without anything breaking.

- [ ] Offline models in the setup: is the one suggested for each language still the best we have, or did one of the models above beat it? They follow from the error rates in the catalog, except where its `setup` names them
- [ ] The recommended provider (Groq): still free up to a daily limit, still a good first choice, and does its default model still exist? (`RECOMMENDED_PROVIDER_ID` in `SetupPages.kt`)
- [ ] Click through the way to a key once, as a new user would: the link, the sign-in, the name of the button and the way the key starts must match the steps on the page
- [ ] What the cards promise: "about two minutes", what Dictate Cloud costs, which providers are named
- [ ] Wiki, store and website say and show the same as the app

### Outcome

<!-- What was added, changed or retired this month, with links to the commits. -->
