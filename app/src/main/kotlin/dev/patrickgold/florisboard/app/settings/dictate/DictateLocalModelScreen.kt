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

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.setup.SetupFlow
import dev.patrickgold.florisboard.app.setup.downloadObstacle
import dev.patrickgold.florisboard.app.setup.obstacleText
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.SpeechTest
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.launchUrl
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.PreferenceUiScope
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.delay
import org.florisboard.lib.compose.EmptyState
import org.florisboard.lib.compose.FlorisButton
import org.florisboard.lib.compose.FlorisTonalButton
import org.florisboard.lib.compose.stringRes
import java.net.URI

/** What the bar of an error rate is drawn against: a model that gets every other word wrong fills it. */
private const val FULL_BAR_PERCENT = 50.0

/**
 * Everything the catalog knows about one on-device model, and what can be done with it. [language] is the one the
 * user was looking for a model in, blank for none; it heads the error rates, and is dictated in once the model is
 * taken. [forSetup] as on [DictateLocalModelsScreen].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictateLocalModelScreen(modelId: String, language: String, forSetup: Boolean) = FlorisScreen {
    title = LocalModelCatalog.byId(modelId)?.displayName.orEmpty()
    previewFieldVisible = false
    iconSpaceReserved = true

    content {
        val context = LocalContext.current
        val navController = LocalNavController.current
        val models = rememberLocalModels()
        val spec = models.catalog.models.firstOrNull { it.id == modelId }
        if (spec == null) {
            EmptyState(Icons.Default.SearchOff, stringRes(R.string.dictate__local_models_none))
            return@content
        }
        val wanted = language.ifBlank { null }
        var asksToDelete by remember { mutableStateOf(false) }

        fun get() {
            if (forSetup) {
                LocalModelHandoff.put(spec.id, wanted)
                navController.popBackStack(Routes.Setup.Screen, inclusive = false)
            } else {
                models.download(spec, wanted)
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            val percent = models.percentOf(spec)
            val update = models.updateBytes(spec)
            val installed = models.isInstalled(spec)
            val role = models.roleOf(spec).takeIf { installed && !forSetup }
            role?.let { roleLabel(it) }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            when {
                percent != null -> {
                    Text(
                        text = stringRes(R.string.dictate__local_model_downloading, "percent" to percent),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    )
                    FlorisTonalButton(
                        onClick = { models.cancel(spec) },
                        icon = Icons.Default.Close,
                        text = stringRes(R.string.dictate__local_model_action_cancel),
                    )
                }
                !installed || forSetup -> {
                    Obstacle(context, spec, failed = models.hasFailed(spec))
                    FlorisButton(
                        onClick = { get() },
                        icon = if (installed) Icons.Default.Check else Icons.Default.Download,
                        text = if (installed) {
                            stringRes(R.string.setup__provider__local_use_btn)
                        } else {
                            "${stringRes(R.string.dictate__local_model_action_install)} · ${modelSizeLabel(spec.totalBytes)}"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    if (update != null || models.hasFailed(spec)) {
                        Obstacle(context, spec, failed = models.hasFailed(spec), bytes = update ?: 0)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (update != null) {
                            FlorisButton(
                                onClick = { models.download(spec, language = null) },
                                icon = Icons.Default.Update,
                                text = "${stringRes(R.string.dictate__local_model_action_update)} · ${modelSizeLabel(update)}",
                            )
                        }
                        if (!models.isChosen(spec)) {
                            FlorisTonalButton(
                                onClick = { models.use(spec, wanted) },
                                icon = Icons.Default.Check,
                                text = stringRes(R.string.setup__provider__local_use_btn),
                            )
                        }
                        FlorisTonalButton(
                            onClick = { asksToDelete = true },
                            icon = Icons.Default.Delete,
                            text = stringRes(R.string.dictate__local_model_action_delete),
                        )
                    }
                }
            }
        }

        val first = (listOfNotNull(wanted) + models.own).distinct().filter { spec.speaks(it) }
        first.firstOrNull()?.let { code ->
            Fact(
                icon = Icons.Default.Analytics,
                title = DictateLanguages.displayNameOf(code),
                text = errorRateSentence(spec.errorRate(code)?.percent, code),
            )
        }
        Fact(
            icon = Icons.Default.Storage,
            title = modelSizeLabel(spec.totalBytes),
            text = stringRes(R.string.dictate__local_model_source, "host" to sourceOf(spec)),
        )
        if (spec.isStreaming) {
            Fact(
                icon = Icons.Default.GraphicEq,
                title = stringRes(R.string.dictate__local_model_live),
                text = stringRes(R.string.dictate__local_model_live_summary),
            )
        }
        Fact(
            icon = Icons.Default.FormatQuote,
            title = stringRes(R.string.dictate__local_model_punctuation),
            text = stringRes(
                if (spec.punctuates) R.string.dictate__local_model_punctuation_yes
                else R.string.dictate__local_model_punctuation_no,
            ),
        )
        if (!spec.detectsLanguage) {
            Fact(
                icon = Icons.Default.Translate,
                title = stringRes(R.string.dictate__local_model_told_language),
                text = stringRes(R.string.dictate__local_model_told_language_summary),
            )
        }
        spec.supersededBy?.let { LocalModelCatalog.byId(it) }?.let { better ->
            Preference(
                icon = Icons.Default.SwapHoriz,
                title = stringRes(R.string.dictate__local_model_replaced),
                summary = better.displayName,
                onClick = {
                    navController.navigate(Routes.Settings.DictateLocalModel(better.id, language, forSetup))
                },
            )
        }
        spec.credit?.let { credit ->
            Preference(
                icon = Icons.Default.Person,
                title = credit.author,
                summary = credit.license,
                onClick = { context.launchUrl(credit.url) },
            )
        }

        ErrorRates(spec, first)

        if (asksToDelete) {
            JetPrefAlertDialog(
                title = spec.displayName,
                confirmLabel = stringRes(R.string.dictate__local_model_action_delete),
                onConfirm = {
                    asksToDelete = false
                    models.delete(spec)
                },
                dismissLabel = stringRes(R.string.action__cancel),
                onDismiss = { asksToDelete = false },
            ) {
                Text(stringRes(R.string.dictate__local_model_delete_confirm, "model" to spec.displayName))
            }
        }
    }
}

/** What speaks against the download right now, asked again while the page is open, as Wi-Fi comes and goes. */
@Composable
private fun Obstacle(context: Context, spec: LocalModelSpec, failed: Boolean, bytes: Long = spec.totalBytes) {
    val obstacle by produceState(downloadObstacle(context, spec, failed, bytes), failed, bytes) {
        while (true) {
            value = downloadObstacle(context, spec, failed, bytes)
            delay(2_000L)
        }
    }
    obstacle?.let {
        Text(
            text = obstacleText(it, bytes),
            style = MaterialTheme.typography.bodyMedium,
            color = if (it == SetupFlow.Obstacle.COSTS_DATA) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

@Composable
private fun Fact(icon: ImageVector, title: String, text: String) = Preference(icon = icon, title = title, summary = text)

/** Where most of the model is downloaded from, as the address says it. */
private fun sourceOf(spec: LocalModelSpec): String = spec.files.maxBy { it.sizeBytes }.url.let { URI(it).host }

/**
 * The error rate in every language, the user's [first] and then the best ones, each under the test it comes from:
 * two figures only compare where the same recordings were read out. Languages without any are named at the end.
 */
@Composable
private fun PreferenceUiScope<FlorisPreferenceModel>.ErrorRates(spec: LocalModelSpec, first: List<String>) {
    val languages = spec.languages.sortedWith(
        compareBy({ first.indexOf(it).takeIf { at -> at >= 0 } ?: Int.MAX_VALUE }, { spec.errorRate(it)?.percent ?: 1000.0 }),
    )
    val byTest: Map<SpeechTest?, List<String>> = languages.groupBy { spec.errorRate(it)?.test }
    // said above already, next to the language
    if (byTest.keys.all { it == null }) return
    PreferenceGroup(title = stringRes(R.string.dictate__local_model_error_rates)) {
        byTest.entries.sortedBy { it.key == null }.forEach { (test, codes) ->
            if (test == null) {
                Text(
                    text = stringRes(R.string.dictate__local_model_error_unknown) + ": " +
                        codes.joinToString(", ") { DictateLanguages.displayNameOf(it) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                codes.forEach { code ->
                    ErrorRateRow(code, spec.errorRate(code)!!.percent, Modifier.padding(horizontal = 16.dp))
                }
                TestSource(test)
            }
        }
    }
}

/** A language with its error rate as a bar, short being good. */
@Composable
internal fun ErrorRateRow(language: String, percent: Double, modifier: Modifier = Modifier) {
    val name = DictateLanguages.displayNameOf(language)
    val spoken = "$name: ${errorRateSentence(percent, language)}"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((percent / FULL_BAR_PERCENT).toFloat().coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            text = percentLabel(percent, digits = 1),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp),
        )
    }
}

@Composable
private fun TestSource(test: SpeechTest) {
    val context = LocalContext.current
    Preference(
        icon = Icons.Default.Public,
        title = stringRes(R.string.dictate__local_model_measured, "test" to test.name),
        summary = test.by,
        onClick = test.url?.let { url -> { context.launchUrl(url) } },
    )
}
