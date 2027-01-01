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

/** How much speech the local check found in a recording. */
enum class SpeechFound {
    /** None at all. */
    NONE,

    /** Something, but too short to be uploaded for: a tap on the table, or a "Yes." said on its own. */
    BRIEF,

    /** Enough for a dictation, or the check could not tell. */
    ENOUGH,
}

/**
 * What becomes of a stopped realtime dictation: the stream's text is committed, the recording is transcribed
 * once more because the stream did not deliver, or nothing is written because nobody spoke (#542).
 */
enum class RealtimeEnding(
    /** Why the recording goes through the batch path instead, for the log; null when it does not. */
    val fallbackReason: String? = null,
) {
    COMMIT,

    /**
     * The recording holds no speech. Whatever the stream heard in it is made up, and the batch request would
     * only be asked to make something up as well. A [SpeechFound.BRIEF] sound is not sent again either, as it
     * is not in a batch dictation, but text a whole stream heard in it stays: it can be a short word.
     */
    SILENT,

    STREAM_FAILED("streamFailed"),
    STALLED("stalled"),
    TAIL_CAP("tailCap"),
    EMPTY_TRANSCRIPT("emptyTranscript"),
    ;

    companion object {
        fun of(
            speech: SpeechFound,
            failed: Boolean,
            tail: RealtimeTailWatch.Outcome,
            transcript: String,
        ): RealtimeEnding {
            val ending = when {
                failed -> STREAM_FAILED
                tail == RealtimeTailWatch.Outcome.STALLED -> STALLED
                !tail.complete -> TAIL_CAP
                transcript.isEmpty() -> EMPTY_TRANSCRIPT
                else -> COMMIT
            }
            return when (speech) {
                SpeechFound.NONE -> SILENT
                SpeechFound.BRIEF -> if (ending == COMMIT) COMMIT else SILENT
                SpeechFound.ENOUGH -> ending
            }
        }
    }
}
