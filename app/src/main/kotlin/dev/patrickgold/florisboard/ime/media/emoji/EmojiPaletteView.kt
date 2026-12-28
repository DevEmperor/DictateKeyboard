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

package dev.patrickgold.florisboard.ime.media.emoji

import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.emoji2.text.EmojiCompat
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard.LocalPanelArrived
import dev.patrickgold.florisboard.ime.keyboard.PanelNotice
import dev.patrickgold.florisboard.ime.keyboard.PrivateSession
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.launch
import org.florisboard.lib.android.AndroidKeyguardManager
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.android.showShortToast
import org.florisboard.lib.android.systemService
import org.florisboard.lib.compose.florisScrollbar
import org.florisboard.lib.compose.onAccent
import org.florisboard.lib.compose.panelScrollbar
import org.florisboard.lib.compose.header
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery
import kotlin.math.abs
import kotlin.math.ceil
import android.text.Layout as AndroidLayout

private val EmojiCategoryValues = EmojiCategory.entries
// Tighter cells + a larger glyph so emojis look bigger with less gap between them (issue #148).
internal val EmojiBaseWidth = 38.dp
private val EmojiDefaultFontSize = 26.sp

/** With fewer recent emojis than this, about a row of them, the palette opens on the smileys. */
private const val EmojiHistoryWorthOpening = 8

private val VariantsTriangleShapeLtr = GenericShape { size, _ ->
    moveTo(x = size.width, y = 0f)
    lineTo(x = size.width, y = size.height)
    lineTo(x = 0f, y = size.height)
}

private val VariantsTriangleShapeRtl = GenericShape { size, _ ->
    moveTo(x = 0f, y = 0f)
    lineTo(x = size.width, y = size.height)
    lineTo(x = 0f, y = size.height)
}

data class EmojiMappingForView(
    val pinned: List<EmojiSet>,
    val recent: List<EmojiSet>,
    val simple: List<EmojiSet>,
)

/**
 * The palette's emojis minus those this device cannot draw, kept for as long as what decides it stays
 * the same (issue #433).
 *
 * Deciding it asks EmojiCompat, and the system font for whatever EmojiCompat does not know, about each of
 * the palette's emojis — on the main thread, while the panel is being built. The panel is taken down
 * whenever the keyboard goes back to letters, so every switch to the emojis paid for all of it again,
 * although the answer only changes with the EmojiCompat instance, the emoji data or the app's metadata
 * version. Compared by identity: the data is one instance per load, and comparing it by value would walk
 * the whole palette to save walking the whole palette.
 *
 * One category at a time, when it is first looked at: an opening shows one of them, and used to wait for all.
 */
private object DrawableEmojiCache {
    private var compat: EmojiCompat? = null
    private var data: EmojiData? = null
    private var metadataVersion = 0
    private val value = HashMap<EmojiCategory, List<EmojiSet>>()

    fun get(
        compat: EmojiCompat?,
        data: EmojiData,
        metadataVersion: Int,
        category: EmojiCategory,
        compute: (List<EmojiSet>) -> List<EmojiSet>,
    ): List<EmojiSet> {
        val all = data.byCategory[category].orEmpty()
        // The empty set the panel shows for the moment the real data takes to arrive costs nothing to
        // filter. Kept, it would push the real one out, and the cache would never hit.
        if (data === EmojiData.Fallback) return all
        if (compat !== this.compat || data !== this.data || metadataVersion != this.metadataVersion) {
            this.compat = compat
            this.data = data
            this.metadataVersion = metadataVersion
            value.clear()
        }
        return value.getOrPut(category) { compute(all) }
    }
}

