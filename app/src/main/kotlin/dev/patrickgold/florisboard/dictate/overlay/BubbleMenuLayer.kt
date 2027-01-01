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

package dev.patrickgold.florisboard.dictate.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

/**
 * The floating button's hold menu: a card that stretches out of the button and goes back into it.
 *
 * The button is under the finger that opens the menu, so that is where the menu belongs. It used to come up in the
 * middle of the screen, which is a long way from there on a tall phone and said nothing about where it came from.
 *
 * Nothing is scaled, which would squash the writing on the way. The card has its size from the start and lies on a
 * pane as large as the window; what moves is the outline the pane is cut to, from the button's circle to the card.
 *
 * @param rows the children of this come in one after the other.
 * @param button where the button is on the screen, as far as it can be seen.
 * @param space where on the screen the card may be.
 */
@SuppressLint("ViewConstructor")
internal class BubbleMenuLayer(
    context: Context,
    private val card: View,
    private val rows: ViewGroup,
    private val button: Rect,
    private val buttonColor: Int,
    private val cardColor: Int,
    private val cardRadius: Float,
    private val space: Rect,
    private val onRight: Boolean,
) : FrameLayout(context) {
    private val ground = ColorDrawable(buttonColor)
    private val from = Rect()
    private val to = Rect()
    private val cut = Rect()
    private var radius = 0f
    private var open = 0f
    private var animator: ValueAnimator? = null
    private var isPlaced = false

    private val pane = FrameLayout(context).apply {
        background = ground
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(cut, radius)
        }
        clipToOutline = true
    }

    init {
        pane.addView(card, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(pane, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        show(0f)
    }

    fun setShadow(elevation: Float) {
        pane.elevation = elevation
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val here = IntArray(2).also { getLocationOnScreen(it) }
        from.set(button)
        from.offset(-here[0], -here[1])
        // It shares the outer edge with the button, reaches inwards from there and has the button halfway up.
        val wide = card.measuredWidth
        val high = card.measuredHeight
        val x = cardStart(
            if (onRight) from.right - wide else from.left, wide,
            near = space.left - here[0], far = space.right - here[0], from.left, from.right,
        )
        val y = cardStart(
            from.centerY() - high / 2, high,
            near = space.top - here[1], far = space.bottom - here[1], from.top, from.bottom,
        )
        to.set(x, y, x + wide, y + high)
        card.layout(to.left, to.top, to.right, to.bottom)
        show(open)
        if (!isPlaced) {
            isPlaced = true
            run(1f, OPEN_MS) {}
        }
    }

    /** Goes back into the button, and then calls [onEnd]. */
    fun close(onEnd: () -> Unit) = run(0f, CLOSE_MS, onEnd)

    private fun run(target: Float, duration: Long, onEnd: () -> Unit) {
        animator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled() || !isPlaced) {
            show(target)
            onEnd()
            return
        }
        animator = ValueAnimator.ofFloat(open, target).apply {
            this.duration = duration
            interpolator = if (target > open) OPENING else CLOSING
            addUpdateListener { show(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) onEnd()
                }
            })
            start()
        }
    }

    private fun show(share: Float) {
        open = share
        cut.set(
            between(from.left, to.left, share), between(from.top, to.top, share),
            between(from.right, to.right, share), between(from.bottom, to.bottom, share),
        )
        radius = from.height() / 2f + (cardRadius - from.height() / 2f) * share
        ground.color = ColorUtils.blendARGB(buttonColor, cardColor, (share / 0.35f).coerceIn(0f, 1f))
        // Over the button it comes and goes softly, so that a design that is no plain disc does not jump to one.
        pane.alpha = (share / 0.12f).coerceIn(0f, 1f)
        pane.invalidateOutline()
        val slide = (if (onRight) 1f else -1f) * cardRadius
        for (i in 0 until rows.childCount) {
            val late = 0.25f + 0.045f * i.coerceAtMost(8)
            val there = ((share - late) / 0.35f).coerceIn(0f, 1f)
            rows.getChildAt(i).apply {
                alpha = there
                translationX = slide * (1f - there)
            }
        }
    }

    private fun between(a: Int, b: Int, share: Float): Int = (a + (b - a) * share).roundToInt()

    companion object {
        private const val OPEN_MS = 340L
        private const val CLOSE_MS = 190L
        private val OPENING = PathInterpolator(0.16f, 0.9f, 0.22f, 1f)
        private val CLOSING = PathInterpolator(0.4f, 0f, 0.7f, 0.4f)
    }
}

/**
 * Where a card of [size] starts in one direction, if it would like to start at [wish]: between [near] and [far],
 * but never so that the button, which goes from [buttonStart] to [buttonEnd], would show beside it. One that is
 * larger than the space starts at the near end.
 */
internal fun cardStart(wish: Int, size: Int, near: Int, far: Int, buttonStart: Int, buttonEnd: Int): Int =
    wish.coerceAtMost(maxOf(far, buttonEnd) - size).coerceAtLeast(minOf(near, buttonStart))
