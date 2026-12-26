/*
 * Copyright (C) 2025 The FlorisBoard Contributors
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

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.jetpref.datastore.jetprefDataStoreOf
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.coroutines.backgroundScope
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.checkAll
import kotlinx.coroutines.flow.first

class ImeWindowControllerTest : FunSpec({
    val tolerance = 1e-3f.dp

    coroutineTestScope = true

    context("isWindowShown state") {
        test("simple onShown onHidden") {
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            val windowController = ImeWindowController(prefs, backgroundScope)

            windowController.isWindowShown.value shouldBe false
            windowController.onWindowShown() shouldBe true
            windowController.isWindowShown.value shouldBe true
            windowController.onWindowHidden() shouldBe true
            windowController.isWindowShown.value shouldBe false
        }

        test("duplicate onWindowShown is detected") {
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            val windowController = ImeWindowController(prefs, backgroundScope)

            windowController.isWindowShown.value shouldBe false
            windowController.onWindowShown() shouldBe true
            windowController.isWindowShown.value shouldBe true
            windowController.onWindowShown().shouldBe(false, "duplicate onWindowShown is detected")
            windowController.isWindowShown.value shouldBe true
        }

        test("duplicate onWindowHidden is detected") {
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            val windowController = ImeWindowController(prefs, backgroundScope)

            windowController.isWindowShown.value shouldBe false
            windowController.onWindowShown() shouldBe true
            windowController.isWindowShown.value shouldBe true
            windowController.onWindowHidden() shouldBe true
            windowController.isWindowShown.value shouldBe false
            windowController.onWindowHidden().shouldBe(false, "duplicate onWindowHidden should fail")
            windowController.isWindowShown.value shouldBe false
        }
    }

    context("for all root insets") {
        test("for all fixed window configs in prefs") {
            checkAll(
                Arb.rootInsets(),
                Arb.windowConfigFixed(),
            ) { rootInsets, windowConfig ->
                val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
                prefs.keyboard.windowConfig.set(mapOf(rootInsets.formFactor.typeGuess to windowConfig))
                val windowController = ImeWindowController(prefs, backgroundScope)
                windowController.updateRootInsets(rootInsets)

                val spec = windowController.activeWindowSpec.first { it !== ImeWindowSpec.Fallback }

                assertSoftly {
                    val shown = windowConfig.shownIn(rootInsets.boundsDp.width)
                    val constraints = ImeWindowConstraints.of(rootInsets, shown.fixedMode)
                    val spec = spec.shouldBeInstanceOf<ImeWindowSpec.Fixed>()
                    spec.props.shouldBeConstrainedTo(constraints, tolerance)
                }
            }
        }

        test("for all floating window configs in prefs") {
            checkAll(
                Arb.rootInsets(),
                Arb.windowConfigFloating(),
            ) { rootInsets, windowConfig ->
                val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
                prefs.keyboard.windowConfig.set(mapOf(rootInsets.formFactor.typeGuess to windowConfig))
                val windowController = ImeWindowController(prefs, backgroundScope)
                windowController.updateRootInsets(rootInsets)

                val spec = windowController.activeWindowSpec.first { it !== ImeWindowSpec.Fallback }

                assertSoftly {
                    val constraints = ImeWindowConstraints.of(rootInsets, windowConfig.floatingMode)
                    val spec = spec.shouldBeInstanceOf<ImeWindowSpec.Floating>()
                    spec.props.shouldBeConstrainedTo(constraints, tolerance)
                }
            }
        }
    }

    context("a split keyboard on a foldable") {
        val inside = with(Density(2.625f)) { ImeInsets.Root.of(IntRect(0, 0, 1968, 2184)) }
        val outside = with(Density(2.625f)) { ImeInsets.Root.of(IntRect(0, 0, 1080, 2520)) }
        val split = ImeWindowConfig(ImeWindowMode.FIXED, fixedMode = ImeWindowMode.Fixed.THUMBS)

        test("is put back together on the narrow screen and stays saved") {
            // What a user who split the inner screen has saved from when the two screens shared one config.
            val saved = mapOf(ImeFormFactor.Type.PHONE_PORTRAIT to split)
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            prefs.keyboard.windowConfig.set(saved)
            val windowController = ImeWindowController(prefs, backgroundScope)
            windowController.updateRootInsets(outside)

            val spec = windowController.activeWindowSpec.first { it !== ImeWindowSpec.Fallback }
            spec.shouldBeInstanceOf<ImeWindowSpec.Fixed>().fixedMode shouldBe ImeWindowMode.Fixed.NORMAL
            windowController.activeWindowConfig.value.fixedMode shouldBe ImeWindowMode.Fixed.NORMAL
            prefs.keyboard.windowConfig.get() shouldBe saved
        }

        test("stays split on the wide one") {
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            prefs.keyboard.windowConfig.set(mapOf(ImeFormFactor.Type.TABLET_PORTRAIT to split))
            val windowController = ImeWindowController(prefs, backgroundScope)
            windowController.updateRootInsets(inside)

            val spec = windowController.activeWindowSpec.first { it !== ImeWindowSpec.Fallback }
            spec.shouldBeInstanceOf<ImeWindowSpec.Fixed>().fixedMode shouldBe ImeWindowMode.Fixed.THUMBS
        }

        test("cannot be switched on where it is not shown") {
            val prefs by jetprefDataStoreOf(FlorisPreferenceModel::class)
            val windowController = ImeWindowController(prefs, backgroundScope)
            windowController.updateRootInsets(outside)
            windowController.activeWindowSpec.first { it !== ImeWindowSpec.Fallback }
            windowController.actions.toggleSplitLayout()
            windowController.activeWindowConfig.value.fixedMode shouldBe ImeWindowMode.Fixed.NORMAL
        }

        test("a window not measured yet decides nothing") {
            split.shownIn(0.dp) shouldBe split
            split.shownIn(599.dp).fixedMode shouldBe ImeWindowMode.Fixed.NORMAL
            split.shownIn(600.dp) shouldBe split
            val oneHanded = split.copy(fixedMode = ImeWindowMode.Fixed.COMPACT)
            oneHanded.shownIn(411.dp) shouldBe oneHanded
        }
    }
})
