// Copyright (C) 2026 DevEmperor (Dictate)
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0

//! What the JNI bridge (jni/dictate_tinyasr_jni.c) calls: TinyASR behind a small C ABI of our own (issue #549).
//!
//! TinyASR has a C ABI too. It is not used for two reasons:
//!
//! - a panic inside it ends the process, which for a keyboard means the keyboard. Here every call catches it and
//!   returns it as an error;
//! - it offers context only as free text it picks rare words out of, and not [`tinyasr::Session::set_context_phrases`],
//!   which takes exactly the words it is given. That is what a list of custom words is.
//!
//! Text goes out as the words already joined, a space before every word that is written with one, so that pieces can
//! be appended to each other as they are.

use std::ffi::{CStr, c_char};
use std::panic::{AssertUnwindSafe, catch_unwind};

use tinyasr::{Event, Models, Options, Session, Word, lid};

pub mod rescue;

use rescue::{Engine, Request};

/// The reason of a failure.
const FAILED: i32 = 0;
/// A result.
const TEXT: i32 = 1;
/// Nothing (more) to give.
const NONE: i32 = 2;

/// UTF-8 text handed to C, which gives it back to [`dta_text_free`]. Not NUL-terminated.
#[repr(C)]
pub struct Text {
    data: *mut u8,
    len: usize,
    cap: usize,
    status: i32,
}

impl Text {
    fn new(text: String, status: i32) -> Text {
        let mut bytes = core::mem::ManuallyDrop::new(text.into_bytes());
        Text { data: bytes.as_mut_ptr(), len: bytes.len(), cap: bytes.capacity(), status }
    }
}

/// Runs `body`; a panic becomes its message.
fn guarded(body: impl FnOnce() -> Result<Option<String>, String>) -> Text {
    match catch_unwind(AssertUnwindSafe(body)) {
        Ok(Ok(Some(text))) => Text::new(text, TEXT),
        Ok(Ok(None)) => Text::new(String::new(), NONE),
        Ok(Err(reason)) => Text::new(reason, FAILED),
        Err(panic) => {
            let reason = panic
                .downcast_ref::<String>()
                .map(String::as_str)
                .or_else(|| panic.downcast_ref::<&str>().copied())
                .unwrap_or("no reason given");
            Text::new(format!("tinyasr panicked: {reason}"), FAILED)
        }
    }
}

/// # Safety: `p` is null or a NUL-terminated string.
unsafe fn string<'a>(p: *const c_char) -> &'a str {
    if p.is_null() { "" } else { unsafe { CStr::from_ptr(p) }.to_str().unwrap_or("") }
}

/// # Safety: `p` is null or points to `n` floats.
unsafe fn samples<'a>(p: *const f32, n: usize) -> &'a [f32] {
    if p.is_null() || n == 0 { &[] } else { unsafe { core::slice::from_raw_parts(p, n) } }
}

/// The words as written, each with the space before it that belongs there.
pub fn joined(words: &[Word]) -> String {
    let mut out = String::new();
    for word in words {
        // TinyASR starts a sentence with a space in Chinese and Japanese too, where none is written
        let cjk = |c: Option<char>| c.is_some_and(rescue::wide);
        if !word.join && !(cjk(word.text.chars().next()) && (out.is_empty() || cjk(out.chars().next_back()))) {
            out.push(' ');
        }
        out.push_str(&word.text);
    }
    out
}

/// Separates the events of one live call; no word contains it.
const EVENT_END: char = '\u{1E}';

/// `C` text is final and follows everything final before it, `R` text replaces all of it, `P` text is what may still
/// change and replaces the last `P`.
pub fn events(events: &[Event]) -> String {
    let mut out = String::new();
    for event in events {
        let (kind, text) = match event {
            Event::Commit(words) => ('C', joined(words)),
            Event::Replace(words) => ('R', joined(words)),
            Event::Partial { open, tail } => ('P', joined(open) + &joined(tail)),
            Event::Eou { .. } => continue,
        };
        out.push(kind);
        out.push_str(&text);
        out.push(EVENT_END);
    }
    out
}

fn phrases(list: &str) -> Vec<&str> {
    list.lines().map(str::trim).filter(|p| !p.is_empty()).collect()
}

/// # Safety: the strings are NUL-terminated.
unsafe fn request(language: *const c_char, words: *const c_char, beam: u32) -> Request {
    Request {
        language: unsafe { string(language) }.to_string(),
        words: phrases(unsafe { string(words) }).into_iter().map(str::to_string).collect(),
        beam: if beam == 0 { tinyasr::DEFAULT_BEAM } else { beam as usize },
    }
}

fn now() -> f64 {
    use std::time::Instant;
    static START: std::sync::OnceLock<Instant> = std::sync::OnceLock::new();
    START.get_or_init(Instant::now).elapsed().as_secs_f64()
}

