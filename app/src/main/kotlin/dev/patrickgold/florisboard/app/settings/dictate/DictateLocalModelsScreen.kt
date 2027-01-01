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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.search.SettingsSearchState
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.setup.IconPlate
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelActivation
import dev.patrickgold.florisboard.dictate.provider.LocalModelLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.ProviderListing
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.DialogSliderPreference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.PreferenceUiScope
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.EmptyState
import org.florisboard.lib.compose.FlorisTonalButton
import org.florisboard.lib.compose.florisVerticalScroll
import org.florisboard.lib.compose.stringRes

/** The user's own languages a card names the error rate of; the model's page has them all. */
private const val LANGUAGES_ON_A_CARD = 3

private const val ON_THIS_PHONE = 0
private const val ALL_MODELS = 1

/**
 * The on-device models (#104, #549), in two tabs: those on this phone with what is set for them, and everything there
 * is to download ([LocalModelsCatalogPage]). One below the other, the search stood between two lists of the same
 * models and the settings under dozens of them.
 *
 * It opens on what the user has, or on the catalog where there is nothing yet. [forSetup] is the setup wizard asking
 * which model to take for [openLanguage], see [LocalModelHandoff]; it only sees the catalog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictateLocalModelsScreen(openLanguage: String? = null, forSetup: Boolean = false) = FlorisScreen {
    title = stringRes(R.string.dictate__local_models_title)
    previewFieldVisible = false
    iconSpaceReserved = true
    scrollable = false
    appBarChangesColor = false

    content {
        val page = this
        val scope = rememberCoroutineScope()
        val models = rememberLocalModels()

        if (forSetup) {
            LocalModelsCatalogPage(models, openLanguage, forSetup = true)
            return@content
        }

        val pager = rememberPagerState(
            // the settings search is on its way to one of the options
            initialPage = if (models.present.isNotEmpty() || SettingsSearchState.pendingAnchor != null) {
                ON_THIS_PHONE
            } else {
                ALL_MODELS
            },
            pageCount = { 2 },
        )
        fun show(tab: Int) {
            scope.launch { pager.animateScrollToPage(tab) }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = pager.targetPage) {
                Tab(
                    selected = pager.targetPage == ON_THIS_PHONE,
                    onClick = { show(ON_THIS_PHONE) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = {
                        Box {
                            TabLabel(stringRes(R.string.dictate__local_models_installed_group))
                            // in the tab's margin, which leaves the label all of its room
                            if (models.hasUpdates) UpdateDot(Modifier.align(Alignment.CenterEnd).offset(x = 14.dp))
                        }
                    },
                )
                Tab(
                    selected = pager.targetPage == ALL_MODELS,
                    onClick = { show(ALL_MODELS) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { TabLabel(stringRes(R.string.dictate__local_models_all)) },
                )
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { tab ->
                when (tab) {
                    ON_THIS_PHONE -> page.PhonePage(models, onShowAll = { show(ALL_MODELS) })
                    else -> LocalModelsCatalogPage(models, openLanguage, forSetup = false)
                }
            }
        }
    }
}

@Composable
private fun TabLabel(text: String) =
    Text(text = text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)

/** Shows from the other tab too that one of the models on this phone has an update. */
@Composable
private fun UpdateDot(modifier: Modifier) {
    val spoken = stringRes(R.string.dictate__local_model_update_available)
    Box(
        modifier = modifier
            .size(8.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .semantics { contentDescription = spoken },
    )
}

/** The models on this phone, those in use first, and what is set for all of them. */
@Composable
private fun PreferenceUiScope<FlorisPreferenceModel>.PhonePage(
    models: LocalModelsState,
    onShowAll: () -> Unit,
) {
    val navController = LocalNavController.current
    val accounts by prefs.dictate.providerAccounts.collectAsState()
    Column(modifier = Modifier.fillMaxSize().florisVerticalScroll().padding(top = 8.dp, bottom = 16.dp)) {
        if (models.present.isEmpty()) {
            EmptyState(Icons.Default.Memory, stringRes(R.string.dictate__local_model_none_selected)) {
                FlorisTonalButton(
                    onClick = onShowAll,
                    icon = Icons.Default.Search,
                    text = stringRes(R.string.dictate__local_models_all),
                )
            }
        } else {
            models.otherProvider?.let { id ->
                OtherProviderCard(ProviderListing.displayNameOf(id, accounts), onDictateHere = models::dictateHere)
            }
            models.present.sortedBy { models.roleOf(it).rank }.forEach { spec ->
                PhoneModelCard(
                    models = models,
                    spec = spec,
                    languages = models.own.filter { spec.speaks(it) }.ifEmpty { spec.languages.take(1) },
                    onOpen = { navController.navigate(Routes.Settings.DictateLocalModel(spec.id, "", false)) },
                )
            }
        }
        this@PhonePage.PreferenceGroup(title = stringRes(R.string.dictate__local_models_options_group)) {
            SwitchPreference(
                prefs.dictate.longPressSendLocalModel,
                icon = Icons.Default.TouchApp,
                modifier = Modifier.settingsSearchAnchor("dictate__local_longpress_send_title"),
                title = stringRes(R.string.dictate__local_longpress_send_title),
                summary = stringRes(R.string.dictate__local_longpress_send_summary),
            )
            DialogSliderPreference(
                prefs.dictate.localModelUnloadMinutes,
                icon = Icons.Default.Memory,
                modifier = Modifier.settingsSearchAnchor("dictate__local_unload_title"),
                title = stringRes(R.string.dictate__local_unload_title),
                valueLabel = { unloadLabel(it) },
                summary = { unloadLabel(it) },
                min = 0,
                max = 30,
                stepIncrement = 5,
            )
        }
    }
}

/** The pick first, then what is used for something, then the rest. */
private val LocalModelActivation.Role.rank: Int
    get() = if (picked) 0 else if (languages.isNotEmpty() || live) 1 else 2

@Composable
private fun unloadLabel(minutes: Int): String = if (minutes <= 0) {
    stringRes(R.string.dictate__local_unload_pressure)
} else {
    stringRes(R.string.dictate__local_unload_after, "n" to minutes)
}

private val CardShape = RoundedCornerShape(20.dp)

@Composable
private fun cardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

/** Says that another provider transcribes, which a model on the phone changes nothing about by itself (#343). */
@Composable
private fun OtherProviderCard(provider: String, onDictateHere: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = CardShape,
        colors = cardColors(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringRes(R.string.dictate__local_models_other_provider, "provider" to provider),
                style = MaterialTheme.typography.bodyMedium,
            )
            FlorisTonalButton(
                onClick = onDictateHere,
                icon = Icons.Default.Memory,
                text = stringRes(R.string.dictate__local_models_dictate_here),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/**
 * A model on this phone: whether it is in use, and how well it does in the [languages] of the user. One tap uses or
 * updates it; everything else is on its own page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneModelCard(
    models: LocalModelsState,
    spec: LocalModelSpec,
    languages: List<String>,
    onOpen: () -> Unit,
) {
    val percent = models.percentOf(spec)
    val update = models.updateBytes(spec)
    val role = if (models.isInstalled(spec)) roleLabel(models.roleOf(spec)) else null
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = CardShape,
        colors = cardColors(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconPlate(
                    icon = if (percent != null) {
                        Icons.Default.Download
                    } else if (role != null) {
                        Icons.Default.Check
                    } else {
                        Icons.Default.Memory
                    },
                    accent = role != null && percent == null,
                )
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(text = spec.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = modelFacts(spec),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (role != null && percent == null) {
                        Text(
                            text = role,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            if (percent != null) {
                Column {
                    Text(
                        text = stringRes(R.string.dictate__local_model_downloading, "percent" to percent),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            } else {
                val known = languages.filter { spec.errorRate(it) != null }.take(LANGUAGES_ON_A_CARD)
                if (known.isNotEmpty()) {
                    Column {
                        Text(
                            text = stringRes(R.string.dictate__local_model_error_rates),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        known.forEach { ErrorRateRow(it, spec.errorRate(it)!!.percent) }
                    }
                }
            }
            if (percent != null || update != null || role == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (percent != null) {
                        FlorisTonalButton(
                            onClick = { models.cancel(spec) },
                            icon = Icons.Default.Close,
                            text = stringRes(R.string.dictate__local_model_action_cancel),
                        )
                    } else {
                        if (update != null) {
                            FlorisTonalButton(
                                onClick = { models.download(spec, language = null) },
                                icon = Icons.Default.Update,
                                text = "${stringRes(R.string.dictate__local_model_action_update)} · ${modelSizeLabel(update)}",
                            )
                        }
                        // one in use for a language already has no need of "Use"; its own page still offers it
                        if (role == null) {
                            FlorisTonalButton(
                                onClick = { models.use(spec, language = null) },
                                icon = Icons.Default.Check,
                                text = stringRes(R.string.dictate__local_model_action_use),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Active", "Active for Polish", "Active for live text", or null for a model that just lies there. */
@Composable
internal fun roleLabel(role: LocalModelActivation.Role): String? = when {
    role.picked -> stringRes(R.string.dictate__local_model_status_active)
    role.languages.isNotEmpty() -> stringRes(
        R.string.dictate__local_model_status_active_for,
        "what" to role.languages.joinToString(", ") { DictateLanguages.displayNameOf(LocalModelLanguages.base(it)) },
    )
    role.live -> stringRes(
        R.string.dictate__local_model_status_active_for, "what" to stringRes(R.string.dictate__local_model_live),
    )
    else -> null
}
