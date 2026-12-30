/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package net.devemperor.dictate.wear.audio

import android.content.Context
import android.widget.Toast
import net.devemperor.dictate.wear.R
import net.devemperor.dictate.wear.ime.WearHaptics

/**
 * Says that a recording ended because its screen or keyboard was left (#363).
 *
 * It used to end without a word. Someone lowering the wrist could believe the watch still listened, and
 * Play's review took it for a recording that runs on without an ongoing activity on the watch face.
 */
fun announceRecordingStopped(context: Context) {
    WearHaptics.short(context)
    Toast.makeText(context.applicationContext, R.string.wear_recording_stopped, Toast.LENGTH_SHORT).show()
}
