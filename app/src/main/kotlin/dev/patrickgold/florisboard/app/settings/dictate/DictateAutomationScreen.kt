/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.dictate

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.dictate.automation.AutomationApps
import dev.patrickgold.florisboard.dictate.automation.AutomationCommand
import dev.patrickgold.florisboard.dictate.overlay.DictateAccessibilityService
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.jetpref.material.ui.JetPrefListItem
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.EmptyState
import org.florisboard.lib.compose.FlorisTonalButton
import org.florisboard.lib.compose.FlorisWarningCard
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.rippleClickable
import org.florisboard.lib.compose.stringRes

/** The app this is made for first of all, and the name of an entry nobody has named. */
private const val DEFAULT_APP_NAME = "Key Mapper"

/** What Key Mapper and Tasker call it themselves, in every language. */
private const val INTENT_TYPE = "Broadcast receiver"

/** Stands for a key: it is there to be copied, and a screenshot of this page is easily shared. */
private const val KEY_MASK = "••••••••"

/**
 * The apps that may start and stop a dictation by themselves (issue #540), such as Key Mapper and Tasker. Empty at
 * first, which is also what "off" means here: without an entry no command is obeyed.
 */
@Composable
fun DictateAutomationScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__automation_title)
    iconSpaceReserved = true

    val prefs by FlorisPreferenceStore

    content {
        val navController = LocalNavController.current
        val scope = rememberCoroutineScope()
        val apps by prefs.dictate.automationApps.collectAsState()
        val buttonEnabled by prefs.dictate.floatingButtonEnabled.collectAsState()
        val serviceRunning by DictateAccessibilityService.running.collectAsState()
        var naming by remember { mutableStateOf(false) }

        if (apps.entries.isEmpty()) {
            EmptyState(
                icon = Icons.Default.SettingsRemote,
                text = stringRes(R.string.dictate__automation_empty),
                action = {
                    FlorisTonalButton(
                        onClick = { naming = true },
                        icon = Icons.Default.Add,
                        text = stringRes(R.string.dictate__automation_add),
                    )
                },
            )
        } else {
            if (!buttonEnabled || !serviceRunning) {
                FlorisWarningCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    text = stringRes(R.string.dictate__automation_needs_button),
                    onClick = { navController.navigate(Routes.Settings.DictateFloatingButton) },
                )
            }
            for (entry in apps.entries) {
                Preference(
                    icon = Icons.Default.SettingsRemote,
                    title = entry.name,
                    onClick = { navController.navigate(Routes.Settings.DictateAutomationApp(entry.id)) },
                )
            }
            Preference(
                icon = Icons.Default.Add,
                title = stringRes(R.string.dictate__automation_add),
                onClick = { naming = true },
            )
        }

        if (naming) {
            NameDialog(
                title = stringRes(R.string.dictate__automation_add),
                name = "",
                onDismiss = { naming = false },
                onConfirm = { name ->
                    naming = false
                    val entry = AutomationApps.newEntry(name.ifBlank { DEFAULT_APP_NAME })
                    scope.launch {
                        prefs.dictate.automationApps.set(prefs.dictate.automationApps.get().with(entry))
                        navController.navigate(Routes.Settings.DictateAutomationApp(entry.id))
                    }
                },
            )
        }
    }
}

/**
 * One of those apps: what has to be entered over there, each value ready to be copied. The command is chosen here
 * only to get its action to copy. It is not stored, since the same entry can be used for all four.
 */
