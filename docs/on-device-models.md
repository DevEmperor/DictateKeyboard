# The on-device models

Everything the app knows about a model it can run on the phone stands in one file:
[`models/on-device-models.json`](../models/on-device-models.json). The app carries a copy of it and fetches the one on
`main` when the list of models is opened, so a new model, a new version of one or a download that moved takes a commit
here and no new version of the app. The file **must stay where it is**: every version since 6.7 asks for it at
`https://raw.githubusercontent.com/DevEmperor/DictateKeyboard/main/models/on-device-models.json`.

## Changing it

Count `revision` up with every change, or nobody fetches it: of two catalogs the app takes the one with the higher
revision. Then run the check, which asks every address for the size and checksum of its file without downloading it:

```bash
python3 tools/check_on_device_models.py
```

- **A new version of a model**: change `url`, `size` and `sha256` of its files. Whoever has the model is offered the
  update, since the app compares the checksums of what it installed. The engine and the names in `as` have to stay as
  they are; where they cannot, it is a new model with an `id` of its own, and the old one points to it with `replacedBy`.
- **A new model**: an entry whose `engine` the app knows (`LocalModelKind`). An app version that does not know the engine
  leaves the entry out, so one for the next version may already stand here.
- **A model that is no longer offered**: give it `replacedBy`. Do not delete the entry: somebody has it on the phone and
  could neither use nor remove it. The app keeps entries of its own copy that are missing here for the same reason.

