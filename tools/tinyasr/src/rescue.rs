// Copyright (C) 2026 DevEmperor (Dictate)
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0

//! Finds speech the recogniser wrote nothing for, and decodes it again on its own.
//!
//! TinyASR sometimes stops writing in the middle of a recording: it returned "こんにちは。" for a three-second sentence
//! that went on without a pause, and nothing at all for some recordings that start in the middle of a word (#107 in
//! its tracker). The same seconds decoded by themselves, with a little silence before them, come out right. A dictation
//! that loses its second half is worse than one with a wrong word, so every stretch of speech is checked against the
//! times of the words.
//!
//! The other way round it writes words for silence ("Hvala.", "Thank you."; #29 there), so silence at either end is
//! cut off first, and a recording without speech is not decoded.

use tinyasr::{Models, Transcription, Vad, VadState, Word};

const RATE: f32 = tinyasr::SAMPLE_RATE as f32;
/// Samples per answer of Silero VAD (32 ms).
const CHUNK: usize = 512;
const CHUNK_SECONDS: f32 = CHUNK as f32 / RATE;
/// Speech without a word that counts as lost. Longer than the slack in the word times.
pub const LOST: f32 = 0.9;
/// The same for a recording with no word at all, which may be a single "yes".
pub const LOST_ALL: f32 = 0.2;
/// Silence put around a stretch that is decoded on its own, and kept around the speech of a whole recording.
const LEAD: f32 = 0.3;

/// How strongly custom words are favoured, per letter group. TinyASR's own 1.3 left "Siobhan" as "Shivan" and the
/// "Dictate-Tastatur" as "Diktatastatur"; 2 wrote both right, and still no word that was not said, with lists made of
/// words close to the spoken ones. From 2.5 on it began to (measured 2027-01-01).
pub const WORD_SCORE: f32 = 2.0;

/// The recogniser with a voice detector of its own (TinyASR keeps its copy to itself).
pub struct Engine {
    pub models: Models,
    vad: Vad,
}

// A live dictation and a recording may be read by the same model at once, from two threads.
const _: fn() = || {
    fn shared<T: Send + Sync>() {}
    shared::<Engine>();
};

/// What one recognition was asked for.
#[derive(Clone)]
pub struct Request {
    pub language: String,
    /// Custom words.
    pub words: Vec<String>,
    pub beam: usize,
}

impl Engine {
    pub fn new(models: Models, silero_vad: &[u8]) -> Result<Engine, String> {
        Ok(Engine { models, vad: Vad::from_onnx(silero_vad).map_err(str::to_string)? })
    }

    /// Whether each 32 ms of `audio` are speech.
    fn speech(&self, audio: &[f32]) -> Vec<bool> {
        let (mut state, mut on) = (VadState::new(), false);
        audio
            .chunks_exact(CHUNK)
            .map(|chunk| {
                let p = self.vad.chunk(&mut state, chunk);
                on = p > 0.5 || (on && p > 0.35);
                on
            })
            .collect()
    }

    fn decode(&self, audio: &[f32], request: &Request, beam: usize) -> Result<Vec<Word>, String> {
        let mut file = Transcription::new(&self.models, &request.language, beam)?;
        let words: Vec<&str> = request.words.iter().map(String::as_str).collect();
        file.set_context_phrases(&words, WORD_SCORE);
        file.push(audio);
        file.finish();
        Ok(file.flatten().collect())
    }

    /// The words of a finished recording.
    pub fn transcribe(&self, audio: &[f32], request: &Request) -> Result<Vec<Word>, String> {
        let speech = self.speech(audio);
        let Some((from, to)) = ends(&speech) else { return Ok(Vec::new()) };
        let audio = cut(audio, from - LEAD, to + LEAD);
        let words = self.decode(audio, request, request.beam)?;
        let least = if words.is_empty() { LOST_ALL } else { LOST };
        self.complete(audio, 0.0, words, request, audio.len() as f32 / RATE, least)
    }

    /// `words` with what was said between them and was not written: at least `least` seconds of speech. `audio` starts
    /// at `start` seconds, as the words count; only what was said up to `until` is looked at.
    pub fn complete(
        &self,
        audio: &[f32],
        start: f32,
        words: Vec<Word>,
        request: &Request,
        until: f32,
        least: f32,
    ) -> Result<Vec<Word>, String> {
        let lost = lost(&self.speech(audio), start, &words, until, least);
        let mut out = words;
        for (from, to) in lost {
            let mut piece = vec![0.0; (LEAD * RATE) as usize];
            piece.extend_from_slice(cut(audio, from - start - 0.1, to - start + 0.1));
            piece.resize(piece.len() + (LEAD * RATE) as usize, 0.0);
            let mut found = self.decode(&piece, request, request.beam)?;
            if found.is_empty() {
                // the two searches fail on different recordings
                found = self.decode(&piece, request, if request.beam == 1 { tinyasr::DEFAULT_BEAM } else { 1 })?;
            }
            for word in &mut found {
                word.start = (word.start + from - 0.1 - LEAD).clamp(from, to);
                word.end = (word.end + from - 0.1 - LEAD).clamp(from, to);
            }
            let at = out.iter().position(|w| w.start >= from).unwrap_or(out.len());
            // the end of the word before it may have been heard a second time
            if at > 0 && found.first().is_some_and(|w| same(&w.text, &out[at - 1].text)) {
                found.remove(0);
            }
            out.splice(at..at, found);
        }
        Ok(out)
    }
}

