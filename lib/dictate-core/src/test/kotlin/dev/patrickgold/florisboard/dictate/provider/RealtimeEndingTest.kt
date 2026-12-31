/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

import dev.patrickgold.florisboard.dictate.provider.RealtimeTailWatch.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals

/** What becomes of a stopped realtime dictation: its text, the recording once more, or nothing (#542). */
class RealtimeEndingTest {

    private fun ending(
        speech: SpeechFound = SpeechFound.ENOUGH,
        failed: Boolean = false,
        tail: Outcome = Outcome.PROVIDER,
        transcript: String = "Hello there.",
    ) = RealtimeEnding.of(speech, failed, tail, transcript)

    @Test
    fun aWholeTranscriptIsCommitted() {
        assertEquals(RealtimeEnding.COMMIT, ending(tail = Outcome.PROVIDER))
        assertEquals(RealtimeEnding.COMMIT, ending(tail = Outcome.SILENCE))
    }

    @Test
    fun aStreamThatDidNotDeliverGoesThroughTheRecording() {
        assertEquals(RealtimeEnding.STREAM_FAILED, ending(failed = true))
        assertEquals(RealtimeEnding.STALLED, ending(tail = Outcome.STALLED))
        assertEquals(RealtimeEnding.TAIL_CAP, ending(tail = Outcome.CAP))
        assertEquals(RealtimeEnding.EMPTY_TRANSCRIPT, ending(transcript = ""))
    }

    @Test
    fun aFailedStreamIsReportedAsOneWhateverElseWentWrong() {
        assertEquals(RealtimeEnding.STREAM_FAILED, ending(failed = true, tail = Outcome.STALLED, transcript = ""))
    }

    @Test
    fun textHeardInASilentRecordingIsDropped() {
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.NONE))
    }

    /** A "Yes." said on its own is that short, and the stream has heard it right. */
    @Test
    fun aShortWordTheStreamHeardIsKept() {
        assertEquals(RealtimeEnding.COMMIT, ending(speech = SpeechFound.BRIEF, transcript = "Yes."))
    }

    /** What the check has always refused to upload is not uploaded here either: it may be a tap on the table. */
    @Test
    fun aShortSoundIsNotSentAgainWhenTheStreamDidNotDeliver() {
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.BRIEF, failed = true))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.BRIEF, tail = Outcome.STALLED))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.BRIEF, tail = Outcome.CAP))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.BRIEF, transcript = ""))
    }

    @Test
    fun aSilentRecordingIsNotSentAgainWhenTheStreamDidNotDeliver() {
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.NONE, failed = true))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.NONE, tail = Outcome.STALLED))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.NONE, tail = Outcome.CAP))
        assertEquals(RealtimeEnding.SILENT, ending(speech = SpeechFound.NONE, transcript = ""))
    }
}