/// A live dictation. It keeps the audio behind the last final word, to look for words that were lost ([`rescue`]).
pub struct Live<'m> {
    engine: &'m Engine,
    session: Session<'m>,
    request: Request,
    audio: Vec<f32>,
    /// Samples before `audio`.
    dropped: usize,
}

impl<'m> Live<'m> {
    pub fn new(engine: &'m Engine, request: Request, low_cpu: bool) -> Result<Live<'m>, String> {
        let options = Options { clock: Some(Box::new(now)), low_cpu, ..Options::default() };
        let mut session = Session::new(&engine.models, &request.language, options)?;
        let words: Vec<&str> = request.words.iter().map(String::as_str).collect();
        session.set_context_phrases(&words, rescue::WORD_SCORE);
        Ok(Live { engine, session, request, audio: Vec::new(), dropped: 0 })
    }

    pub fn push(&mut self, pcm: &[f32]) -> Result<Vec<Event>, String> {
        self.audio.extend_from_slice(pcm);
        let events = self.session.push(pcm);
        self.completed(events)
    }

    pub fn finish(&mut self) -> Result<Vec<Event>, String> {
        // whoever taps stop does it right behind the last word, and without a pause there TinyASR takes the sentence
        // for broken off and ends it in "..."
        let mut events = self.session.push(&[0.0; 6400]);
        events.extend(self.session.finish());
        let mut events = self.completed(events)?;
        // what was said behind the last final word, or all of it if there was none
        let (start, end) = self.times();
        let least = if start == 0.0 { rescue::LOST_ALL } else { rescue::LOST };
        let rest = self.engine.complete(&self.audio, start, Vec::new(), &self.request, end, least)?;
        if !rest.is_empty() {
            events.push(Event::Commit(rest));
        }
        Ok(events)
    }

    /// From when to when the kept audio runs (s).
    fn times(&self) -> (f32, f32) {
        let rate = tinyasr::SAMPLE_RATE as f32;
        (self.dropped as f32 / rate, (self.dropped + self.audio.len()) as f32 / rate)
    }

    fn completed(&mut self, events: Vec<Event>) -> Result<Vec<Event>, String> {
        let mut out = Vec::with_capacity(events.len());
        for event in events {
            let Event::Commit(words) = event else {
                out.push(event);
                continue;
            };
            let Some(end) = words.last().map(rescue::sounded) else { continue };
            let words = self.engine.complete(&self.audio, self.times().0, words, &self.request, end, rescue::LOST)?;
            out.push(Event::Commit(words));
            let keep_from = ((end * tinyasr::SAMPLE_RATE as f32) as usize).clamp(self.dropped, self.dropped + self.audio.len());
            self.audio.drain(..keep_from - self.dropped);
            self.dropped = keep_from;
        }
        Ok(out)
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn dta_version() -> u32 {
    tinyasr::version()
}

/// # Safety: `text` came from a function of this file and is freed once.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_text_free(text: Text) {
    if !text.data.is_null() {
        drop(unsafe { Vec::from_raw_parts(text.data, text.len, text.cap) });
    }
}

/// The recogniser at `model` (an unpacked `.tzf`) and Silero VAD at `vad`. The answer lists the model's languages, one
/// per line.
///
/// # Safety: the strings are NUL-terminated, `out` is valid.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_load(model: *const c_char, vad: *const c_char, threads: u32, out: *mut *mut Engine) -> Text {
    guarded(|| {
        let (model, vad) = unsafe { (string(model), string(vad)) };
        // from the file, piece by piece, so that the 40 MB are never in memory twice
        let mut models = Models::load_file(model, vad).map_err(str::to_string)?;
        models.set_threads(threads as usize);
        let languages = models.langs().join("\n");
        let engine = Engine::new(models, &std::fs::read(vad).map_err(|e| e.to_string())?)?;
        unsafe { *out = Box::into_raw(Box::new(engine)) };
        Ok(Some(languages))
    })
}

/// # Safety: `engine` came from [`dta_load`]; nothing made from it is left.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_free(engine: *mut Engine) {
    if !engine.is_null() {
        let _ = catch_unwind(AssertUnwindSafe(|| drop(unsafe { Box::from_raw(engine) })));
    }
}

/// A finished recording. `words`: custom words, one per line. `beam`: 0 for TinyASR's own choice, 1 for greedy.
///
/// # Safety: `engine` came from [`dta_load`], the strings are NUL-terminated, `pcm` points to `n` floats.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_transcribe(
    engine: *const Engine,
    language: *const c_char,
    words: *const c_char,
    beam: u32,
    pcm: *const f32,
    n: usize,
) -> Text {
    guarded(|| {
        let engine = unsafe { engine.as_ref() }.ok_or("no model")?;
        let request = unsafe { request(language, words, beam) };
        Ok(Some(joined(&engine.transcribe(unsafe { samples(pcm, n) }, &request)?)))
    })
}

