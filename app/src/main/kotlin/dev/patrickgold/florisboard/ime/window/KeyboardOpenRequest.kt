/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.window

/**
 * Something a row in the settings wants the keyboard to open with, such as the size handles or the
 * actions editor. The row focuses the settings' preview field, so the keyboard is usually not up yet: the
 * request waits for the window to be shown, and lapses after a few seconds so that it cannot surface later
 * in some other app's field.
 */
class KeyboardOpenRequest(private val now: () -> Long = System::nanoTime) {
    @Volatile
    private var madeAt: Long? = null

    fun make() {
        madeAt = now()
    }

    /** Whether there is a request that still counts. Asking uses it up. */
    fun take(): Boolean {
        val at = madeAt ?: return false
        madeAt = null
        return now() - at < TTL_NANOS
    }

    companion object {
        internal const val TTL_NANOS = 3_000_000_000L
    }
}
