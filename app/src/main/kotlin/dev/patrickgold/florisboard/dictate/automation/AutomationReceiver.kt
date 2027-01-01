/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.automation

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.widget.Toast
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.appContext
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.overlay.BubbleApps
import dev.patrickgold.florisboard.dictate.overlay.DictateAccessibilityService
import dev.patrickgold.florisboard.dictate.recognition.RecognitionBridge
import dev.patrickgold.florisboard.lib.devtools.flogDebug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.florisboard.lib.android.systemService

/**
 * Takes the commands of Key Mapper, Tasker and the like (issue #540): an [AutomationCommand] as the action and the
 * key of an [AutomationApps] entry as an extra.
 *
 * A broadcast rather than an activity, because an activity would come to the front and take the focus out of the
 * very field the dictation is for. Open to every app on the phone, so the key is asked before anything else, and a
 * wrong one gets no answer at all: a message would be one that any app could put on the screen.
 *
 * It presses the buttons that exist and records nothing itself. Everything a tap brings along (the prompts, the
 * history, what happens in a password field) is therefore the same here.
 */
class AutomationReceiver : BroadcastReceiver() {
    private val prefs by FlorisPreferenceStore

    override fun onReceive(context: Context, intent: Intent) {
        val command = AutomationCommand.of(intent.action) ?: return
        // Someone else's extras: a parcel that cannot be read is a command without a key.
        val key = runCatching { intent.getStringExtra(AutomationCommand.EXTRA_KEY) }.getOrNull()
        val app by context.appContext()
        val pending = goAsync()
        scope.launch {
            try {
                // The command may be what starts the process. The keys are not loaded then, and refusing for that
                // would make the first press after a while do nothing.
                withTimeoutOrNull(PREFS_TIMEOUT_MS) { app.preferenceStoreLoaded.first { it } } ?: return@launch
                if (!prefs.dictate.automationApps.get().accepts(key)) {
                    flogDebug { "automation command $command without a valid key" }
                    return@launch
                }
                run(app, command)
            } finally {
                pending.finish()
            }
        }
    }

    private fun run(context: Context, command: AutomationCommand) {
        val bubble = DictateAccessibilityService.bubble()
        val dictation = DictateController.dictationForAutomation().let {
            // Between the command and the recorder the button is brought up first, see DictateBubbleController.press.
            if (it == AutomationRoute.Dictation.NONE && bubble?.isAboutToStart == true) {
                AutomationRoute.Dictation.STARTING
            } else {
                it
            }
        }
        val step = AutomationRoute.of(
            command = command,
            dictation = dictation,
            voiceInput = RecognitionBridge.active.value,
            keyboardShown = FlorisImeService.isShown(),
            buttonReady = bubble != null && prefs.dictate.floatingButtonEnabled.get(),
            allowedInApp = BubbleApps.allows(
                scope = prefs.dictate.floatingButtonAppScope.get(),
                selected = prefs.dictate.floatingButtonApps.get().toSet(),
                pkg = DictateAccessibilityService.foregroundPackage.value,
            ),
            awake = context.systemService(PowerManager::class).isInteractive &&
                !context.systemService(KeyguardManager::class).isKeyguardLocked,
            justStopped = DictateController.hasJustStoppedItself(),
        )
        flogDebug { "automation command $command while $dictation: $step" }
        when (step) {
            AutomationRoute.Step.KEYBOARD -> DictateController.onMicClick(context)
            AutomationRoute.Step.BUTTON -> bubble?.press(alwaysRecord = command == AutomationCommand.START)
            AutomationRoute.Step.STOP -> if (bubble?.giveUpStart() != true) DictateController.stopFromAutomation(context)
            AutomationRoute.Step.CANCEL -> if (bubble?.giveUpStart() != true) DictateController.cancelFromAutomation(context)
            AutomationRoute.Step.BUTTON_OFF -> say(context, R.string.dictate__automation_button_off)
            AutomationRoute.Step.APP_EXCLUDED -> say(context, R.string.dictate__automation_app_excluded)
            AutomationRoute.Step.NOTHING -> Unit
        }
    }

    private fun say(context: Context, message: Int) =
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    private companion object {
        /** A receiver has ten seconds before Android counts it as hanging. */
        const val PREFS_TIMEOUT_MS = 5_000L

        /** Outlives the receiver, which Android drops as soon as [onReceive] returns. */
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    }
}