@Composable
fun EmojiPaletteView(
    fullEmojiMappings: EmojiData,
    modifier: Modifier = Modifier,
) {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    val editorInstance by context.editorInstance()
    val keyboardManager by context.keyboardManager()

    val activeEditorInfo by editorInstance.activeInfoFlow.collectAsState()
    val systemFontPaint = remember(Typeface.DEFAULT) {
        Paint().apply {
            typeface = Typeface.DEFAULT
        }
    }
    val metadataVersion = activeEditorInfo.emojiCompatMetadataVersion
    val replaceAll = activeEditorInfo.emojiCompatReplaceAll
    val emojiCompatInstance by FlorisEmojiCompat.getAsFlow(replaceAll).collectAsState()
    fun drawableEmojis(category: EmojiCategory): List<EmojiSet> {
        return DrawableEmojiCache.get(emojiCompatInstance, fullEmojiMappings, metadataVersion, category) { all ->
            all.mapNotNull { emojiSet ->
                emojiSet.emojis.filter { emoji ->
                    emojiCompatInstance?.getEmojiMatch(emoji.value, metadataVersion) == EmojiCompat.EMOJI_SUPPORTED ||
                        systemFontPaint.hasGlyph(emoji.value)
                }.let { if (it.isEmpty()) null else EmojiSet(it) }
            }
        }
    }
    val androidKeyguardManager = remember { context.systemService(AndroidKeyguardManager::class) }

    val deviceLocked = androidKeyguardManager.let { it.isDeviceLocked || it.isKeyguardLocked }

    val preferredSkinTone by prefs.emoji.preferredSkinTone.collectAsState()
    val emojiHistoryEnabled by prefs.emoji.historyEnabled.collectAsState()
    val accentColor by prefs.theme.accentColor.collectAsState()

    // Opens on the history, but on the smileys while that has next to nothing to show: whoever opened the
    // emojis for the very first time was looking at two sentences on an empty panel, and after that at one
    // emoji on it.
    val startCategory = remember(emojiHistoryEnabled) {
        val history = prefs.emoji.historyData.get()
        val hasHistory = history.pinned.isNotEmpty() || history.recent.size >= EmojiHistoryWorthOpening
        if (emojiHistoryEnabled && hasHistory && !deviceLocked) {
            EmojiCategory.RECENTLY_USED
        } else {
            EmojiCategory.SMILEYS_EMOTION
        }
    }
    var activeCategory by remember(emojiHistoryEnabled) { mutableStateOf(startCategory) }
    var recentlyUsedVersion by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    @Composable
    fun GridHeader(text: String) {
        SnyggText(
            elementName = FlorisImeUi.MediaEmojiSubheader.elementName,
            text = text,
            // Indented to sit under the search pill above rather than against the panel's edge. Bare
            // text at the same x as a filled shape reads as further left than the shape does, so
            // matching the pill's edge exactly is not what looks aligned (#317).
            modifier = Modifier.padding(start = 8.dp),
        )
    }

    @Composable
    fun EmojiKeyWrapper(
        emojiSet: EmojiSet,
        isPinned: Boolean = false,
        isRecent: Boolean = false,
    ) {
        EmojiKey(
            emojiSet = emojiSet,
            emojiCompatInstance = emojiCompatInstance,
            preferredSkinTone = preferredSkinTone,
            isPinned = isPinned,
            isRecent = isRecent,
            onEmojiInput = { emoji ->
                keyboardManager.inputEventDispatcher.sendDownUp(emoji)
                scope.launch {
                    EmojiHistoryHelper.markEmojiUsed(prefs, PrivateSession.isActive(context), emoji)
                }
            },
            onHistoryAction = {
                recentlyUsedVersion++
            },
        )
    }

    fun calculatePageNumbers(): Int {
        return when {
            !emojiHistoryEnabled -> EmojiCategoryValues.size - 1
            else -> EmojiCategoryValues.size
        }
    }

    fun pageNumberToCategory(pageNumber: Int): EmojiCategory {
        return when {
            !emojiHistoryEnabled -> EmojiCategoryValues[pageNumber + 1]
            else -> EmojiCategoryValues[pageNumber]
        }
    }

    fun categoryToPageNumber(category: EmojiCategory): Int {
        return if (emojiHistoryEnabled) {
            EmojiCategoryValues.indexOf(category)
        } else {
            EmojiCategoryValues.indexOf(category) - 1
        }
    }


    /**
     * The row above the emoji grid: search first, then the categories, scrolled sideways (issue #317).
     *
     * It used to be a [PrimaryTabRow], which divides the width evenly between every category and
     * underlines the current one — so nine icons each got a ninth of the screen whether or not they
     * needed it, and there was nowhere to put anything else. A scrolling row gives each tab the space
     * an icon actually takes and leaves room at the front for the search pill, which is where a
     * keyboard user looks for search.
     *
     * The selected category is marked by a filled circle in the accent colour rather than an
     * underline — the same thing the sticker panel's tab pill says, in the same language. It is one
     * circle that rolls from category to category, drawn behind the row at wherever the row has its
     * tabs, so it stays with them while the row is scrolled.
     */
    @Composable
    fun EmojiCategoriesTabRow(
        activeCategory: EmojiCategory,
        onCategoryChange: (EmojiCategory) -> Unit,
    ) {
        val inputFeedbackController = LocalInputFeedbackController.current
        val accent by prefs.theme.accentColor.collectAsState()
        val shownCategories = remember(emojiHistoryEnabled) {
            EmojiCategoryValues.filter { it != EmojiCategory.RECENTLY_USED || emojiHistoryEnabled }
        }
        val tabRowState = rememberLazyListState()
        // Keep the current category on screen when the pager is swiped rather than tapped — otherwise
        // the row silently disagrees with the grid below it. Only when it has actually gone out of
        // view: scrolling to a tab that is already visible would shove the search pill off the front
        // the moment the panel opens. The +1 is the pill, which is the row's first item.
        LaunchedEffect(activeCategory) {
            val target = shownCategories.indexOf(activeCategory) + 1
            if (target > 0 && tabRowState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                tabRowState.animateScrollToItem(target)
            }
        }
        val marker = animateFloatAsState(
            targetValue = shownCategories.indexOf(activeCategory).toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "emojiCategoryMarker",
        )
        LazyRow(
            state = tabRowState,
            modifier = Modifier
                .fillMaxWidth()
                .height(FlorisImeSizing.smartbarHeight)
                .clipToBounds()
                .drawBehind {
                    val info = tabRowState.layoutInfo
                    // Any tab in view will do: they are all the same size, one after the other.
                    val tab = info.visibleItemsInfo.firstOrNull { it.index > 0 } ?: return@drawBehind
                    val along = info.beforeContentPadding + tab.offset + tab.size / 2f +
                        (marker.value - (tab.index - 1)) * tab.size
                    drawCircle(
                        color = accent,
                        radius = tab.size / 2f - 2.dp.toPx(),
                        center = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - along else along, center.y),
                    )
                },
            // The fixed tab row used to give each tab a ninth of the width, which left the first icon
            // looking inset. A scrolling row starts where it is told to, so the margin has to be said
            // out loud or the pill and the last category sit flush against the panel's edges.
            contentPadding = PaddingValues(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "search") {
                // A plain Row, like the sticker panel's tab pill: a Snygg element would paint its own
                // background underneath this one and a user theme could put a square behind the pill.
                Row(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x22808080))
                        .clickable {
                            inputFeedbackController.keyPress(TextKeyData.UNSPECIFIED)
                            keyboardManager.activateEmojiSearch()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SnyggIcon(
                        elementName = FlorisImeUi.MediaEmojiTab.elementName,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(FlorisImeSizing.mediaHeaderIconSize),
                        imageVector = Icons.Default.Search,
                    )
                    SnyggText(
                        elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                        text = stringRes(R.string.emoji__search__hint),
                        maxLines = 1,
                    )
                }
            }
            // The count-based form on purpose: the list-based `items` would collide with the grid's
            // import of the same name further down this file.
            items(shownCategories.size, key = { shownCategories[it].name }) { position ->
                val category = shownCategories[position]
                val selected = activeCategory == category
                SnyggIcon(
                    elementName = FlorisImeUi.MediaEmojiTab.elementName,
                    selector = if (selected) SnyggSelector.FOCUS else SnyggSelector.NONE,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .clip(CircleShape)
                        .clickable {
                            inputFeedbackController.keyPress(TextKeyData.UNSPECIFIED)
                            onCategoryChange(category)
                        }
                        .padding(6.dp)
                        // The same size every other panel header uses, rather than the button
                        // default: this is a header row now, and it was one of the rows that looked
                        // shrunken (#317).
                        .size(FlorisImeSizing.mediaHeaderIconSize),
                    imageVector = category.icon(),
                    tint = if (selected) accent.onAccent() else null,
                )
            }
        }
    }

    Column(
        modifier = modifier
    ) {
        val pagerState = rememberPagerState(
            initialPage = categoryToPageNumber(startCategory),
            pageCount = { calculatePageNumbers() }
        )

        // Back to the start when the history is switched on or off: the pages have moved by one.
        LaunchedEffect(emojiHistoryEnabled) {
            pagerState.scrollToPage(categoryToPageNumber(startCategory))
        }

        // The tab row follows the pager — once, here. It used to be collected inside every composed page,
        // so each page change set the category and re-read the history three times over (issue #394).
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { page ->
                activeCategory = pageNumberToCategory(page)
                recentlyUsedVersion++
            }
        }

        EmojiCategoriesTabRow(
            activeCategory = activeCategory,
            onCategoryChange = { category ->
                activeCategory = category
                val target = categoryToPageNumber(category)
                scope.launch {
                    // A neighbour slides in; anything further is jumped to (issue #394). Animating to a
                    // far tab scrolled through every page in between: each built its grid of emoji views
                    // for a frame or two, and each passing page moved the tab highlight, so the row at
                    // the top stuttered across the categories before landing on the one tapped.
                    if (abs(target - pagerState.currentPage) <= 1) {
                        pagerState.animateScrollToPage(target)
                    } else {
                        pagerState.scrollToPage(target)
                    }
                }
            },
        )
        // The pages to either side are made ready for a swipe once the panel stands: built along with the one
        // that is seen, they were most of what the panel came to a halt over on its way up.
        val hasArrived by LocalPanelArrived.current
        HorizontalPager(pagerState, beyondViewportPageCount = if (hasArrived) 1 else 0) { page ->
            // Every page needs its own lazyGridState in order to scroll correctly
            val lazyGridState = rememberLazyGridState()

            // A page comes back at its top, wherever it was left.
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage }.collect {
                    lazyGridState.scrollToItem(0)
                }
            }

            val category = pageNumberToCategory(page)
            val emojiMapping = if (category == EmojiCategory.RECENTLY_USED) {
                // Purposely using remember here to prevent recomposition, as this would cause rapid
                // emoji changes for the user when in recently used category.
                remember(recentlyUsedVersion) {
                    val data = prefs.emoji.historyData.get()
                    EmojiMappingForView(
                        pinned = data.pinned.map { EmojiSet(listOf(it)) },
                        recent = data.recent.map { EmojiSet(listOf(it)) },
                        simple = emptyList(),
                    )
                }
            } else {
                remember(emojiCompatInstance, fullEmojiMappings, metadataVersion, systemFontPaint) {
                    EmojiMappingForView(
                        pinned = emptyList(),
                        recent = emptyList(),
                        simple = drawableEmojis(category),
                    )
                }
            }

            val isEmojiHistoryEmpty = emojiMapping.pinned.isEmpty() && emojiMapping.recent.isEmpty()
            when (category) {
                EmojiCategory.RECENTLY_USED if deviceLocked -> PanelNotice(
                    icon = Icons.Outlined.Lock,
                    title = stringRes(R.string.emoji__history__phone_locked_message),
                )
                EmojiCategory.RECENTLY_USED if isEmojiHistoryEmpty -> PanelNotice(
                    icon = Icons.Outlined.Schedule,
                    title = stringRes(R.string.emoji__history__empty_message),
                    message = stringRes(R.string.emoji__history__usage_tip),
                )
                else -> key(emojiMapping) {
                    LazyVerticalGrid(
                        modifier = Modifier
                            .fillMaxSize()
                            .panelScrollbar(lazyGridState, accentColor),
                        columns = GridCells.Adaptive(minSize = EmojiBaseWidth),
                        state = lazyGridState,
                        // The clipboard's grid gets its breathing room from the items themselves —
                        // `clipboard-item` carries a margin. `media-emoji-key` carries none, so
                        // without this the emojis sit flush against the panel's edges (#317).
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        if (emojiMapping.pinned.isNotEmpty()) {
                            header("header_pinned") {
                                GridHeader(text = stringRes(R.string.emoji__history__pinned))
                            }
                            items(emojiMapping.pinned) { emojiSet ->
                                EmojiKeyWrapper(emojiSet, isPinned = true)
                            }
                        }
                        if (emojiMapping.recent.isNotEmpty()) {
                            header("header_recent") {
                                GridHeader(text = stringRes(R.string.emoji__history__recent))
                            }
                            items(emojiMapping.recent) { emojiSet ->
                                EmojiKeyWrapper(emojiSet, isRecent = true)
                            }
                        }
                        if (emojiMapping.simple.isNotEmpty()) {
                            items(emojiMapping.simple) { emojiSet ->
                                EmojiKeyWrapper(emojiSet)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One emoji cell. [modifier] is its shape — square, as the palette's grid wants it, unless the caller
 * sizes the cell itself (the recent-emoji row: full row height, narrower than tall). [fontSize] is the
 * glyph's; the row draws smaller glyphs than the palette (issue #394). [showPopupIndicator] draws the
 * corner mark that says a long-press has more to offer.
 */
@Composable
internal fun EmojiKey(
    emojiSet: EmojiSet,
    emojiCompatInstance: EmojiCompat?,
    preferredSkinTone: EmojiSkinTone,
    isPinned: Boolean,
    isRecent: Boolean,
    onEmojiInput: (Emoji) -> Unit,
    onHistoryAction: () -> Unit,
    modifier: Modifier = Modifier.aspectRatio(1f),
    fontSize: TextUnit = EmojiDefaultFontSize,
    showPopupIndicator: Boolean = true,
) {
    val inputFeedbackController = LocalInputFeedbackController.current
    val base = emojiSet.base(withSkinTone = preferredSkinTone)
    val variations = emojiSet.variations(withoutSkinTone = preferredSkinTone)
    var showVariantsBox by remember { mutableStateOf(false) }
    // The tapped emoji jumps. What that takes is made by the first tap: there are hundreds of these cells,
    // and all but one of them are only ever looked at.
    var taps by remember { mutableIntStateOf(0) }
    val jump = if (taps > 0) remember { Animatable(1f) } else null
    if (jump != null) {
        LaunchedEffect(taps) {
            jump.animateTo(1.35f, tween(70))
            jump.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }

    SnyggBox(FlorisImeUi.MediaEmojiKey.elementName,
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    // Fire the key-press haptic on the confirmed tap, not on the initial press:
                    // the emoji grid scrolls vertically, and emitting feedback on press-down made
                    // every emoji buzz while the user was merely scrolling the list past it.
                    onTap = {
                        inputFeedbackController.keyPress(TextKeyData.UNSPECIFIED)
                        taps++
                        onEmojiInput(base)
                    },
                    onLongPress = {
                        inputFeedbackController.keyLongPress(TextKeyData.UNSPECIFIED)
                        if (variations.isNotEmpty() || isPinned || isRecent) {
                            showVariantsBox = true
                        }
                    },
                )
            },
    ) {
        EmojiText(
            modifier = Modifier
                .align(Alignment.Center)
                .then(
                    if (jump == null) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer {
                            scaleX = jump.value
                            scaleY = jump.value
                        }
                    },
                ),
            text = base.value,
            emojiCompatInstance = emojiCompatInstance,
            fontSize = fontSize,
        )
        if (showPopupIndicator && (variations.isNotEmpty() || isPinned || isRecent)) {
            val style = rememberSnyggThemeQuery(FlorisImeUi.MediaEmojiKeyPopupExtendedIndicator.elementName)
            val shape = when (LocalLayoutDirection.current) {
                LayoutDirection.Ltr -> VariantsTriangleShapeLtr
                LayoutDirection.Rtl -> VariantsTriangleShapeRtl
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-4).dp, y = (-4).dp)
                    .size(4.dp)
                    .background(style.foreground(), shape),
            )
        }

        if (isPinned || isRecent) {
            EmojiHistoryPopup(
                emoji = base,
                visible = showVariantsBox,
                isCurrentlyPinned = isPinned,
                onHistoryAction = {
                    onHistoryAction()
                    showVariantsBox = false
                },
                onDismiss = {
                    showVariantsBox = false
                },
            )
        } else {
            EmojiVariationsPopup(
                variations = variations,
                visible = showVariantsBox,
                emojiCompatInstance = emojiCompatInstance,
                onEmojiTap = { emoji ->
                    onEmojiInput(emoji)
                    showVariantsBox = false
                },
                onDismiss = {
                    showVariantsBox = false
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmojiVariationsPopup(
    variations: List<Emoji>,
    visible: Boolean,
    emojiCompatInstance: EmojiCompat?,
    onEmojiTap: (Emoji) -> Unit,
    onDismiss: () -> Unit,
) {
    val emojiKeyHeight = FlorisImeSizing.smartbarHeight

    if (visible) {
        Popup(
            alignment = Alignment.TopCenter,
            offset = with(LocalDensity.current) {
                val y = -emojiKeyHeight * ceil(variations.size / 6f)
                IntOffset(x = 0, y = y.toPx().toInt())
            },
            onDismissRequest = onDismiss,
        ) {
            SnyggRow(
                elementName = FlorisImeUi.MediaEmojiKeyPopupBox.elementName,
                modifier = Modifier
                    .widthIn(max = EmojiBaseWidth * 6),
            ) {
                for (emoji in variations) {
                    SnyggBox(
                        elementName = FlorisImeUi.MediaEmojiKeyPopupElement.elementName,
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures { onEmojiTap(emoji) }
                            }
                            .width(EmojiBaseWidth)
                            .height(emojiKeyHeight),
                    ) {
                        EmojiText(
                            modifier = Modifier.align(Alignment.Center),
                            text = emoji.value,
                            emojiCompatInstance = emojiCompatInstance,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmojiHistoryPopup(
    emoji: Emoji,
    visible: Boolean,
    isCurrentlyPinned: Boolean,
    onHistoryAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()
    val emojiKeyHeight = FlorisImeSizing.smartbarHeight
    val context = LocalContext.current
    val pinnedUS by prefs.emoji.historyPinnedUpdateStrategy.collectAsState()
    val recentUS by prefs.emoji.historyRecentUpdateStrategy.collectAsState()
    val showMoveLeft = isCurrentlyPinned && !pinnedUS.isAutomatic || !recentUS.isAutomatic
    val showMoveRight = isCurrentlyPinned && !pinnedUS.isAutomatic || !recentUS.isAutomatic

    @Composable
    fun Action(icon: ImageVector, action: suspend () -> Unit) {
        SnyggBox(
            elementName = FlorisImeUi.MediaEmojiKeyPopupElement.elementName,
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures {
                        scope.launch {
                            action()
                            onHistoryAction()
                        }
                    }
                }
                .width(EmojiBaseWidth)
                .height(emojiKeyHeight),
        ) {
            SnyggIcon(
                modifier = Modifier.align(Alignment.Center),
                imageVector = icon,
            )
        }
    }

    val numActions = 1
    if (visible) {
        Popup(
            alignment = Alignment.TopCenter,
            offset = with(LocalDensity.current) {
                val y = -emojiKeyHeight * ceil(numActions / 6f)
                IntOffset(x = 0, y = y.toPx().toInt())
            },
            onDismissRequest = onDismiss,
        ) {
            SnyggRow(
                elementName = FlorisImeUi.MediaEmojiKeyPopupBox.elementName,
                modifier = Modifier
                    .widthIn(max = EmojiBaseWidth * 6),
            ) {
                if (isCurrentlyPinned) {
                    Action(
                        icon = Icons.Outlined.PushPin,
                        action = {
                            EmojiHistoryHelper.unpinEmoji(prefs, emoji)
                        },
                    )
                } else {
                    Action(
                        icon = Icons.Outlined.PushPin,
                        action = {
                            EmojiHistoryHelper.pinEmoji(prefs, emoji)
                        },
                    )
                }
                if (showMoveLeft) {
                    Action(
                        icon = Icons.AutoMirrored.Default.KeyboardArrowLeft,
                        action = {
                            EmojiHistoryHelper.moveEmoji(prefs, emoji, -1)
                        },
                    )
                }
                if (showMoveRight) {
                    Action(
                        icon = Icons.AutoMirrored.Default.KeyboardArrowRight,
                        action = {
                            EmojiHistoryHelper.moveEmoji(prefs, emoji, 1)
                        },
                    )
                }
                Action(
                    icon = Icons.Outlined.Delete,
                    action = {
                        EmojiHistoryHelper.removeEmoji(prefs, emoji)
                        context.showShortToast(
                            R.string.emoji__history__removal_success_message,
                            "emoji" to emoji.value,
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun EmojiText(
    text: String,
    emojiCompatInstance: EmojiCompat?,
    modifier: Modifier = Modifier,
    color: Color = Color.Black,
    fontSize: TextUnit = EmojiDefaultFontSize,
) {
    // Drawn, and not a TextView of its own as it used to be: a panel full of them took longer to put up than
    // its way in lasts. Laid out just as a TextView does it, so that every glyph stays where it was.
    val density = LocalDensity.current
    val glyph = remember(text, emojiCompatInstance, color, fontSize, density) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
            it.density = density.density
            it.textSize = with(density) { fontSize.toPx() }
            it.color = color.toArgb()
        }
        val shown = emojiCompatInstance?.process(text) ?: text
        val width = ceil(AndroidLayout.getDesiredWidth(shown, paint)).toInt()
        StaticLayout.Builder.obtain(shown, 0, shown.length, paint, width).also {
            if (AndroidVersion.ATLEAST_API28_P) it.setUseLineSpacingFromFallbacks(true)
        }.build()
    }
    Layout(
        modifier = modifier
            .semantics { this.text = AnnotatedString(text) }
            .drawBehind { drawIntoCanvas { glyph.draw(it.nativeCanvas) } },
    ) { _, constraints ->
        layout(constraints.constrainWidth(glyph.width), constraints.constrainHeight(glyph.height)) { }
    }
}
