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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.toSize
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.toIntOffset
import dev.patrickgold.jetpref.datastore.model.collectAsState as collectPrefAsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.panelScrollbar
import org.florisboard.lib.compose.stringRes
import kotlinx.coroutines.runBlocking
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggIconButton
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

private const val ItemNotFound = -1
private val NoopAction = QuickAction.InsertKey(TextKeyData(code = KeyCode.NOOP))
private val DragMarkerAction = QuickAction.InsertKey(TextKeyData(code = KeyCode.DRAG_MARKER))

@Composable
fun QuickActionsEditorPanel() {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()

    // We get the current arrangement once and do not observe on purpose
    val actionArrangement = remember { prefs.smartbar.actionArrangement.get() }
    var stickyAction by remember(actionArrangement) {
        mutableStateOf(actionArrangement.stickyAction ?: NoopAction)
    }
    val dynamicActions = remember(actionArrangement) {
        actionArrangement.dynamicActions.ifEmpty { listOf(NoopAction) }.toMutableStateList()
    }
    val hiddenActions = remember(actionArrangement) {
        actionArrangement.hiddenActions.ifEmpty { listOf(NoopAction) }.toMutableStateList()
    }

    val evaluator by keyboardManager.activeSmartbarEvaluator.collectAsState()
    val accentColor by prefs.theme.accentColor.collectPrefAsState()
    val inputFeedbackController = LocalInputFeedbackController.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    var activeDragAction by remember { mutableStateOf<QuickAction?>(null) }
    var activeDragPosition by remember { mutableStateOf(IntOffset.Zero) }
    var activeDragSize by remember { mutableStateOf(IntSize.Zero) }
    // How far the tile is off the grid: 0 lying in its place, 1 in the hand.
    val lift = remember { Animatable(0f) }
    // From the finger to the middle of the tile at the moment it was picked up, so that the tile comes to
    // the finger instead of jumping under it.
    var grabOffset by remember { mutableStateOf(IntOffset.Zero) }
    // The tile gliding into its place after the finger has let go of it.
    var settling by remember { mutableStateOf<Job?>(null) }

    fun findItemForOffsetOrClosestInRow(offset: IntOffset): LazyGridItemInfo? {
        var closestItemInRow: LazyGridItemInfo? = null
        // Using manual for loop with indices instead of firstOrNull() because this method gets
        // called a lot and firstOrNull allocates an iterator for each call
        for (index in gridState.layoutInfo.visibleItemsInfo.indices) {
            val item = gridState.layoutInfo.visibleItemsInfo[index]
            if (offset.y in item.offset.y..(item.offset.y + item.size.height)) {
                if (offset.x in item.offset.x..(item.offset.x + item.size.width)) {
                    return item
                }
                closestItemInRow = item
            }
        }
        return closestItemInRow
    }

    fun indexOfStickyAction(item: LazyGridItemInfo): Int {
        val i = item.index
        return if (i == 1) 0 else ItemNotFound
    }

    fun indexOfDynamicAction(item: LazyGridItemInfo): Int {
        val i = item.index
        val base = 3
        return if (i >= base && i < (dynamicActions.size + base)) i - base else ItemNotFound
    }

    fun indexOfHiddenAction(item: LazyGridItemInfo): Int {
        val i = item.index
        val base = dynamicActions.size + 4
        return if (i >= base && i < (hiddenActions.size + base)) i - base else ItemNotFound
    }

    fun keyOf(action: QuickAction): Any? {
        return if (action.keyData().code == KeyCode.NOOP) {
            null
        } else {
            action.hashCode()
        }
    }

    fun removeAllMarkers() {
        if (stickyAction == DragMarkerAction) {
            stickyAction = NoopAction
        }
        dynamicActions.remove(DragMarkerAction)
        if (dynamicActions.isEmpty()) {
            dynamicActions.add(NoopAction)
        }
        hiddenActions.remove(DragMarkerAction)
        if (hiddenActions.isEmpty()) {
            hiddenActions.add(NoopAction)
        }
    }

    fun completeDragGestureAndCleanUp() {
        val action = activeDragAction
        if (action != null) {
            if (stickyAction == DragMarkerAction) {
                stickyAction = action
            } else {
                val i = dynamicActions.indexOf(DragMarkerAction)
                if (i >= 0) {
                    dynamicActions[i] = action
                } else {
                    val j = hiddenActions.indexOf(DragMarkerAction)
                    if (j >= 0) {
                        hiddenActions[j] = action
                    }
                }
            }
        }
        activeDragAction = null
        activeDragPosition = IntOffset.Zero
        activeDragSize = IntSize.Zero
    }

    /** The finger is off: the tile glides from there into the slot that is waiting for it. */
    fun settleDragGesture() {
        if (activeDragAction == null) return
        val slot = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == keyOf(DragMarkerAction) }
        if (slot == null) {
            completeDragGestureAndCleanUp()
            return
        }
        val target = slot.offset + slot.size.center
        val from = activeDragPosition + grabOffset.times(1f - lift.value)
        grabOffset = IntOffset.Zero
        activeDragPosition = from
        settling = scope.launch {
            launch { lift.animateTo(0f, tween(SettleMs)) }
            animate(0f, 1f, animationSpec = tween(SettleMs, easing = FastOutSlowInEasing)) { progress, _ ->
                activeDragPosition = lerp(from, target, progress)
            }
            completeDragGestureAndCleanUp()
            settling = null
        }
    }

    fun beginDragGesture(pos: IntOffset) {
        // Picked up the next one while the last was still on its way down.
        settling?.cancel()
        settling = null
        completeDragGestureAndCleanUp()
        val item = findItemForOffsetOrClosestInRow(pos) ?: return
        val stickyActionIndex = indexOfStickyAction(item)
        val dynamicActionIndex = indexOfDynamicAction(item)
        val hiddenActionIndex = indexOfHiddenAction(item)
        if (stickyActionIndex != ItemNotFound && stickyAction != NoopAction) {
            activeDragAction = stickyAction
            stickyAction = DragMarkerAction
        } else if (dynamicActionIndex != ItemNotFound && dynamicActions[dynamicActionIndex] != NoopAction) {
            activeDragAction = dynamicActions[dynamicActionIndex]
            dynamicActions[dynamicActionIndex] = DragMarkerAction
        } else if (hiddenActionIndex != ItemNotFound && hiddenActions[hiddenActionIndex] != NoopAction) {
            activeDragAction = hiddenActions[hiddenActionIndex]
            hiddenActions[hiddenActionIndex] = DragMarkerAction
        } else {
            return
        }
        activeDragPosition = pos
        activeDragSize = item.size
        grabOffset = item.offset + item.size.center - pos
        inputFeedbackController.keyLongPress(TextKeyData.UNSPECIFIED)
        scope.launch {
            lift.snapTo(0f)
            lift.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun handleDragGestureChange(posChange: IntOffset) {
        if (activeDragAction == null || settling != null) return
        val pos = activeDragPosition + posChange
        activeDragPosition = pos
        val item = findItemForOffsetOrClosestInRow(pos) ?: return
        val stickyActionIndex = indexOfStickyAction(item)
        val dynamicActionIndex = indexOfDynamicAction(item)
        val hiddenActionIndex = indexOfHiddenAction(item)
        if (stickyActionIndex != ItemNotFound && stickyAction != DragMarkerAction) {
            if (stickyAction != NoopAction) {
                dynamicActions.add(0, stickyAction)
            }
            removeAllMarkers()
            stickyAction = DragMarkerAction
        } else if (dynamicActionIndex != ItemNotFound && dynamicActions[dynamicActionIndex] != DragMarkerAction) {
            if (dynamicActions[dynamicActionIndex] == NoopAction) {
                removeAllMarkers()
                dynamicActions[dynamicActionIndex] = DragMarkerAction
            } else {
                removeAllMarkers()
                dynamicActions.add(dynamicActionIndex, DragMarkerAction)
            }
        } else if (hiddenActionIndex != ItemNotFound && hiddenActions[hiddenActionIndex] != DragMarkerAction) {
            if (hiddenActions[hiddenActionIndex] == NoopAction) {
                removeAllMarkers()
                hiddenActions[hiddenActionIndex] = DragMarkerAction
            } else {
                removeAllMarkers()
                hiddenActions.add(hiddenActionIndex, DragMarkerAction)
            }
        }
    }

    // Held at the upper or lower edge, the tile takes the list along: the hidden actions start below the
    // fold, and a tile could not be carried there at all.
    LaunchedEffect(activeDragAction != null) {
        while (activeDragAction != null) {
            withFrameNanos { }
            val height = gridState.layoutInfo.viewportSize.height
            val edge = activeDragSize.height * 0.6f
            if (settling != null || height <= 0 || edge <= 0f) continue
            val y = activeDragPosition.y
            val pull = when {
                y < edge -> -(1f - y / edge)
                y > height - edge -> 1f - (height - y) / edge
                else -> 0f
            }.coerceIn(-1f, 1f)
            if (pull != 0f && gridState.scrollBy(pull * edge * EdgeScrollPerFrame) != 0f) {
                handleDragGestureChange(IntOffset.Zero)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            completeDragGestureAndCleanUp()
            val newActionArrangement = QuickActionArrangement(
                if (stickyAction != NoopAction && stickyAction != DragMarkerAction) stickyAction else null,
                dynamicActions.filter { it != NoopAction && it != DragMarkerAction },
                hiddenActions.filter { it != NoopAction && it != DragMarkerAction },
            )
            runBlocking {
                prefs.smartbar.actionArrangement.set(newActionArrangement)
            }
            if (keyboardManager.activeState.isActionsEditorVisible) {
                keyboardManager.activeState.isActionsEditorVisible = false
            }
        }
    }

    SnyggColumn(FlorisImeUi.SmartbarActionsEditor.elementName, modifier = Modifier.safeDrawingPadding()) {
        SnyggRow(
            elementName = FlorisImeUi.SmartbarActionsEditorHeader.elementName,
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Extra box wrapper is needed to enforce size constraint but still allow for Snygg margin to be used
            Box(modifier = Modifier.size(48.dp)) {
                SnyggIconButton(
                    elementName = FlorisImeUi.SmartbarActionsEditorHeaderButton.elementName,
                    modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                    onClick = {
                        keyboardManager.activeState.isActionsEditorVisible = false
                    },
                ) {
                    SnyggIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    )
                }
            }
            SnyggText(
                modifier = Modifier.weight(1f),
                text = stringRes(R.string.quick_actions_editor__header),
            )
            Spacer(Modifier.size(48.dp))
        }

        SnyggBox(FlorisImeUi.SmartbarActionsEditorTileGrid.elementName) {
            // As many tiles next to each other and as high as in the menu they are sorted for.
            val tileHeight = overflowTileNeededHeight()

            @Composable
            fun Tile(action: QuickAction, modifier: Modifier) {
                if (action == NoopAction || action == DragMarkerAction) {
                    EmptySlot(
                        name = action.computeDisplayName(evaluator),
                        color = if (action == DragMarkerAction) accentColor else null,
                        modifier = modifier.height(tileHeight),
                    )
                } else {
                    QuickActionButton(
                        modifier = modifier.height(tileHeight),
                        action = action,
                        evaluator = evaluator,
                        type = QuickActionBarType.EDITOR_TILE,
                    )
                }
            }

            // Only the move is animated: a slot that faded in or out would show through the tile above it.
            @Composable
            fun LazyGridItemScope.SlidingTile(action: QuickAction) {
                Tile(action, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
            }

            BoxWithConstraints {
                LazyVerticalGrid(
                    modifier = Modifier
                        .panelScrollbar(gridState, accentColor)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { beginDragGesture(it.toIntOffset()) },
                                onDrag = { _, it -> handleDragGestureChange(it.toIntOffset()) },
                                onDragEnd = { settleDragGesture() },
                                onDragCancel = { settleDragGesture() },
                            )
                        },
                    columns = GridCells.Fixed(overflowColumns(maxWidth)),
                    state = gridState,
                    // A quick pull after the long press is a scroll to the list as well, and the list asks first:
                    // the tile fell back and the list moved instead. At the edges it is scrolled from above.
                    userScrollEnabled = activeDragAction == null,
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val n = if (stickyAction != NoopAction) 1 else 0
                        Subheader(
                            text = stringRes(R.string.quick_actions_editor__subheader_sticky_action, "n" to n),
                        )
                    }
                    item(key = keyOf(stickyAction)) {
                        SlidingTile(stickyAction)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val n = dynamicActions.count { it != NoopAction }
                        Subheader(
                            text = stringRes(R.string.quick_actions_editor__subheader_dynamic_actions, "n" to n),
                        )
                    }
                    itemsIndexed(dynamicActions, key = { i, a -> keyOf(a) ?: i }) { _, action ->
                        SlidingTile(action)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val n = hiddenActions.count { it != NoopAction }
                        Subheader(
                            text = stringRes(R.string.quick_actions_editor__subheader_hidden_actions, "n" to n),
                        )
                    }
                    itemsIndexed(hiddenActions, key = { i, a -> keyOf(a) ?: i }) { _, action ->
                        SlidingTile(action)
                    }
                }
                activeDragAction?.let { action ->
                    val size = with(LocalDensity.current) { activeDragSize.toSize().toDpSize() }
                    // The tiles of a glass theme let the ground shine through, and here that is other tiles.
                    val ground = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionsEditor.elementName)
                        .background(Color.DarkGray)
                        .copy(alpha = 1f)
                    Box(
                        modifier = Modifier
                            .align(AbsoluteAlignment.TopLeft)
                            .size(size)
                            .absoluteOffset {
                                activeDragPosition + grabOffset.times(1f - lift.value) - activeDragSize.center
                            }
                            .graphicsLayer {
                                scaleX = 1f + LiftedTileGrowth * lift.value
                                scaleY = scaleX
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(TileMargin)
                                .graphicsLayer {
                                    shape = TileShape
                                    shadowElevation = 10.dp.toPx() * lift.value.coerceAtLeast(0f)
                                }
                                .background(ground, TileShape),
                        )
                        Tile(action, Modifier)
                        // In a dark theme the shadow alone does not lift it off its neighbours.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(TileMargin)
                                .graphicsLayer { alpha = lift.value.coerceIn(0f, 1f) }
                                .border(1.5.dp, accentColor, TileShape),
                        )
                    }
                }
            }
        }
    }
}

