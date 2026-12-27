/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.window

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class KeyboardOpenRequestTest : FunSpec({

    test("a request opens the next keyboard, once") {
        val request = KeyboardOpenRequest()
        request.take() shouldBe false
        request.make()
        request.take() shouldBe true
        request.take() shouldBe false
    }

    test("a request nobody took in time does not surface in some other field") {
        var now = 0L
        val request = KeyboardOpenRequest { now }
        request.make()
        now = KeyboardOpenRequest.TTL_NANOS
        request.take() shouldBe false
        // And it is gone, not merely late.
        now = 0L
        request.take() shouldBe false
    }
})
