/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.popup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.round
import dev.patrickgold.florisboard.ime.keyboard.Key
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.florisboard.lib.snygg.SnyggQueryAttributes
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

val GlobalStateNumPopupsShowing = MutableStateFlow(0)

/**
 * How far a key or popup label may shrink to fit its box, or null to keep the themed size. A user's own
 * symbol key (issue #342) can say `->`, a word, or an e-mail address on a long press; at the themed size
 * that runs far past its box. One or two code points — a letter, a symbol, an emoji with its variation
 * selector — are left alone, which keeps every built-in key exactly as it was.
 */
fun labelShrinkRatio(label: String): Float? =
    if (label.codePointCount(0, label.length) > 2) 0.3f else null

/**
 * How many lines a label that shrinks (see [labelShrinkRatio]) may wrap over, on a key and in a popup,
 * so that an e-mail address breaks instead of shrinking to a sliver (Jannis's call). The corner hint
 * keeps one line: wrapped, it would run into the key's own label.
 */
const val LONG_LABEL_MAX_LINES = 3

/**
 * Down to this fraction of the themed size a long label stays on one line; only what does not fit even
 * then wraps. Without it auto-size takes the largest size in any number of lines and breaks a word as
 * short as "mfg".
 */
const val LONG_LABEL_ONE_LINE_RATIO = 0.55f

/**
 * A long label in a long-press popup is drawn at this fraction of the themed size, the same for every
 * element (issue #342). Its element is sized for one line of it, up to a fixed width; beyond that it wraps
 * over up to [LONG_LABEL_MAX_LINES] and ends in an ellipsis, shrinking at most to [POPUP_LONG_LABEL_MIN_RATIO]
 * of this when even three lines would not hold it.
 */
const val POPUP_LONG_LABEL_SIZE = 0.55f
const val POPUP_LONG_LABEL_MIN_RATIO = 0.75f

/** Short enough that whoever knows the popup by heart and slides at once is never waiting for it. */
private const val POPUP_GROW_MS = 70

/** The highlight's way from one element to the next. */
private const val POPUP_GLIDE_MS = 90

@Composable
fun PopupBaseBox(
    modifier: Modifier = Modifier,
    attributes: SnyggQueryAttributes,
    key: Key,
    shouldIndicateExtendedPopups: Boolean,
): Unit = with(LocalDensity.current) {
    DisposableEffect(key) {
        GlobalStateNumPopupsShowing.update { it + 1 }
        onDispose {
            GlobalStateNumPopupsShowing.update { it - 1 }
        }
    }

    SnyggBox(
        elementName = FlorisImeUi.KeyPopupBox.elementName,
        attributes = attributes,
        modifier = modifier,
    ) {
        key.label?.let { label ->
            SnyggBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(key.visibleBounds.height.toDp())
                    .align(Alignment.TopCenter),
            ) {
                val shrink = labelShrinkRatio(label)
                SnyggText(
                    modifier = Modifier.align(Alignment.Center),
                    maxLines = shrink?.let { LONG_LABEL_MAX_LINES },
                    autoSizeMinRatio = shrink,
                    autoSizeOneLineRatio = shrink?.let { LONG_LABEL_ONE_LINE_RATIO },
                    textAlign = shrink?.let { TextAlign.Center },
                    text = label,
                )
            }
        }
        if (shouldIndicateExtendedPopups) {
            SnyggIcon(
                elementName = FlorisImeUi.KeyPopupExtendedIndicator.elementName,
                attributes = attributes,
                modifier = Modifier.align(Alignment.CenterEnd),
                imageVector = Icons.Default.MoreHoriz,
            )
        }
    }
}

