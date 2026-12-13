// SPDX-License-Identifier: Apache-2.0
package dev.patrickgold.florisboard.app.settings.gestures

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.ime.text.gestures.GlideLearningStore
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceUiScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.stringRes

@Composable
internal fun PreferenceUiScope<FlorisPreferenceModel>.GlideFileActions() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun transfer(uri: Uri, exporting: Boolean) {
        scope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    if (exporting) {
                        val bytes = GlideLearningStore.export(context)
                        requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                        R.string.glide_exported
                    } else {
                        requireNotNull(resolver.openInputStream(uri)).use {
                            GlideLearningStore.restore(context, it, replace = true)
                        }
                        R.string.glide_imported
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (exporting) R.string.glide_export_failed else R.string.glide_import_failed
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) transfer(uri, exporting = true) }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }

    Preference(
        title = stringRes(R.string.glide_export),
        summary = stringRes(R.string.glide_export_summary),
        onClick = { export.launch("Dictate-glide-${System.currentTimeMillis()}.dkglide") },
    )
    Preference(
        title = stringRes(R.string.glide_import),
        onClick = { importFile.launch(arrayOf("*/*")) },
    )
    pending?.let { uri ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringRes(R.string.glide_import)) },
            text = { Text(stringRes(R.string.glide_import_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    transfer(uri, exporting = false)
                }) { Text(stringRes(R.string.action__import)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringRes(R.string.action__cancel)) }
            },
        )
    }
}