/// When the sound of a word is over. The recogniser times letters as it writes them, and a word it knows as one piece
/// is written at once, however long it takes to say: so never sooner than such a word can be said.
pub fn sounded(word: &Word) -> f32 {
    let least: f32 = word.text.chars().filter(|c| c.is_alphanumeric()).map(|c| if wide(c) { 0.16 } else { 0.06 }).sum();
    word.end.max(word.start + least)
}

/// A character of Chinese or Japanese writing, which puts no spaces between words.
pub fn wide(c: char) -> bool {
    matches!(c, '\u{3000}'..='\u{30FF}' | '\u{3400}'..='\u{4DBF}' | '\u{4E00}'..='\u{9FFF}' | '\u{FF00}'..='\u{FFEF}')
}

fn same(a: &str, b: &str) -> bool {
    let plain = |s: &str| s.chars().filter(|c| c.is_alphanumeric()).flat_map(char::to_lowercase).collect::<String>();
    plain(a) == plain(b)
}

/// The part of `audio` between two times in seconds.
fn cut(audio: &[f32], from: f32, to: f32) -> &[f32] {
    let at = |t: f32| ((t.max(0.0) * RATE) as usize).min(audio.len());
    &audio[at(from)..at(to).max(at(from))]
}

/// Where the speech starts and ends, in seconds.
fn ends(speech: &[bool]) -> Option<(f32, f32)> {
    let first = speech.iter().position(|s| *s)?;
    let last = speech.iter().rposition(|s| *s)?;
    Some((first as f32 * CHUNK_SECONDS, (last + 1) as f32 * CHUNK_SECONDS))
}

/// The stretches, from their first to their last speech, where no word was written.
fn lost(speech: &[bool], start: f32, words: &[Word], until: f32, least: f32) -> Vec<(f32, f32)> {
    let gaps = core::iter::once(start)
        .chain(words.iter().map(sounded))
        .zip(words.iter().map(|w| w.start).chain(core::iter::once(until)));
    gaps.filter_map(|(from, to)| {
        let index = |t: f32| (((t - start) / CHUNK_SECONDS).max(0.0) as usize).min(speech.len());
        let (a, b) = (index(from), index(to));
        let heard = speech.get(a..b)?;
        let (first, last) = ends(heard)?;
        let amount = heard.iter().filter(|s| **s).count() as f32 * CHUNK_SECONDS;
        let base = start + a as f32 * CHUNK_SECONDS;
        (amount >= least).then_some((base + first, base + last))
    })
    .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn word(start: f32, end: f32) -> Word {
        Word { text: "x".into(), start, end, join: false }
    }

    /// `true` for the given seconds.
    fn heard(stretches: &[(f32, f32)], seconds: f32) -> Vec<bool> {
        (0..(seconds / CHUNK_SECONDS) as usize)
            .map(|i| stretches.iter().any(|(a, b)| (*a..*b).contains(&(i as f32 * CHUNK_SECONDS))))
            .collect()
    }

    #[test]
    fn speech_behind_the_last_word_is_lost() {
        let speech = heard(&[(0.1, 3.0)], 3.3);
        let found = lost(&speech, 0.0, &[word(0.1, 0.8)], 3.3, LOST);
        assert_eq!(found.len(), 1);
        assert!((found[0].0 - 0.8).abs() < 0.05 && (found[0].1 - 3.0).abs() < 0.05, "{found:?}");
    }

    #[test]
    fn a_pause_or_the_slack_of_a_word_is_not() {
        let speech = heard(&[(0.1, 1.2), (4.0, 5.2)], 6.0);
        assert!(lost(&speech, 0.0, &[word(0.1, 0.8), word(4.2, 4.9)], 6.0, LOST).is_empty());
    }

    #[test]
    fn a_word_written_at_once_still_takes_its_time() {
        let hello = Word { text: "こんにちは。".into(), start: 0.1, end: 0.14, join: true };
        assert!((sounded(&hello) - 0.9).abs() < 0.01);
        assert!((sounded(&word(1.0, 2.0)) - 2.0).abs() < 0.01);
    }

    #[test]
    fn a_single_yes_without_a_word_is_lost() {
        let speech = heard(&[(0.5, 0.85)], 1.5);
        assert_eq!(lost(&speech, 0.0, &[], 1.5, LOST_ALL).len(), 1);
        assert!(lost(&heard(&[], 1.5), 0.0, &[], 1.5, LOST_ALL).is_empty());
    }

    #[test]
    fn times_count_from_where_the_audio_starts() {
        let speech = heard(&[(0.0, 2.0)], 2.0);
        let found = lost(&speech, 10.0, &[word(11.6, 12.0)], 12.0, LOST);
        assert!((found[0].0 - 10.0).abs() < 0.05 && (found[0].1 - 11.6).abs() < 0.05, "{found:?}");
    }

    #[test]
    fn the_same_word_heard_twice_is_recognised() {
        assert!(same("Hello,", "hello"));
        assert!(!same("Hello", "Hallo"));
    }
}
