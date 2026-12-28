/*
 * Copyright (C) 2022-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.smartbar.quickaction

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard.rememberTileEntrance
import dev.patrickgold.florisboard.ime.keyboard.tileEntrance
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.collectAsState
import org.florisboard.lib.compose.panelScrollbar
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggText

@Composable
fun QuickActionsOverflowPanel() {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()

    val actionArrangement by prefs.smartbar.actionArrangement.collectAsState()
    val secondActions by prefs.smartbar.actionSecondActions.collectAsState()
    val evaluator by keyboardManager.activeSmartbarEvaluator.collectAsState()
    val promptsLayout by prefs.dictate.promptsLayout.collectAsState()
    val legacyLayout by prefs.dictate.legacyLayout.collectAsState()
    val accentColor by prefs.theme.accentColor.collectAsState()
    val gridState = rememberLazyGridState()

    // Apply the same Dictate filtering as QuickActionsRow so the row/overflow split stays consistent.
    val dynamicActions = actionArrangement.dynamicActions.filterDictateHidden(promptsLayout, legacyLayout)
    val dynamicActionsCountToShow = when {
        dynamicActions.isEmpty() -> 0
        else -> {
            (dynamicActions.size - keyboardManager.smartbarVisibleDynamicActionsCount).coerceIn(dynamicActions.indices)
        }
    }
    val visibleActions = remember(actionArrangement, dynamicActionsCountToShow, promptsLayout, legacyLayout) {
        dynamicActions.takeLast(dynamicActionsCountToShow)
    }

    SnyggBox(
        elementName = FlorisImeUi.SmartbarActionsOverflow.elementName,
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.keyboardUiHeight()),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = overflowColumns(maxWidth)
            val tileHeight = overflowTileHeight(maxHeight, overflowTileNeededHeight(), overflowTileMinWidth())
            // The tiles come in from the corner the button sits in, one just after the other.
            val entrance = rememberTileEntrance()
            val lastTurn = (columns + (maxHeight / tileHeight).toInt()).coerceAtLeast(1)
            LazyVerticalGrid(
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    // The rows end where the panel ends, so nothing cut off at the bottom says there is
                    // more below. The bar does.
                    .panelScrollbar(gridState, accentColor),
                // Counted on the full width: the few dp of the scrollbar must not cost a column.
                columns = GridCells.Fixed(columns),
            ) {
                itemsIndexed(visibleActions) { index, action ->
                    val turn = (columns - 1 - index % columns) + index / columns
                    QuickActionButton(
                        action = action,
                        evaluator = evaluator,
                        modifier = Modifier
                            .tileEntrance(entrance, turn.toFloat() / lastTurn)
                            .height(tileHeight),
                        type = QuickActionBarType.INTERACTIVE_TILE,
                        secondAction = secondActions.childOf(action.keyData().code),
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SnyggButton(
                        elementName = FlorisImeUi.SmartbarActionsOverflowCustomizeButton.elementName,
                        onClick = { keyboardManager.activeState.isActionsEditorVisible = true },
                        modifier = Modifier
                            .wrapContentWidth(),
                    ) {
                        SnyggText(
                            text = stringRes(R.string.quick_actions_overflow__customize_actions_button),
                        )
                    }
                }
            }
        }
    }
}

/** The width a tile is not to fall below, in the overflow grid and in the editor that sorts it. */
@Composable
internal fun overflowTileMinWidth(): Dp = FlorisImeSizing.smartbarHeight.coerceAtLeast(1.dp) * 2.2f

/** How many tiles stand next to each other in [width]. */
@Composable
internal fun overflowColumns(width: Dp): Int = (width / overflowTileMinWidth()).toInt().coerceAtLeast(1)

/** What a tile needs for its icon over two lines of label, its margin included. */
@Composable
internal fun overflowTileNeededHeight(): Dp = with(LocalDensity.current) {
    OverflowTileInsets + OverflowTileIconSize.toDp() + OverflowTileLabelSize.toDp() * OverflowTileLabelLines
}

/** What the bundled themes give an overflow tile: 4 dp of margin and 4 dp of padding on either side. */
private val OverflowTileInsets = 16.dp

/** The themed icon size of a tile. */
private val OverflowTileIconSize = 24.sp

/** The label against the themed 14 sp. Two lines of it fit under the icon of a flat tile, 14 sp do not. */
internal const val OverflowTileLabelScale = 0.86f

/** The height of one line of that label. */
private val OverflowTileLabelSize = 14.sp * OverflowTileLabelScale * 1.18f

private const val OverflowTileLabelLines = 2

/**
 * How high a tile of the overflow grid is, its margin included: as low as an icon over two lines of label
 * allows ([needed]), stretched so that whole rows fill the [panel]. The tiles used to be squares, so their
 * height followed from the width of a column and a phone showed two rows of thirty-odd actions. Never
 * higher than [widest], or a panel with room for one row and a bit would draw one row of towers.
 */
internal fun overflowTileHeight(panel: Dp, needed: Dp, widest: Dp): Dp {
    val rows = (panel / needed).toInt().coerceAtLeast(1)
    return (panel / rows).coerceIn(needed, widest.coerceAtLeast(needed))
}
