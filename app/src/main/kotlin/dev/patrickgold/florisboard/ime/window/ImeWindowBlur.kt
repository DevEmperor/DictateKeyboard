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

package dev.patrickgold.florisboard.ime.window

import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery
import java.util.function.Consumer

/**
 * Asks the platform to blur the app behind the keyboard, as far as the active theme's
 * `window { background-blur }` asks for it (issue #378).
 *
 * Like [ImeSystemUi] this takes up no space — it only reaches out to the real window the IME dialog is
 * built on. The radius lives in the stylesheet rather than in a preference so a theme carries its own
 * design: a translucent theme can ask for a blur, an opaque one has no use for it, and the rule is
 * window-mode aware like every other window rule (`window[windowmode=`floating`]`).
 *
 * Whether there *is* a blur goes to [ImeWindowController.isBackdropBlurred]: what is a good pane over a blurred
 * app is too thin for the keys over a sharp one, and [ImeWindowGlow] makes up for it.
 *
 * Several things can say no, and they have to be followed live rather than read once:
 *  - the platform API is Android 12,
 *  - [WindowManager.isCrossWindowBlurEnabled] is false in battery saver, while some system UI is up, and
 *    on devices whose maker left the blur out. From Android 17 QPR2 on every device has it,
 *  - the window has to be translucent (`android:windowIsTranslucent`), which is set on `FlorisImeTheme`,
 *  - and the blur has to be confined to the keyboard, see [KeyboardBlurRegion].
 */
@Composable
fun ImeWindowBlur() {
    if (!AndroidVersion.ATLEAST_API31_S) return
    ImeWindowBlurApi31()
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun ImeWindowBlurApi31() {
    val view = LocalView.current
    val density = LocalDensity.current
    val windowController = LocalWindowController.current

    val windowConfig by windowController.activeWindowConfig.collectAsState()
    val attributes = remember(windowConfig.mode) {
        mapOf(FlorisImeUi.Attr.WindowMode to windowConfig.mode.toString())
    }
    val style = rememberSnyggThemeQuery(FlorisImeUi.Window.elementName, attributes)
    val radiusPx = with(density) { style.backgroundBlur().roundToPx() }
    val shape = style.shape()

    val windowManager = remember(view) { view.context.getSystemService(WindowManager::class.java) }
    var isBlurAllowed by remember { mutableStateOf(windowManager.isCrossWindowBlurEnabled) }
    DisposableEffect(windowManager) {
        val listener = Consumer<Boolean> { enabled -> isBlurAllowed = enabled }
        windowManager.addCrossWindowBlurEnabledListener(listener)
        onDispose { windowManager.removeCrossWindowBlurEnabledListener(listener) }
    }

    DisposableEffect(view, radiusPx, isBlurAllowed, shape, density) {
        val window = view.context.findWindow()
        if (window == null || radiusPx <= 0 || !isBlurAllowed) return@DisposableEffect onDispose { }
        val region = KeyboardBlurRegion(window, view, windowController, radiusPx, shape, density)
        view.viewTreeObserver.addOnPreDrawListener(region)
        view.invalidate()
        onDispose {
            view.viewTreeObserver.removeOnPreDrawListener(region)
            region.clear()
        }
    }
}

/**
 * Keeps the platform's background blur on the keyboard instead of on the whole window.
 *
 * [Window.setBackgroundBlurRadius] blurs behind the *window*, and ours spans nearly the whole display: floating
 * mode needs a full-size canvas, and `onComputeInsets` only narrows where touches go. A window as small as the
 * keyboard was tried and given up (issue #378), because every mode and every panel would then have to agree
 * with it about the height.
 *
 * It is not needed. The decor view puts the blur into a [LayerDrawable], below the background the window was
 * given, and blurs exactly the bounds of that layer. The layer drawable is the callback of our own background,
 * and moving one of its layers is public API. So the window gets an invisible background of ours, and through it
 * the blur below is moved to where the keyboard is. Its rounded corners come from the outline of that background.
 *
 * This leans on how the decor view is built. Should a maker or a later Android build it differently, the layers
 * are not where they are expected: then the blur is taken back at once instead of covering the app, and the
 * theme shows the ground it paints by itself.
 *
 * All of it happens right before a frame is drawn, so the blur moves in the same frame as the keyboard does.
 */
@RequiresApi(Build.VERSION_CODES.S)
private class KeyboardBlurRegion(
    private val window: Window,
    private val view: View,
    private val windowController: ImeWindowController,
    private val radiusPx: Int,
    private val shape: Shape,
    private val density: Density,
) : ViewTreeObserver.OnPreDrawListener {
    private var background = invisibleBackground()
    private var layers: LayerDrawable? = null
    private val bounds = Rect()
    private var decorWidth = 0
    private var decorHeight = 0
    private var hasAsked = false
    private var framesWaited = 0
    private var hasGivenUp = false

    override fun onPreDraw(): Boolean {
        if (!hasGivenUp) update()
        return true
    }

    private fun update() {
        val keyboard = keyboardBounds() ?: return
        val decor = window.decorView
        if (!hasAsked) {
            hasAsked = true
            window.setBackgroundDrawable(background)
            window.setBackgroundBlurRadius(radiusPx)
        }
        if (background.callback == null) {
            // Putting the layers in place of the plain background cuts the one it takes over loose, although it
            // is among the layers. A new one is set into layers that are there already, and stays connected.
            background = invisibleBackground()
            window.setBackgroundDrawable(background)
        }
        val found = background.callback as? LayerDrawable
        if (found == null) {
            // The decor view builds its layers in a message of its own, so they are there a frame or two later.
            if (++framesWaited > FramesToWait) giveUp()
            return
        }
        if (found === layers && keyboard == bounds && decor.width == decorWidth && decor.height == decorHeight) return
        if (found.numberOfLayers != 2 || found.getDrawable(1) !== background) {
            giveUp()
            return
        }
        background.cornerRadius = cornerRadiusOf(keyboard)
        found.setLayerInset(
            0, keyboard.left, keyboard.top, decor.width - keyboard.right, decor.height - keyboard.bottom,
        )
        // The insets only count from the next time the layers are laid out, which is when the window changes.
        found.getDrawable(0).bounds = keyboard
        decor.invalidate()
        layers = found
        bounds.set(keyboard)
        decorWidth = decor.width
        decorHeight = decor.height
        framesWaited = 0
        windowController.updateBackdropBlurred(true)
    }

    private fun giveUp() {
        hasGivenUp = true
        clear()
    }

    private fun invisibleBackground() = GradientDrawable().apply { setColor(Color.TRANSPARENT) }

    fun clear() {
        window.setBackgroundBlurRadius(0)
        layers = null
        windowController.updateBackdropBlurred(false)
    }

    /** Where the keyboard is in the window, or null as long as it has no size. */
    private fun keyboardBounds(): Rect? {
        val inRoot = windowController.activeWindowInsets.value?.boundsPx ?: return null
        if (inRoot.isEmpty || view.width == 0) return null
        val offset = IntArray(2).also { view.getLocationInWindow(it) }
        return Rect(inRoot.left, inRoot.top, inRoot.right, inRoot.bottom).apply { offset(offset[0], offset[1]) }
    }

    private fun cornerRadiusOf(keyboard: Rect): Float {
        val size = Size(keyboard.width().toFloat(), keyboard.height().toFloat())
        val outline = shape.createOutline(size, LayoutDirection.Ltr, density)
        return (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
    }

    private companion object {
        const val FramesToWait = 10
    }
}
