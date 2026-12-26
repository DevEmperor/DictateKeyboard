/*
 * Copyright (C) 2025-2026 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.window

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.keyboard.SplitLayoutMinWindowWidth
import dev.patrickgold.florisboard.lib.devtools.flogError
import dev.patrickgold.jetpref.datastore.model.PreferenceSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Alias for mapping form factor guesses to window configs.
 */
typealias ImeWindowConfigByType = Map<ImeFormFactor.Type, ImeWindowConfig>

/**
 * Describes the window configuration, which is used to persist the user-preferred modes and sizes to prefs. For
 * each [ImeFormFactor.Type], a separate window config is present.
 *
 * @property mode The current window mode. Determines if the fixed or floating mode and props should be used for
 *  calculations and logic decisions.
 * @property fixedMode Describes the fixed sub-mode.
 * @property fixedProps Describes the props per fixed sub-mode. May not have a mapping for a given sub-mode, in
 *  which case the window constraints should be queried for default props.
 * @property floatingMode Describes the floating sub-mode.
 * @property floatingProps Describes the props per floating sub-mode. May not have a mapping for a given sub-mode, in
 *  which case the window constraints should be queried for default props.
 * @property subtypeProps Describes the props of the [ImeWindowMode.Fixed.NORMAL] sub-mode per subtype id. A
 *  subtype without a mapping uses the normal entry of [fixedProps], which is where the one size for every
 *  subtype was kept before (issue #418).
 */
@Serializable
data class ImeWindowConfig(
    val mode: ImeWindowMode,
    val fixedMode: ImeWindowMode.Fixed = ImeWindowMode.Fixed.NORMAL,
    val fixedProps: Map<ImeWindowMode.Fixed, ImeWindowProps.Fixed> = emptyMap(),
    val floatingMode: ImeWindowMode.Floating = ImeWindowMode.Floating.NORMAL,
    val floatingProps: Map<ImeWindowMode.Floating, ImeWindowProps.Floating> = emptyMap(),
    val subtypeProps: Map<Long, ImeWindowProps.Fixed> = emptyMap(),
) {
    /**
     * The props saved for [fixedMode] while the subtype [subtypeId] is active, or null if there are none, in
     * which case the window constraints should be queried for default props.
     *
     * Only the normal keyboard is sized per subtype (issue #418): a layout with more rows, like the Hindi
     * varnamala, makes the keyboard taller, and the user may want exactly that language smaller without
     * shrinking every other one. One-handed and split are positions as much as sizes, and a keyboard that
     * jumped sides on a language switch would be a bug, so those stay one per mode.
     */
    fun fixedPropsFor(fixedMode: ImeWindowMode.Fixed, subtypeId: Long): ImeWindowProps.Fixed? {
        return when (fixedMode) {
            ImeWindowMode.Fixed.NORMAL -> subtypeProps[subtypeId] ?: fixedProps[fixedMode]
            else -> fixedProps[fixedMode]
        }
    }

    /**
     * Returns a copy with [props] saved for [fixedMode] while the subtype [subtypeId] is active, the
     * counterpart of [fixedPropsFor].
     */
    fun withFixedProps(fixedMode: ImeWindowMode.Fixed, subtypeId: Long, props: ImeWindowProps.Fixed): ImeWindowConfig {
        return when (fixedMode) {
            ImeWindowMode.Fixed.NORMAL -> copy(subtypeProps = subtypeProps.plus(subtypeId to props))
            else -> copy(fixedProps = fixedProps.plus(fixedMode to props))
        }
    }

    /**
     * This config as a window [width] wide can show it: a split keyboard is put back together where the split
     * is not offered (issue #362, [SplitLayoutMinWindowWidth]).
     *
     * A foldable's two screens used to share one config, so whoever split the keyboard on the inner screen has
     * the split saved for the narrow one as well. It would stay there for good, because the action that takes
     * it back is greyed out at that width. Only what is shown changes, not what is saved. A width of 0 is a
     * window not measured yet and decides nothing.
     */
    fun shownIn(width: Dp): ImeWindowConfig {
        return when {
            fixedMode == ImeWindowMode.Fixed.THUMBS && width > 0.dp && width < SplitLayoutMinWindowWidth -> {
                copy(fixedMode = ImeWindowMode.Fixed.NORMAL)
            }
            else -> this
        }
    }

    /**
     * Helper for serializing [ImeWindowConfigByType] to prefs.
     */
    object ByTypeSerializer : PreferenceSerializer<ImeWindowConfigByType> {
        override fun serialize(value: ImeWindowConfigByType): String {
            return Json.encodeToString(value)
        }

        override fun deserialize(value: String): ImeWindowConfigByType {
            return try {
                Json.decodeFromString(value)
            } catch (e: Throwable) {
                flogError { "Failed to deserialize ImeWindowConfig.ByType: ${e.message}" }
                emptyMap()
            }
        }
    }

    companion object {
        /**
         * The default window config, which has empty prop mappings.
         */
        val Default = ImeWindowConfig(
            mode = ImeWindowMode.FIXED,
            fixedMode = ImeWindowMode.Fixed.NORMAL,
            floatingMode = ImeWindowMode.Floating.NORMAL,
        )
    }
}
