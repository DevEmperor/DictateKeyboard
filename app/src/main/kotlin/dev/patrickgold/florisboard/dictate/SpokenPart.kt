/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.dictate.field.SpeechOnly

/**
 * [transcript] without hesitations and sound labels when the user asked for that (issue #505), else as it is.
 * One definition for a dictation, a shared file and a watch that dictates through the phone. [language] is the
 * one the audio went out with, empty or [DictateLanguages.DETECT] when it was left to detection. What stands
 * before [from] is the user's already (#421), and only the rest comes back.
 */
fun spokenPart(
    prefs: FlorisPreferenceModel,
    transcript: String,
    language: String = prefs.dictate.activeInputLanguage.get(),
    from: Int = 0,
): String = if (prefs.dictate.speechOnly.get()) {
    SpeechOnly.of(transcript, language.takeIf { it.isNotEmpty() && it != DictateLanguages.DETECT }, from)
} else {
    transcript.substring(from)
}