@Composable
fun DictateAutomationAppScreen(id: String) = FlorisScreen {
    val prefs by FlorisPreferenceStore
    val apps by prefs.dictate.automationApps.collectAsState()
    val entry = apps[id]

    title = entry?.name ?: stringRes(R.string.dictate__automation_title)
    iconSpaceReserved = true

    content {
        val context = LocalContext.current
        val navController = LocalNavController.current
        val scope = rememberCoroutineScope()
        var command by rememberSaveable { mutableStateOf(AutomationCommand.TOGGLE) }
        var renaming by remember { mutableStateOf(false) }
        var deleting by remember { mutableStateOf(false) }

        if (entry == null) {
            EmptyState(Icons.Default.SettingsRemote, stringRes(R.string.dictate__automation_empty))
            return@content
        }

        PreferenceGroup(title = stringRes(R.string.dictate__automation_group_command)) {
            for (option in AutomationCommand.entries) {
                JetPrefListItem(
                    modifier = Modifier.rippleClickable { command = option },
                    icon = { RadioButton(selected = command == option, onClick = null) },
                    text = stringRes(option.labelRes()),
                )
            }
        }

        PreferenceGroup(title = stringRes(R.string.dictate__automation_group_values)) {
            @Composable
            fun Value(@StringRes label: Int, value: String, shown: String = value) = Preference(
                title = stringRes(label),
                summary = shown,
                trailing = {
                    Icon(Icons.Default.ContentCopy, contentDescription = stringRes(R.string.dictate__legacy_action_copy))
                },
                onClick = { copyValue(context, value, secret = shown != value) },
            )
            Preference(title = stringRes(R.string.dictate__automation_value_type), summary = INTENT_TYPE)
            Value(R.string.dictate__automation_value_action, command.action)
            Value(R.string.dictate__automation_value_package, context.packageName)
            Value(R.string.dictate__automation_value_extra_name, AutomationCommand.EXTRA_KEY)
            Value(R.string.dictate__automation_value_extra_value, entry.key, shown = KEY_MASK)
            // Tasker has one field for both.
            Value(
                R.string.dictate__automation_value_extra_tasker,
                "${AutomationCommand.EXTRA_KEY}:${entry.key}",
                shown = "${AutomationCommand.EXTRA_KEY}:$KEY_MASK",
            )
        }

        PreferenceGroup(title = entry.name) {
            Preference(
                icon = Icons.Default.Edit,
                title = stringRes(R.string.dictate__automation_name),
                summary = entry.name,
                onClick = { renaming = true },
            )
            Preference(
                icon = Icons.Default.DeleteOutline,
                title = stringRes(R.string.action__delete),
                onClick = { deleting = true },
            )
        }

        if (renaming) {
            NameDialog(
                title = stringRes(R.string.dictate__automation_name),
                name = entry.name,
                onDismiss = { renaming = false },
                onConfirm = { name ->
                    renaming = false
                    val renamed = entry.copy(name = AutomationApps.cleanName(name).ifBlank { entry.name })
                    scope.launch { prefs.dictate.automationApps.set(prefs.dictate.automationApps.get().with(renamed)) }
                },
            )
        }

        if (deleting) {
            JetPrefAlertDialog(
                title = entry.name,
                confirmLabel = stringRes(R.string.action__delete),
                dismissLabel = stringRes(R.string.action__cancel),
                onConfirm = {
                    deleting = false
                    navController.navigateUp()
                    scope.launch { prefs.dictate.automationApps.set(prefs.dictate.automationApps.get().without(id)) }
                },
                onDismiss = { deleting = false },
            ) {
                Text(stringRes(R.string.dictate__automation_delete_message, "name" to entry.name))
            }
        }
    }
}

@StringRes
private fun AutomationCommand.labelRes(): Int = when (this) {
    AutomationCommand.TOGGLE -> R.string.dictate__automation_command_toggle
    AutomationCommand.START -> R.string.dictate__automation_command_start
    AutomationCommand.STOP -> R.string.dictate__automation_command_stop
    AutomationCommand.CANCEL -> R.string.dictate__automation_command_cancel
}

@Composable
private fun NameDialog(title: String, name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = title,
        confirmLabel = stringRes(R.string.action__ok),
        dismissLabel = stringRes(R.string.action__cancel),
        onConfirm = { onConfirm(text) },
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            modifier = Modifier.padding(top = 4.dp),
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            label = { Text(stringRes(R.string.dictate__automation_name)) },
            placeholder = { Text(DEFAULT_APP_NAME) },
        )
    }
}

/**
 * Copies [value]. A [secret] one is marked as such, which keeps it out of the preview Android shows after copying
 * and out of what clipboard managers display.
 */
private fun copyValue(context: Context, value: String, secret: Boolean) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Dictate", value)
    if (secret && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    clipboard.setPrimaryClip(clip)
    // From Android 13 on the system says so itself.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.dictate__history_copied, Toast.LENGTH_SHORT).show()
    }
}
