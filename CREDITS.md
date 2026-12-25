# Credits

Dictate Keyboard is a fork of [FlorisBoard](https://github.com/florisboard/florisboard), copyright © The FlorisBoard
Contributors, licensed under the [Apache License 2.0](LICENSE). The required attribution notices are in [NOTICE](NOTICE).

It also builds on the following work. The app lists the attributions for its word lists and data under
**Settings → About**.

- On-device transcription uses [OpenAI Whisper](https://openai.com/index/whisper/) (MIT),
  NVIDIA's [Parakeet](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3),
  [Canary](https://huggingface.co/nvidia/canary-180m-flash) and
  [FastConformer](https://huggingface.co/nvidia/stt_de_fastconformer_hybrid_large_pc) models,
  moondream's [Parakeet Ultra](https://huggingface.co/moondream/parakeet-ultra) post-train,
  [Fluid Speech Pro](https://huggingface.co/FluidVoice-Labs/fluid-speech-pro) by FluidVoice and the
  primeline German fine-tune (CC-BY-4.0),
  [GigaAM](https://github.com/salute-developers/GigaAM) for Russian and, since v4, English (MIT),
  [Dolphin](https://github.com/DataoceanAI/Dolphin) by DataoceanAI and Tsinghua University for 40
  Eastern languages (Apache-2.0),
  Cohere's [Transcribe 2 Nano](https://huggingface.co/CohereLabs/cohere-transcribe-2.0-nano) (Apache-2.0),
  and — for live transcription — the [Kroko ASR](https://huggingface.co/Banafo/Kroko-ASR)
  community models by Banafo (CC-BY-SA). They are exported to ONNX by
  [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) — except Parakeet Ultra, whose weights are
  substituted into sherpa-onnx's own Parakeet graph, since upstream publishes no ONNX build, and
  Fluid Speech Pro, which is FluidVoice's own ONNX build with int8 compute switched on, and Cohere
  Transcribe 2 Nano, whose 4-bit ONNX build comes from whisperian and Sporer, checked weight by weight
  against Cohere's own.
- The Lattice button design is ported from
  [thinking-orbs](https://github.com/Jakubantalik/thinking-orbs) by Jakub Antalik (MIT).
- Offline translation uses Mozilla's [Firefox Translations](https://github.com/mozilla/translations)
  models and its Bergamot engine (MPL-2.0), built on [Marian NMT](https://marian-nmt.github.io) (MIT).
- GIF search is powered by [KLIPY](https://klipy.com); GIFs are served by KLIPY under their terms.