@Composable
fun PopupExtBox(
    modifier: Modifier = Modifier,
    attributes: SnyggQueryAttributes,
    elements: List<List<PopupUiController.Element>>,
    elemArrangement: Arrangement.Horizontal,
    elemWidth: Dp,
    elemHeight: Dp,
    activeElementIndex: Int,
): Unit = with(LocalDensity.current) {
    // Where an element lies in the box. The rows are drawn bottom up, and a row that is not full keeps to
    // the side the popup is anchored on.
    val columns = elements.maxOf { it.size }
    fun placeOf(orderedIndex: Int): Offset? {
        elements.forEachIndexed { rowIndex, row ->
            val column = row.indexOfFirst { it.orderedIndex == orderedIndex }
            if (column < 0) return@forEachIndexed
            val before = if (elemArrangement == Arrangement.End) columns - row.size else 0
            return Offset((before + column) * elemWidth.toPx(), (elements.size - 1 - rowIndex) * elemHeight.toPx())
        }
        return null
    }
    val activePlace = placeOf(activeElementIndex)
    // The popup grows out of the key, from under the finger. It is there from the first frame and does most of
    // its way right away: the finger has already waited out the long press.
    val growth = remember { Animatable(0f) }
    LaunchedEffect(Unit) { growth.animateTo(1f, tween(POPUP_GROW_MS, easing = LinearOutSlowInEasing)) }
    val growFrom = remember {
        TransformOrigin(((activePlace?.x ?: 0f) + elemWidth.toPx() / 2f) / (columns * elemWidth.toPx()), 1f)
    }
    SnyggBox(
        elementName = FlorisImeUi.KeyPopupBox.elementName,
        attributes = attributes,
        modifier = modifier.graphicsLayer {
            alpha = 0.5f + 0.5f * growth.value
            scaleX = 0.75f + 0.25f * growth.value
            scaleY = scaleX
            transformOrigin = growFrom
        },
    ) {
        // One highlight that travels with the finger, instead of one per element going on and off.
        if (activePlace != null) {
            val place = animateOffsetAsState(activePlace, tween(POPUP_GLIDE_MS), label = "popupHighlight")
            val activeCode = elements.firstNotNullOf { row -> row.find { it.orderedIndex == activeElementIndex } }.data.code
            SnyggBox(
                elementName = FlorisImeUi.KeyPopupElement.elementName,
                attributes = attributes.plus(FlorisImeUi.Attr.Code to activeCode),
                selector = SnyggSelector.FOCUS,
                modifier = Modifier
                    .absoluteOffset { place.value.round() }
                    .size(elemWidth, elemHeight),
            ) {}
        }
        SnyggColumn {
            for (row in elements.asReversed()) {
                SnyggRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .requiredHeight(elemHeight),
                    horizontalArrangement = elemArrangement,
                ) {
                    for (element in row) {
                        PopupElement(
                            element = element,
                            attributes = attributes.plus(FlorisImeUi.Attr.Code to element.data.code),
                            active = activeElementIndex == element.orderedIndex,
                            modifier = Modifier.size(elemWidth, elemHeight),
                        )
                    }
                }
            }
        }
    }
}

/** What stands on the highlight or beside it. It has the highlight's ink while it is [active], not its surface. */
@Composable
private fun PopupElement(
    element: PopupUiController.Element,
    attributes: SnyggQueryAttributes,
    active: Boolean,
    modifier: Modifier,
) {
    val style = rememberSnyggThemeQuery(
        elementName = FlorisImeUi.KeyPopupElement.elementName,
        attributes = attributes,
        selector = if (active) SnyggSelector.FOCUS else SnyggSelector.NONE,
    )
    val ink by animateColorAsState(style.foreground(), tween(POPUP_GLIDE_MS), label = "popupInk")
    SnyggBox(
        elementName = FlorisImeUi.KeyPopupElement.elementName,
        attributes = attributes,
        modifier = modifier,
    ) {
        element.label?.let { label ->
            val long = labelShrinkRatio(label) != null
            SnyggText(
                modifier = Modifier.align(Alignment.Center),
                maxLines = if (long) LONG_LABEL_MAX_LINES else null,
                overflow = if (long) TextOverflow.Ellipsis else null,
                fontSizeMultiplier = if (long) POPUP_LONG_LABEL_SIZE else 1f,
                autoSizeMinRatio = if (long) POPUP_LONG_LABEL_MIN_RATIO else null,
                textAlign = if (long) TextAlign.Center else null,
                color = ink,
                text = label,
            )
        }
        element.icon?.let { icon ->
            SnyggIcon(
                modifier = Modifier.align(Alignment.Center),
                imageVector = icon,
                tint = ink,
            )
        }
    }
}
