/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.smartbar.quickaction

import dev.patrickgold.florisboard.dictate.DictateLegacyLayout
import dev.patrickgold.florisboard.dictate.DictatePromptsLayout
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe

/** Which actions the bar and the overflow grid offer. */
class QuickActionsOverflowTest : FunSpec({

    val classic = QuickAction.InsertKey(TextKeyData.DICTATE_CLASSIC_LAYOUT)
    val prompts = QuickAction.InsertKey(TextKeyData.DICTATE_PROMPTS)
    val actions = QuickActionArrangement.Default.dynamicActions

    test("the way back to the classic layout is there only when both layouts are in use") {
        actions.filterDictateHidden(DictatePromptsLayout.ROW, DictateLegacyLayout.SWIPE) shouldContain classic
        actions.filterDictateHidden(DictatePromptsLayout.ROW, DictateLegacyLayout.OFF) shouldNotContain classic
        actions.filterDictateHidden(DictatePromptsLayout.ROW, DictateLegacyLayout.LOCKED) shouldNotContain classic
    }

    test("each hidden action goes by its own setting, and nothing else goes") {
        actions.filterDictateHidden(DictatePromptsLayout.PANEL, DictateLegacyLayout.SWIPE) shouldBe actions
        actions.filterDictateHidden(DictatePromptsLayout.ROW, DictateLegacyLayout.SWIPE) shouldBe actions - prompts
        actions.filterDictateHidden(DictatePromptsLayout.PANEL, DictateLegacyLayout.OFF) shouldBe actions - classic
    }
})
