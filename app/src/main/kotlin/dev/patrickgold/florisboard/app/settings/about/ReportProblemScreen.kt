/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.report.ProblemFacts
import dev.patrickgold.florisboard.dictate.report.ProblemPart
import dev.patrickgold.florisboard.dictate.report.ProblemReport
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.FlorisButtonBar
import org.florisboard.lib.compose.stringRes

/**
 * Puts together an email about a problem (issue #541): what the user writes, and below it the facts about the app that
 * are otherwise asked for in the first answer. Every line that goes into the email is on this page, each part can be
 * left out, and nothing is sent from here. The user's own mail app opens with the text in it.
 */
@Composable
fun ReportProblemScreen() = FlorisScreen {
    title = stringRes(R.string.about__report__title)
    iconSpaceReserved = false

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var problem by rememberSaveable { mutableStateOf("") }
    var said by rememberSaveable { mutableStateOf("") }
    var appeared by rememberSaveable { mutableStateOf("") }
    var leftOut by rememberSaveable { mutableStateOf(emptySet<ProblemPart>()) }
    var facts by remember { mutableStateOf(emptyMap<ProblemPart, ProblemReport.Part>()) }
    var noMailApp by remember { mutableStateOf(false) }
    val address = stringRes(R.string.about__feedback__email)

    // Read again on coming back: a permission or a service may have been switched on in the meantime.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            facts = withContext(Dispatchers.IO) { ProblemFacts.collect(context) }
        }
    }

    fun body() = ProblemReport.body(problem, said, appeared, (facts - leftOut).values.toList())

    bottomBar {
        FlorisButtonBar {
            ButtonBarSpacer()
            ButtonBarOutlinedButton(
                text = stringRes(R.string.dictate__legacy_action_copy),
                icon = Icons.Default.ContentCopy,
                enabled = facts.isNotEmpty(),
                onClick = { copyReport(context, body()) },
            )
            ButtonBarButton(
                text = stringRes(R.string.report__write_email),
                icon = Icons.Outlined.Email,
                enabled = facts.isNotEmpty(),
                onClick = {
                    if (!writeEmail(context, address, body())) {
                        // The text can still be sent from anywhere else, so the address goes along with it.
                        toClipboard(context, "$address\n\n${body()}")
                        noMailApp = true
                    }
                },
            )
        }
    }

    content {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            ReportField(R.string.report__what_went_wrong, problem, minLines = 3) { problem = it }
            ReportField(R.string.report__what_i_said, said) { said = it }
            ReportField(R.string.report__what_appeared, appeared) { appeared = it }
        }
        PreferenceGroup(title = stringRes(R.string.report__added_to_email)) {
            for ((part, content) in facts) {
                ReportPartRow(
                    title = stringRes(part.title),
                    lines = content.lines,
                    included = part !in leftOut,
                    onIncludedChange = { included -> leftOut = if (included) leftOut - part else leftOut + part },
                )
            }
        }
        if (noMailApp) {
            JetPrefAlertDialog(
                title = stringRes(R.string.report__write_email),
                confirmLabel = stringRes(R.string.action__ok),
                onConfirm = { noMailApp = false },
                onDismiss = { noMailApp = false },
            ) {
                Text(stringRes(R.string.report__no_mail_app, "address" to address))
            }
        }
    }
}

@Composable
private fun ReportField(@StringRes label: Int, value: String, minLines: Int = 1, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        value = value,
        onValueChange = onValueChange,
        minLines = minLines,
        label = { Text(stringRes(label)) },
    )
}

/** One part of the report with all of its lines, as they will stand in the email. */
@Composable
private fun ReportPartRow(title: String, lines: List<String>, included: Boolean, onIncludedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = included, role = Role.Checkbox, onValueChange = onIncludedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Checkbox(checked = included, onCheckedChange = null)
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            for (line in lines) {
                Text(
                    modifier = Modifier.padding(top = 2.dp),
                    text = line,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Opens the user's mail app with the report in it, or returns false if there is none.
 *
 * Subject and text go along twice, in the link and as extras. Some apps read only one of the two, and some take a link
 * apart so carelessly that a "%" or "&" in it cuts the text off. An app that reads both replaces one with the other
 * (AOSP's mail app, Thunderbird and FairEmail do, read in their sources on 2026-12-31), so nothing appears twice.
 */
private fun writeEmail(context: Context, address: String, body: String): Boolean {
    val subject = "Dictate ${ProblemFacts.version}: problem report"
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(ProblemReport.mailto(address, subject, body))).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    return runCatching { context.startActivity(intent) }.isSuccess
}

private fun copyReport(context: Context, body: String) {
    toClipboard(context, body)
    // From Android 13 on the system says so itself.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.dictate__history_copied, Toast.LENGTH_SHORT).show()
    }
}

private fun toClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Dictate", text))
}
