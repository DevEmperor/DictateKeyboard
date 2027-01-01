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

package dev.patrickgold.florisboard.dictate.overlay

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe

/** Where the floating button's hold menu opens, in one direction of a window of 2000 with 30 kept free at each end. */
class BubbleMenuLayerTest : FunSpec({
    fun start(wish: Int, size: Int, button: IntRange) =
        cardStart(wish, size, near = 30, far = 1970, buttonStart = button.first, buttonEnd = button.last)

    test("a card that fits where it wants to be stays there") {
        start(wish = 700, size = 600, button = 950..1050) shouldBe 700
    }

    test("near an end it is pushed back in by the margin") {
        start(wish = -100, size = 600, button = 150..250) shouldBe 30
        start(wish = 1600, size = 600, button = 1850..1950) shouldBe 1370
    }

    test("it never leaves the button to be seen beside it, even one that stands in the margin") {
        for (at in 0..1900 step 10) {
            val from = start(wish = at + 50 - 300, size = 600, button = at..at + 100)
            from shouldBeLessThanOrEqual at
            from + 600 shouldBeGreaterThanOrEqual at + 100
        }
    }

    test("a card larger than the window starts at the near end") {
        start(wish = -200, size = 2400, button = 950..1050) shouldBe 30
    }
})
