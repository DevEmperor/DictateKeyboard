/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import kotlinx.coroutines.delay

/** How often to look whether the field is still there. Each look is a question to the app on screen. */
private const val FIELD_CHECK_MS = 500L

/** How long a field has to be missing before it counts as gone. */
private const val FIELD_MISSING_MS = 150L

/**
 * Looks now and then whether the text field the button is on screen for is still there, and calls [onGone] when it is
 * not. Goes on until it is cancelled. For when to do this at all, see [BubbleVisibility.restsOnField].
 *
 * One look that finds nothing is not enough. An app that builds its message field anew, say after sending, has no focus
 * for a moment, and a button taken away for that would only come back with the next event, if there is one.
 */
suspend fun watchField(isThere: suspend () -> Boolean, onGone: () -> Unit) {
    while (true) {
        delay(FIELD_CHECK_MS)
        if (isThere()) continue
        delay(FIELD_MISSING_MS)
        if (!isThere()) onGone()
    }
}
