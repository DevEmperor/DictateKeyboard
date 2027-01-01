/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.app.settings.dictate

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.shouldBeBetween
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThan

/** The voice the previews in the settings follow. */
class SampleVoiceTest : FunSpec({
    val levels = (0..1000).map { sampleVoice(it / 50f) }

    test("it is a level a microphone could have") {
        levels.forEach { it.shouldBeBetween(0f, 1f, 0f) }
    }

    test("it gets loud, and it takes a breath, so that both are to be seen") {
        levels.max() shouldBeGreaterThan 0.8f
        levels.count { it == 0f } shouldBeGreaterThan 50
    }
})