Nothing on the release [`whisper-models-v1`](https://github.com/DevEmperor/DictateKeyboard/releases/tag/whisper-models-v1)
may be renamed or deleted either. Versions up to 6.6 load every model from there, and later ones fall back to it.

## What the fields mean

| Field | |
|---|---|
| `tests` | Where error rates come from: the recordings and who counted. |
| `shared` | Files that several models bring along, by the name their `uses` lists. |
| `setup` | Which models to recommend for a language, small one first. Only where the error rates cannot tell, because a model was measured on other recordings than the rest; for all other languages the app works it out (`LocalModelChoice`). |
| `engine` | The code that runs it, a `key` of `LocalModelKind`. |
| `family` | A name several models share, to keep them together. |
| `languages` | ISO codes without a region. Javanese is `jv`, Filipino `fil`, Norwegian `no` and `nn`. |
| `maxSeconds` | The longest stretch of audio it is handed at once. |
| `raiseQuiet`, `trailingSilence` | What is done to the audio first, see `RecognizerInput`. |
| `errors` | Test → language → percent. Words, or characters in Chinese, Cantonese, Japanese, Korean, Thai, Lao, Burmese and Khmer. |
| `files` | `as` is the name on the phone, `url` the source, `mirror` our copy for when the source fails. `size` and `sha256` are those of the download, which is unpacked if `gzip` is set. Hugging Face links name a commit, so that the file behind them cannot change. |

**Error rates are the published ones**, on FLEURS where there is a figure for it: everybody reads the same sentences
there, so the models compare. In this order: what the maker published, what Telegram measured for its own comparison of
TinyASR with others, and then what either of them published from another test, which the app marks with an asterisk. Our
own figures (`fleurs-dictate`, 100 to 150 recordings per language through the same runtime as in the app) stand only
where nobody published one. They were measured on the full models and on clean recordings. On the phone most models run
with rounded weights, which costs a little, and dictated names or a noisy street cost more.

## Which files are ours

Most files are exactly those of their source, by checksum. These are not, so our release is the only place they exist:

- **Parakeet Ultra**, **Parakeet German** and **Fluid Speech Pro**: converted or repacked by us, see below.
- **Cohere Transcribe 2 Nano**: converted by others, then changed by us so that it runs on ARM64.
- **Kroko** in Italian, Dutch, Portuguese, Swedish, Turkish and Hebrew: unpacked from Banafo's own containers.
- **Smart Turn v3**, which is no speech recognizer: one file made of the classifier and the features it needs.
- **Parakeet TDT 110M** and the joiner of **FastConformer German** are sherpa-onnx's own exports, which it publishes only
  as an archive by now.

# Notes on the models

Where each one comes from, what was measured and what has to be known before one of its files is touched.

## TinyASR

Telegram's recogniser for phones (#549): 37 language packs of 35 to 45 MB, each a few related languages, running on an
engine of its own (`tools/tinyasr`). It writes while one speaks and reads finished recordings, more accurately, with the
same file. `tinylid` names the spoken language when it is left open, and `silero_vad` finds the speech; neither is the
file sherpa-onnx uses for that.

Packs are told exactly one language. The codes inside them are finer than ours (`zh-Hant`, `no-Nynorsk`), see
`TinyAsrLanguages`. Telegram's own list leaves out the pack for English and Persian, and so does ours.

On a Galaxy A55 in battery saver (2027-01-01), against Fluid Speech Pro on the same German recordings: 4:42 minutes read
in 17 s and not 45, a sentence of 7 s in 0.3 to 0.5 s and not 1.1, and 430 MB of memory for the whole app and not 1250.
Live text keeps up with the speaker there, at 1 to 1.5 of the eight cores, and is done 0.2 to 0.5 s after the stop, so
TinyASR's `low_cpu` stays off.

Two things are ours and not TinyASR's, both in `tools/tinyasr/src`: words it drops at the seam between two sentences
are looked for again (`rescue.rs`), and custom words count twice as much as it lets them by default, without which they
changed nothing.

Licensing: Apache-2.0 since 2026-12-29. Trained on YODAS (CC-BY 3.0). Silero VAD is MIT.

## Parakeet Ultra

~670 MB. Parakeet Ultra (issue #414) — moondream's post-train of Parakeet TDT 0.6B v3, which it
replaces at the same size, the same speed and the same 25 languages. Identical architecture and a
byte-identical tokenizer, so `tokens.txt` is v3's file unchanged.

**What it is really worth is not what its model card says.** In full precision it beats the
original by ~9 % on German, which is roughly the advertised margin. The gap that matters here
opens only under the int8 quantisation everything in this catalog ships as: measured on 40 FLEURS
dev files through the vendored sherpa-onnx 1.13.3, German goes 3,95 → 8,62 % for v3 but 3,59 →
3,71 % for this one, and Latvian 22,19 → 38,46 % against 17,90 → 25,15 %. So the shipped file
improves by 57 % (de), 35 % (lv) and 31 % (en) while the fp32 models are nearly level. The same
training that lets moondream publish a 1.58-bit sibling is the plausible reason.

**Not exported by sherpa-onnx**, like Fluid Speech Pro. moondream publishes PyTorch weights and a
closed runtime, no ONNX. Since the architecture is the original's, the weights were substituted
into sherpa's own v3 graph instead of exporting a new one, so every property the runtime reads
(I/O names, TDT durations, subsampling factor, the `tdt` marker in the url metadata — see #176)
is the file sherpa published. The mapping was proved by replaying it with NVIDIA's own weights,
which reproduced both the fp32 export and the shipped `encoder.int8.onnx` bit for bit.

Licensing: CC-BY-4.0 (moondream, over NVIDIA's CC-BY-4.0 base).

Length of a piece: Same encoder as v3, so the same reasoning about attention memory on a phone applies.

## Fluid Speech Pro

~729 MB. Fluid Speech Pro (issue #481) — FluidVoice's post-train of Parakeet Ultra, and through it
of Parakeet TDT 0.6B v3: the same 25 languages and a byte-identical tokenizer, plus one small block
between the encoder's subsampling and its first Conformer layer, which lives inside the encoder file.

**Offered beside Ultra, not instead of it** — listed above it and offered for German during setup,
but Ultra is not retired. Measured 2026-11-13 on FLEURS dev (one recording per sentence, ~145 per
language) through the vendored sherpa-onnx 1.13.3 at the app's two threads, against the Ultra file
this catalog ships: German 5,73 → 4,66 %, English 6,70 → 5,54 %, Latvian 26,49 → 20,48 %, Slovene
32,55 → 22,90 %. FluidVoice's model card compares only with v3, against which the two look nearly
level; the gap shows only against what is actually shipped. The price is speed, and how much
depends on the CPU: 11,2× real time against Ultra's 16,0× on a desktop x86, but on a Galaxy A55
(2026-11-14, release build) only 4–16 % longer per dictation — 1239 against 1187 ms for 7 s of
speech, 2641 against 2284 ms for 16 s. ONNX Runtime's ARM64 kernels for 8-bit weights carry that.

**These are not FluidVoice's files as published.** Their int8 is `MatMulNBits` (8-bit weights in
blocks of 128) with no `accuracy_level`, so every block is dequantised and multiplied in fp32 —
4,1× real time, a quarter of Ultra's speed. Level 4 on all 270 nodes quantises the activations per
block and uses int8 dot products instead: the same WER within noise, nearly three times as fast.
Their weights also sit in external `.data` files, which a graph finds by name and so would lose
under `destName`; they are inlined, which also drops the ~72 MB of clean-mode weights
those files carry for graphs this entry does not ship. No weight byte is changed: the repacked set
decodes 147 of 147 German sentences to exactly the text of the originals at level 4, and each file
says what was done in its `dictate_note` metadata.

The one place it reads worse: in 3 of 20 German sentences with digits it spells them out
("vierzig") where Ultra writes them — nowhere near the Orukeet failure of PR #401.

Licensing: CC-BY-4.0 (FluidVoice, over moondream's and NVIDIA's CC-BY-4.0), credited as FluidVoice
asks: "Fluid Speech Pro by FluidVoice".

Length of a piece: FluidVoice only says "tested on clips up to 30 seconds". Decoded here in one pass at 38, 63, 98 and 131 s without breaking down, as Ultra does on the same audio, so Ultra's ceiling holds.

## Parakeet TDT 0.6B v3

~670 MB. NVIDIA Parakeet TDT 0.6B v3 (issue #154) — a NeMo *transducer* (encoder/decoder/joiner),
not Whisper. Covers 25 European languages; typically faster and more accurate than the small
Whisper variants. Exported to ONNX (int8) by the sherpa-onnx project. Licensing: the Parakeet
weights are CC-BY-4.0 (NVIDIA); sherpa-onnx export is Apache-2.0 — both allow redistribution.

**Retired by Parakeet Ultra** (#414), which is the same model trained further: same size, same
languages, same speed, and it keeps its accuracy through int8 where this one loses half of it.
It stays here for everyone who already has it — see `replacedBy`; dropping the id would
orphan 670 MB on their disk and build the wrong recognizer for their saved pick.

Length of a piece: NVIDIA: "up to 24 minutes long with full attention" — on an A100 80 GB. Two minutes is what a phone is offered instead: attention memory grows with the square of the length, and a pause every few seconds means the VAD rarely builds a piece this long anyway.

## Cohere Transcribe 2 Nano

~480 MB. Cohere Transcribe 2.0 Nano (issue #511): Cohere's 450M encoder/decoder of 2026-12-07, and the
most accurate on-device model here for every language it is listed for but Portuguese, which it was not
compared in.

Measured 2026-12-10 on FLEURS dev through the vendored sherpa-onnx 1.13.3, one recording per sentence and
one pass each, with the input treatment below. Where #481 measured Fluid Speech Pro, the recordings are
the same:
- German 4,21 % WER against Fluid's 4,66 and Ultra's 5,73;
- English 4,67 % on all 150 recordings, where Fluid and Ultra return nothing for six whisper-quiet ones
  and score 5,54 and 6,70 on the other 144;
- Korean 5,76 % CER against SenseVoice's 7,96, Japanese 5,69 against 7,28;
- French 4,05 % WER, Spanish 2,96, Italian 1,90, Portuguese 3,90, Dutch 5,77, Vietnamese 5,75.
Long recordings cut at speech pauses read worse, as for every model here: German 6,0 %, English 7,7,
French 8,5, Japanese 7,9 and Korean 8,0 % CER, Vietnamese 14,8. On a desktop it decodes at twice Fluid's
speed (20× real time at the app's two threads), on a phone at the same speed (see below), at 517 MB
against 729. No transcript in any of the ten languages came out more wrong than right.

**Ten of the model's fourteen languages, on purpose.** This runtime garbles the other four, and the
fault is sherpa's, not the model's:
- Polish is unstable: nine of 143 recordings at normal level turned into loops ("My mama, my mama…"),
  and the same recording at half or one and a half times the volume came out right. Greek (8,5 %) and
  Arabic (11,2 %) stay well behind Cohere's own figures;
- it maps every token through inverse text normalisation on its own, which empties the byte-fallback
  tokens Chinese characters are spelled with (21 % CER, worse with `trailingSilence`).
Leaving them out of `languages` keeps the model from being chosen for them, and `LocalTranscriptionProvider`
hands it English rather than one of them. sherpa 2.x is reported to fix the Chinese one, but cannot be
taken up yet: it ships an ONNX Runtime whose exact version Smart Turn's Java bridge cannot get from Maven.

**Silence is appended to every piece** (`trailingSilence`): sherpa 1.13.3 stops this decoder after six
tokens per second of audio, which cut dense speech off mid-word ("kein Leitungsw" in a German
dictation on the emulator) once the VAD had trimmed the silence around it.

**It has to be told its language**, like Canary 180M Flash: this runtime offers it no detection. So
it gets Canary's rule: an unset or unsupported input language becomes English. The setup wizard, which
offers it where nothing else reads a language as well, therefore sets the input language with it.

**Quiet audio is raised first** (`raiseQuiet`). On recordings peaking below about 2 % of full
scale this port wrote "I'm a man of my mind." over and over, or "!!!!", where Cohere's own hosted Nano
read them correctly. Raised to a normal level, it read them correctly too.

**Provenance, checked rather than trusted.** Nobody official has exported 2.0 for sherpa yet. These
files come from a community chain:
- whisperian converted Cohere's weights to ONNX with 4-bit `MatMulNBits` (accuracy level 4 throughout);
- Sporer rewired the graphs to sherpa's Cohere interface by graph surgery alone. The decoder rebuilds
  Cohere 2.0's six-token prompt from the nine sherpa sends, and `use_itn` selects the clean transcript.

Every weight was held against Cohere's own `model.safetensors`:
- all 286 int4 weights match one official weight each, at a cosine of 0,9957 or more, which is int4
  rounding;
- the other 450 tensors are bit-identical;
- the 48 depthwise convolutions equal the official ones with their BatchNorm folded in.
The external weight files are inlined, as for Fluid, and change nothing: the repacked set decodes 147 of
147 German and 129 of 129 Korean sentences to exactly the text of the originals.

**ARM64 needed one more change to the decoder.** As published it crashed every ARM64 phone at load: a
null-pointer SIGSEGV in ONNX Runtime while `OfflineRecognizer` created the decoder session (Galaxy A55,
2026-12-10), where the x86 emulator loaded it fine. Both of the decoder's `If` branches read their 4-bit
`MatMulNBits` weights from the parent graph, and ORT's ARM64 prepacking does not cope with a weight held
in an outer scope. choppli reported the same crash on ORT 1.28.2 and fixed it the same way. Each branch
now carries its own copy of the 72 weights it multiplies by, and the parent's copies are gone. The
fp32 embedding table stays shared. The decoder grows from 104 to 141 MB, and it decodes the same 147 and
129 sentences to the same text.

On the A55 it then transcribed correctly. Decoding took as long as Fluid's: the extra 41 s of a long
file cost both models about 7.8 s. **Loading takes twice as long**, 8,9 s cold against Fluid's 4,4.
The keyboard starts that load with the recording (#449), so only a dictation shorter than that waits for
the rest. Measured in a release build.

Licensing: Apache-2.0 (Cohere Labs), and the conversions are Apache-2.0 as well; credited in NOTICE and on
the attributions screen.

Length of a piece: Cohere's own frontend works in chunks of about 35 s, and the port silently loses whatever lies past that. FLEURS pieces up to 34,6 s decoded whole; 30 leaves a margin.

## Parakeet TDT 110M

~137 MB. NVIDIA Parakeet TDT 110M (issue #406) — English in a fifth of Parakeet TDT 0.6B v3's
footprint, trained on 36 000 h, and the first small English model in this catalog that is not a
Whisper. It writes its own punctuation and capitals, which the English Whispers do far less
reliably at this size.

A TDT transducer, so the trap from #176 applies: sherpa-onnx decides a NeMo transducer is TDT by
looking for the substring `tdt` in the encoder's `url` metadata, and dies natively at `InitJoiner`
if it is missing. This export carries `url=https://huggingface.co/parakeet-tdt_ctc-110m`, and a
decode against the vendored 1.13.3 logged `TDT model. vocab_size: 1025, num_durations: 5` — which
is also why these files are mirrored byte for byte: rewriting the ONNX metadata would break it.

Licensing: weights CC-BY-4.0 (NVIDIA), sherpa-onnx ONNX export Apache-2.0.

Length of a piece: NVIDIA: "can transcribe up to 20 minutes of audio in one single pass". Same reasoning as the 0.6B above for why the app stops well short of that.

## FastConformer German

~137 MB. NVIDIA FastConformer German (issue #406) — German with punctuation at a fifth of
Parakeet German (primeline)'s 670 MB, which is what makes it the one to offer a German phone first.
The `_pc` in the upstream name is the point: it transcribes "in upper and lower case German
alphabet along with spaces, periods, commas, and question marks" — those four marks and no others.

A hybrid Transducer/CTC model of which sherpa-onnx publishes *both* branches, and only the
transducer's asset name says so (`…-nemo-transducer-stt_de_…`); the plain `…-nemo-stt_de_…` is the
CTC one and ships a single `model.onnx` that would not fit this kind at all.

Its vocabulary spells `▁,` and `▁.` — a space and then the mark — as tokens 1 and 2, so it really
does predict `Ende , nur`. That space is taken back out on the way to the text field rather than
here; see `tighten`.

Licensing: weights CC-BY-4.0 (NVIDIA) — note that the same NeMo family also contains CC-BY-NC-4.0
models, so the licence is read per model; sherpa-onnx ONNX export Apache-2.0.

Length of a piece: Not stated on its card, but it is the same FastConformer encoder with full attention as the Parakeets, which do document minutes. Inference from the architecture rather than a quoted number — if a long German dictation ever misbehaves, this is the line to suspect.

## Parakeet German (primeline)

~670 MB. Parakeet German (primeline, issue #176) — a German-specialized fine-tune of NVIDIA
Parakeet TDT 0.6B v3, notably more accurate on German (e.g. ~41 % lower WER on Tuda-De than the
base) while keeping the same architecture/speed. Exported to sherpa-onnx ONNX (int8) from the
primeline `.nemo` the same way as the base v3. Licensing: CC-BY-4.0 (primeline / NVIDIA base),
sherpa-onnx export tooling Apache-2.0 — both allow redistribution with attribution.

## Canary 180M Flash

~207 MB. NVIDIA Canary 180M Flash (issue #255) — English, German, French and Spanish in a third of
Parakeet's footprint, at comparable accuracy (MLS WER 4.75 French / 4.81 German), with punctuation
and capitalisation of its own. For the western European languages this is the model to pick unless
the phone has room to spare; Parakeet still wins on breadth with its other 21 languages.

Unlike the transducers it is an attention encoder/decoder, so it is *told* which language it is
hearing rather than working it out — see `LocalTranscriptionProvider` for what happens when the
input language is set to something it does not speak.

Licensing: Canary weights are CC-BY-4.0 (NVIDIA) and cleared for commercial use; the ONNX int8
export is the sherpa-onnx project's own (Apache-2.0). Both allow redistribution with attribution.

Length of a piece: NVIDIA: "designed to handle input audio smaller than 40 seconds". Under it with room.

## SenseVoice Small

~240 MB. SenseVoice Small (issue #262) — Mandarin, Cantonese, English, Japanese and Korean, and by
a wide margin the best Chinese this app can do without a network. Whisper only ever treated Chinese
as one language among a hundred; this one was trained for it. It matters most where none of the
cloud providers are reachable, which is the situation the reporter of #262 is in, but it is the
better pick for Chinese, Japanese or Korean anywhere.

Architecturally it is neither Whisper nor a transducer: one non-autoregressive model file, no
decoder, which is why `SENSE_VOICE` exists and why `files` is the
authority on what a model needs on disk rather than a hardcoded encoder/decoder/tokens triple.

**Provenance.** The int8 export dated 2024-07-17, which is the original FunAudioLLM model. Note the
trap: sherpa-onnx also publishes a *newer-dated* 2025-09-09 build under a near-identical name, and
that one is not a newer version of this model but a Cantonese fine-tune (ASLP-lab/WSYue-ASR) —
a downgrade for the Mandarin this entry is mainly here for.

**Licensing:** SenseVoice weights are under the FunASR Model License v1.1 (© Alibaba Group), which
permits commercial use as long as source, author and model name are attributed — hence the entry in
NOTICE and on the attributions screen, and hence "SenseVoice" in the display name. The sherpa-onnx
ONNX export is Apache-2.0.

Length of a piece: Upstream claims "input of audio ... of any duration", but its own pipeline chunks at 30 s, so this doubles what it used to get rather than trusting the unlimited claim.

## Dolphin Base

~105 MB. Dolphin base (issue #406) — the languages this catalog had no answer for: Hindi, Arabic,
Persian, Thai, Vietnamese, Indonesian, Bengali, Tamil, Urdu, Burmese, Khmer, Lao and the rest of
DataoceanAI and Tsinghua's 40 Eastern languages, trained on 210 000 h, for less than a Whisper Base.

The gap was not theoretical. Handed natural Hindi, the Whisper Base most people install answers in
**Urdu script** and stops halfway; Dolphin returns correct Devanagari with the question mark in
place. It punctuates in Arabic and CJK too.

**English is deliberately absent from `languages`, and that is not an oversight.** `<en>` exists
in the export's vocabulary but not in Dolphin's documented list, and on real English speech it
answers in Urdu script — so this is a specialist like FastConformer German or GigaAM v3 Russian, just
one with thirty-nine languages instead of one. Naming them is what keeps someone from picking it
for a language it was never trained on. `ct` in Dolphin's own table is Yue Chinese, carried here
under the ISO code `yue` that the rest of the catalog already uses.

Its config has only a model path — no language field, not even "auto" — so unlike Canary it can
neither be told a language nor be told wrong. That is also why it fits `DOLPHIN`
rather than needing anything from the input-language setting.

Licensing: Apache-2.0, stated in the export's own README rather than only on a web page; the
sherpa-onnx export is Apache-2.0 as well. Only the CTC branch is exported.

Length of a piece: Left at the conservative default: Dolphin states no limit, and sherpa-onnx does not crop it either, so there is nothing to raise this to that would not be a guess.

## GigaAM v4

~247 MB. GigaAM v4 (#503, sherpa-onnx's `nemo-transducer-punct-giga-am-v4-ru-en-2026-11-28`) —
GigaAM v3 Russian's successor, and the first GigaAM that hears English as well as Russian. It writes
punctuation and capitals in both, like v3 does in Russian.

Measured on FLEURS dev with sherpa-onnx 1.13.3, the runtime in `app/libs`, one recording per sentence,
greedy, on 2026-12-02: Russian 4.05 % WER against v3's 5.36 % on the same 150 sentences, a quarter
fewer mistakes, and about a fifth faster (101× against 83× real time on x86). English 6.13 % on the
same 144 files where Parakeet Ultra int8 read 6.70 % (#481), at a third of Ultra's size. No file came
back empty in either language. It loads on 1.13.3 without a code change: the same transducer shape and
`is_giga_am` metadata as v3.

It replaces v3 the way v3 replaced v2, by `replacedBy`: whoever has v3 keeps it and can
still choose and delete it; nobody new is offered it. The id is new, as it must be (#176).

Licensing: MIT (GigaChat Team), the licence file inside the export; the ONNX export is sherpa-onnx's
(Apache-2.0). Decoder and joiner are fp32, as in v3, so only the encoder carries `.int8.`.

Length of a piece: The same 25 s ceiling in GigaAM's README as for v3; FLEURS' 30 s sentences decoded whole on the desktop, but the app keeps the margin it gives v3.

## GigaAM v3 Russian

~232 MB. GigaAM v3 Russian (issue #406) — GigaAM v2 Russian's successor: slightly smaller, and the
first Russian in this catalog that writes punctuation and normalises numbers (the upstream
`v3_e2e_rnnt` line; the plain v3 without `punct` in its name does neither).

Not a stock NeMo model: its metadata carries `is_giga_am=1`, `subsampling_factor=4` and an empty
`normalize_type`, and sherpa-onnx reads that flag to override the feature dimension to 64 behind
our `featureDim = 80`. Verified by decoding against the vendored 1.13.3 — which is also the reason
nobody should make the feature config model-dependent.

Licensing: MIT (GigaChat Team) — the licence file travels inside the export itself, not just on
the repo page; the ONNX export is sherpa-onnx's (Apache-2.0). Its decoder and joiner are fp32,
like v2's, so only the encoder carries an `.int8.` name.

Length of a piece: GigaAM's own README: transcription "is applicable for audio only up to 25 seconds"; anything longer wants their external-VAD long-form path. The app was feeding it 29.

## GigaAM v2 Russian

~241 MB. GigaAM v2 Russian (issue #255) — a Russian-specialized NeMo transducer from Salute Devices,
where Parakeet only covers Russian as one of 25. Same architecture as the Parakeet entries, so it
needs no runtime of its own.

Licensing: GigaAM v2 is MIT (the earlier 2024 v1 was non-commercial — that one is deliberately not
here); the ONNX export is sherpa-onnx's (Apache-2.0).

Length of a piece: Same 25 s ceiling as v3. Its whole vocabulary is 196 bytes of Cyrillic letters with not one mark in it, which is the difference GigaAM v3 Russian was added for — and the reason nobody new is offered this one.

## Kroko

**Attribution / licensing:** Kroko ASR community models by Banafo, licensed **CC-BY-SA**; exported
to sherpa-onnx ONNX by the sherpa-onnx project (Apache-2.0). ShareAlike governs adaptations of the
model — these files are mirrored verbatim — and both licenses permit redistribution with
attribution. See NOTICE.

**Provenance.** German, English and French use sherpa-onnx's own published conversion, which is a
leaner re-export (~70 MB encoder) and measurably better than the upstream build. Every other
language only exists upstream, so those files are extracted from Banafo's `.data` containers —
a plain `u32 length | blob` archive holding exactly encoder/decoder/joiner/tokens — and carry the
~155 MB encoder. That size difference is real: the large build decodes roughly 1.5–2x slower.

Unlike Whisper these need **no** VAD companion file: the recognizer detects speech pauses itself
(endpointing), which is also what settles a segment during live dictation.

## Smart Turn v3

The Smart Turn v3.2 semantic turn-completion model for long-form auto-split (issue #191). Kept out
of the list because it is not an STT model (it never appears in the transcription-model picker); it is
downloaded on demand from the Smart Turn checkbox in the long-form settings. Single derived model
file (Pipecat classifier + Whisper feature graph), verified after download.
