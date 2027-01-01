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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes

/** One look to choose, with what the list used to say about it. */
internal class LookTile<T>(val value: T, val label: String, val description: String)

/**
 * A list preference for things one has to see: every choice is a tile in which it moves as it will later on.
 * What it does in words is only there for the chosen one, under the tiles.
 *
 * @param rows the tiles row by row. Those of one row share its width.
 */
@Composable
internal fun <T : Any> TilePickerPreference(
    pref: PreferenceData<T>,
    icon: ImageVector,
    title: String,
    rows: List<List<LookTile<T>>>,
    stageHeight: Dp,
    modifier: Modifier = Modifier,
    preview: @Composable BoxScope.(T) -> Unit,
) {
    val current by pref.collectAsState()
    val scope = rememberCoroutineScope()
    var isOpen by remember { mutableStateOf(false) }
    Preference(
        icon = icon,
        modifier = modifier,
        title = title,
        summary = rows.flatten().firstOrNull { it.value == current }?.label,
        onClick = { isOpen = true },
    )
    if (!isOpen) return

    var chosen by remember { mutableStateOf(current) }
    JetPrefAlertDialog(
        title = title,
        // Higher than a list may get, where the screen has the room: these are to be seen all at once.
        scrollModifier = florisDialogScroll(maxHeight = (LocalConfiguration.current.screenHeightDp * 0.64f).dp),
        confirmLabel = stringRes(R.string.action__ok),
        onConfirm = {
            scope.launch { pref.set(chosen) }
            isOpen = false
        },
        dismissLabel = stringRes(R.string.action__cancel),
        onDismiss = { isOpen = false },
        neutralLabel = stringRes(R.string.action__default),
        onNeutral = {
            scope.launch { pref.reset() }
            isOpen = false
        },
    ) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (row in rows) {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (tile in row) {
                        LookTileBox(
                            label = tile.label,
                            isChosen = tile.value == chosen,
                            stageHeight = stageHeight,
                            onClick = { chosen = tile.value },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            preview(tile.value)
                        }
                    }
                }
            }
            // All of them lie there and one is seen: the longest keeps the room, and the dialog stays where it is.
            Box {
                for (tile in rows.flatten()) {
                    val isChosen = tile.value == chosen
                    val there by animateFloatAsState(if (isChosen) 1f else 0f, label = "lookDescription")
                    Text(
                        text = tile.description,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp)
                            .graphicsLayer { alpha = there }
                            .then(if (isChosen) Modifier else Modifier.clearAndSetSemantics { }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LookTileBox(
    label: String,
    isChosen: Boolean,
    stageHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = isChosen,
        onClick = onClick,
        modifier = modifier.semantics { role = Role.RadioButton },
        shape = RoundedCornerShape(16.dp),
        color = if (isChosen) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (isChosen) colors.onSecondaryContainer else colors.onSurface,
        border = BorderStroke(2.dp, if (isChosen) colors.primary else colors.surfaceContainerLow),
    ) {
        Box {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(stageHeight).clipToBounds(),
                    contentAlignment = Alignment.Center,
                    content = content,
                )
                Text(
                    text = label,
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        lineBreak = LineBreak.Heading,
                        hyphens = Hyphens.Auto,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
            if (isChosen) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),
                    tint = colors.primary,
                )
            }
        }
    }
}
