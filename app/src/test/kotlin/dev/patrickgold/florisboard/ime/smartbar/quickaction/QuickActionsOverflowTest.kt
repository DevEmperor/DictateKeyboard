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

import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.dictate.DictateLegacyLayout
import dev.patrickgold.florisboard.dictate.DictatePromptsLayout
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

/** Which actions the bar and the overflow grid offer, and how high the grid draws them. */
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

    test("a phone keyboard shows three whole rows") {
        overflowTileHeight(panel = 207.dp, needed = 68.dp, widest = 88.dp) shouldBe 69.dp
    }

    test("a taller keyboard shows more rows and no bigger tiles") {
        val height = overflowTileHeight(panel = 280.dp, needed = 68.dp, widest = 88.dp)
        height shouldBe 70.dp
    }

    test("a label never loses its second line, however low the keyboard or large the font") {
        overflowTileHeight(panel = 50.dp, needed = 68.dp, widest = 88.dp) shouldBe 68.dp
        overflowTileHeight(panel = 207.dp, needed = 110.dp, widest = 88.dp) shouldBe 110.dp
    }

    test("a panel with room for one row and a bit does not draw one row of towers") {
        overflowTileHeight(panel = 130.dp, needed = 68.dp, widest = 88.dp) shouldBe 88.dp
    }

    test("whole rows fill the panel unless the tiles would outgrow their width") {
        for (panel in 68..600) {
            val height = overflowTileHeight(panel.dp, needed = 68.dp, widest = 88.dp)
            val rows = panel / height.value
            withClue("panel=$panel height=$height") {
                if (height < 88.dp) rows shouldBe (Math.round(rows).toFloat() plusOrMinus 0.001f)
            }
        }
    }
})