/** What the bundled themes put around a tile, and the shape they give it. */
private val TileMargin = 4.dp
private val TileShape = RoundedCornerShape(percent = 20)

private const val LiftedTileGrowth = 0.12f

/** How long a tile takes from the finger into its place. */
private const val SettleMs = 180

/** The share of the edge zone the list moves by in one frame while a tile is held right at the edge. */
private const val EdgeScrollPerFrame = 0.22f

/** A place without a tile: dashed, in the accent colour where the one in the hand would go. */
@Composable
private fun EmptySlot(name: String, color: Color?, modifier: Modifier = Modifier) {
    val outline = color ?: rememberSnyggThemeQuery(
        elementName = FlorisImeUi.SmartbarActionsEditorTile.elementName,
        attributes = mapOf(FlorisImeUi.Attr.Code to KeyCode.NOOP),
    ).foreground(Color.Gray)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = name }
            .padding(TileMargin)
            .drawBehind {
                val line = 1.5.dp.toPx()
                val corner = CornerRadius(size.minDimension * 0.2f)
                if (color != null) drawRoundRect(color, cornerRadius = corner, alpha = 0.14f)
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(line / 2f, line / 2f),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = corner,
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            },
    )
}

@Composable
private fun Subheader(
    text: String,
    modifier: Modifier = Modifier,
) {
    SnyggText(
        elementName = FlorisImeUi.SmartbarActionsEditorSubheader.elementName,
        modifier = modifier.fillMaxWidth(),
        text = text,
    )
}