/// A live dictation.
///
/// # Safety: as for [`dta_transcribe`]; `engine` outlives the session, `out` is valid.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_session(
    engine: *const Engine,
    language: *const c_char,
    words: *const c_char,
    low_cpu: i32,
    out: *mut *mut Live<'static>,
) -> Text {
    guarded(|| {
        let engine: &'static Engine = unsafe { engine.as_ref() }.ok_or("no model")?;
        let live = Live::new(engine, unsafe { request(language, words, 0) }, low_cpu != 0)?;
        unsafe { *out = Box::into_raw(Box::new(live)) };
        Ok(None)
    })
}

/// # Safety: `session` came from [`dta_session`], `pcm` points to `n` floats.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_session_push(session: *mut Live<'static>, pcm: *const f32, n: usize) -> Text {
    guarded(|| {
        let session = unsafe { session.as_mut() }.ok_or("no session")?;
        Ok(Some(events(&session.push(unsafe { samples(pcm, n) })?)))
    })
}

/// # Safety: `session` came from [`dta_session`].
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_session_finish(session: *mut Live<'static>) -> Text {
    guarded(|| {
        let session = unsafe { session.as_mut() }.ok_or("no session")?;
        Ok(Some(events(&session.finish()?)))
    })
}

/// # Safety: `session` came from [`dta_session`] and is freed once.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_session_free(session: *mut Live<'static>) {
    if !session.is_null() {
        let _ = catch_unwind(AssertUnwindSafe(|| drop(unsafe { Box::from_raw(session) })));
    }
}

/// tinylid, which tells the spoken language, with Silero VAD so that it hears only the speech.
///
/// # Safety: the strings are NUL-terminated, `out` is valid.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_lid_load(model: *const c_char, vad: *const c_char, out: *mut *mut lid::Model) -> Text {
    guarded(|| {
        let (model, vad) = unsafe { (string(model), string(vad)) };
        let mut lid = lid::Model::from_file(model).map_err(str::to_string)?;
        lid.set_vad(&std::fs::read(vad).map_err(|e| e.to_string())?).map_err(str::to_string)?;
        unsafe { *out = Box::into_raw(Box::new(lid)) };
        Ok(None)
    })
}

/// The likeliest of `candidates` (one per line) as "code", a space and its probability; none without speech.
///
/// # Safety: `lid` came from [`dta_lid_load`], `candidates` is NUL-terminated, `pcm` points to `n` floats.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_lid_detect(lid: *const lid::Model, candidates: *const c_char, pcm: *const f32, n: usize) -> Text {
    guarded(|| {
        let lid = unsafe { lid.as_ref() }.ok_or("no model")?;
        let candidates = phrases(unsafe { string(candidates) });
        Ok(lid.detect(unsafe { samples(pcm, n) }, &candidates).map(|(code, p)| format!("{code} {p:.3}")))
    })
}

/// # Safety: `lid` came from [`dta_lid_load`] and is freed once.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dta_lid_free(lid: *mut lid::Model) {
    if !lid.is_null() {
        let _ = catch_unwind(AssertUnwindSafe(|| drop(unsafe { Box::from_raw(lid) })));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn word(text: &str, join: bool) -> Word {
        Word { text: text.into(), start: 0.0, end: 0.0, join }
    }

    #[test]
    fn words_keep_the_space_that_belongs_before_them() {
        assert_eq!(joined(&[word("Hello,", false), word("you", false)]), " Hello, you");
        assert_eq!(joined(&[word("你", true), word("好", true)]), "你好");
        assert_eq!(joined(&[word("你好。", false), word("再见。", false), word("OK", false)]), "你好。再见。 OK");
    }

    #[test]
    fn events_are_told_apart_by_their_first_letter() {
        let got = events(&[
            Event::Commit(vec![word("One.", false)]),
            Event::Eou { at: 1.0, p: 0.9 },
            Event::Partial { open: vec![word("Two", false)], tail: vec![word("three", false)] },
        ]);
        assert_eq!(got, "C One.\u{1E}P Two three\u{1E}");
    }

    #[test]
    fn a_panic_comes_back_as_an_error() {
        let text = guarded(|| panic!("boom"));
        assert_eq!(text.status, FAILED);
        let reason = unsafe { std::str::from_utf8(core::slice::from_raw_parts(text.data, text.len)) }.unwrap().to_string();
        assert!(reason.contains("boom"), "{reason}");
        unsafe { dta_text_free(text) };
    }
}
