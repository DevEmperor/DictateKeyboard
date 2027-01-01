// Copyright (C) 2026 DevEmperor (Dictate)
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0

//! Runs a pack on a recording on the computer, through the same code the app calls (issue #549):
//!
//!     tinyasr-check <pack.tzf> <silero_vad.onnx> langs
//!     tinyasr-check <pack.tzf> <silero_vad.onnx> <language> <16 kHz mono 16-bit .wav> [live|plain|greedy] [custom words, comma separated]
//!     tinyasr-check lid <tinylid.bin> <silero_vad.onnx> <en,de,…> <.wav>
//!
//! "plain" is TinyASR on its own, without the search for lost speech.

use dictate_tinyasr::rescue::{Engine, Request};
use dictate_tinyasr::{Live, events, joined};
use tinyasr::{Files, Models, Transcription, lid};

fn read(path: &str) -> Vec<u8> {
    std::fs::read(path).unwrap_or_else(|e| panic!("{path}: {e}"))
}

/// The samples after the `data` header.
fn wav(path: &str) -> Vec<f32> {
    let bytes = read(path);
    let data = bytes.windows(4).position(|w| w == b"data").expect("a wav file") + 8;
    bytes[data..].chunks_exact(2).map(|b| i16::from_le_bytes([b[0], b[1]]) as f32 / 32768.0).collect()
}

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let arg = |i: usize| args.get(i).map(String::as_str).unwrap_or("");
    if arg(0) == "lid" {
        let mut model = lid::Model::from_bytes(&read(arg(1))).unwrap();
        model.set_vad(&read(arg(2))).unwrap();
        let candidates: Vec<&str> = arg(3).split(',').collect();
        println!("{:?}", model.detect(&wav(arg(4)), &candidates));
        return;
    }
    let vad = read(arg(1));
    let engine = Engine::new(Models::load(Files { asr: &read(arg(0)), vad: &vad }).unwrap(), &vad).unwrap();
    if arg(2) == "langs" {
        println!("{}", engine.models.langs().join(","));
        return;
    }
    let audio = wav(arg(3));
    let request = Request {
        language: arg(2).to_string(),
        words: arg(5).split(',').filter(|w| !w.is_empty()).map(str::to_string).collect(),
        beam: if arg(4) == "greedy" { 1 } else { tinyasr::DEFAULT_BEAM },
    };
    match arg(4) {
        "live" => {
            let mut live = Live::new(&engine, request, false).unwrap();
            for chunk in audio.chunks(1600) {
                let said = events(&live.push(chunk).unwrap());
                if !said.is_empty() {
                    println!("{}", said.replace('\u{1E}', " | "));
                }
            }
            println!("END {}", events(&live.finish().unwrap()).replace('\u{1E}', " | "));
        }
        "plain" => {
            let mut file = Transcription::new(&engine.models, arg(2), request.beam).unwrap();
            file.push(&audio);
            file.finish();
            println!("{}", file.map(|piece| joined(&piece)).collect::<String>());
        }
        _ => println!("{}", joined(&engine.transcribe(&audio, &request).unwrap())),
    }
}
