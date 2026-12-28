/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.setup

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.dictate.ProviderSetupHandoff
import dev.patrickgold.florisboard.app.settings.dictate.modelLanguagesAndSize
import dev.patrickgold.florisboard.app.settings.dictate.providerIcon
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelDownloads
import dev.patrickgold.florisboard.dictate.provider.LocalModelManager
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.SetupModels
import dev.patrickgold.florisboard.lib.util.launchUrl
import org.florisboard.lib.compose.FlorisStepLayoutScope
import org.florisboard.lib.compose.stringRes

/**
 * The provider recommended to new (non-technical) users: fast, one key for speech and rewording, and free up
 * to a daily limit. That limit is Groq's to change (100 requests a day, read 2026-12-27), so the wizard says
 * there is one and the wiki names the number.
 */
private const val RECOMMENDED_PROVIDER_ID = "groq"

/** A page the wizard opens inside one of its steps. */
internal enum class SetupPage {
    /** The ways that send the recording somewhere, for someone on the last page who took the phone's. */
    ONLINE,

    /** Getting a key and typing it in. */
    OWN_KEY,

    /** The language spoken, and the models on the phone for it. */
    ON_DEVICE,
}

@Composable
internal fun pageTitle(page: SetupPage?, stepTitle: String): String = when (page) {
    null -> stepTitle
    SetupPage.ONLINE -> stringRes(R.string.setup__provider__title)
    SetupPage.OWN_KEY -> stringRes(R.string.setup__provider__choice_own_title)
    SetupPage.ON_DEVICE -> stringRes(R.string.setup__provider__choice_local_title)
}

/** [onOpenEditor] takes what [ProviderSetupHandoff.openEditorFor] does. */
@Composable
internal fun FlorisStepLayoutScope.SetupPageContent(
    page: SetupPage,
    language: String,
    onChooseLanguage: (code: String) -> Unit,
    offer: SetupModels,
    activeModelId: String?,
    onOpenPage: (SetupPage) -> Unit,
    onSaveKey: (providerId: String, key: String) -> Unit,
    onOpenCloud: () -> Unit,
    onOpenEditor: (target: String) -> Unit,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onUseModel: (LocalModelSpec) -> Unit,
) = when (page) {
    SetupPage.ONLINE -> {
        StepText(stringRes(R.string.setup__online__intro))
        Spacer(modifier = Modifier.height(16.dp))
        OnlineWays(
            onCloud = onOpenCloud,
            onOwnKey = { onOpenPage(SetupPage.OWN_KEY) },
            onServer = { onOpenEditor(ProviderSetupHandoff.ADD_CUSTOM) },
        )
    }
    SetupPage.OWN_KEY -> OwnKeyPage(onSaveKey)
    SetupPage.ON_DEVICE -> OnDeviceModels(
        language = language,
        onChooseLanguage = onChooseLanguage,
        offer = offer,
        activeModelId = activeModelId,
        onDownload = onDownloadModel,
        onUse = onUseModel,
        onOpenAllModels = { onOpenEditor(ProviderRegistry.LOCAL.id) },
    )
}

/**
 * The choice the setup begins with: the phone, credit, or a provider of the user's own.
 *
 * Three cards of the same shape, each saying what it costs and what it takes, because those are the questions that
 * decide it. The phone comes first for needing nothing at all, and where its models are weak in the language of
 * this phone the card says so itself ([SetupModels.weak]): an app that lets somebody find that out by dictating has
 * lost them.
 */
@Composable
internal fun FlorisStepLayoutScope.ChooseWay(
    /** The model the phone's card stands for, and its download. */
    model: LocalModelSpec,
    /** The language to name when no model on the phone does it well, null when one does. */
    weakLanguage: String?,
    onPhone: () -> Unit,
    onCloud: () -> Unit,
    onOwnKey: () -> Unit,
    onServer: () -> Unit,
) {
    StepText(stringRes(R.string.setup__choose__text))
    Spacer(modifier = Modifier.height(16.dp))
    WayCard(
        icon = providerIcon(ProviderRegistry.LOCAL.id),
        title = stringRes(R.string.setup__provider__choice_local_title),
        body = stringRes(R.string.setup__choose__phone_body, "model" to modelLanguagesAndSize(model)),
        note = weakLanguage?.let { stringRes(R.string.setup__choose__phone_weak, "language" to it) },
        onClick = onPhone,
    )
    Spacer(modifier = Modifier.height(12.dp))
    OnlineWays(onCloud = onCloud, onOwnKey = onOwnKey, onServer = onServer)
}

/**
 * The ways that go over the internet.
 *
 * Credit and a key get the same space, the same shape and the same tone — including the sentence that credit
 * costs more than going to a provider directly. Someone who finds that out after paying has been steered, and the
 * whole point of Dictate Cloud is that it is a convenience, not a funnel.
 *
 * The server below them has worked for releases and was invisible here. This screen is where people form their
 * idea of what the app can do, so a paying self-hoster went looking for it, did not find it, and concluded it
 * did not exist (issue #273). A row and not a card of its own size: for most people the answer is one of the others.
 *
 * [forRewording] is the same choice for someone who dictates another way and only wants to reword with it.
 */
@Composable
internal fun OnlineWays(
    onCloud: () -> Unit,
    onOwnKey: () -> Unit,
    onServer: () -> Unit,
    forRewording: Boolean = false,
) {
    WayCard(
        icon = providerIcon(ProviderRegistry.CLOUD.id),
        title = stringRes(R.string.dictate__cloud_title),
        body = stringRes(
            if (forRewording) R.string.rewording_setup__cloud_body else R.string.setup__choose__cloud_body,
        ),
        onClick = onCloud,
    )
    Spacer(modifier = Modifier.height(12.dp))
    WayCard(
        icon = Icons.Default.Key,
        title = stringRes(R.string.setup__provider__choice_own_title),
        body = stringRes(R.string.setup__choose__own_body),
        onClick = onOwnKey,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
        MoreWayRow(
            // The same mark the settings list gives a server of the user's own, so the two read as
            // the same thing in both places.
            icon = Icons.Default.Dns,
            title = stringRes(R.string.setup__provider__choice_server_title),
            body = stringRes(
                if (forRewording) {
                    R.string.rewording_setup__server_body
                } else {
                    R.string.setup__provider__choice_server_body
                },
            ),
            onClick = onServer,
        )
    }
}

/**
 * Gets a non-technical user from "what is an API key" to a working provider. It starts with the recommended
 * one, with a plain-language explanation and a step-by-step mini guide, opens the provider's sign-up page and
 * takes the key from the clipboard; the card below offers everyone else.
 *
 * [forRewording] offers the providers that can reword instead of those that can transcribe. [savedKeys] are the
 * keys there are already, by provider: whoever has one finds it filled in and only has to save it.
 */
@Composable
internal fun FlorisStepLayoutScope.OwnKeyPage(
    onSaveKey: (providerId: String, key: String) -> Unit,
    forRewording: Boolean = false,
    savedKeys: Map<String, String> = emptyMap(),
) {
    val context = LocalContext.current

    // Neither Dictate Cloud, the on-device engine nor Ollama has a key page, so there is nothing to paste: credit
    // is the other card, the engine has a page of its own, and Ollama is a server of the user's own.
    val offered = remember(forRewording) {
        ProviderRegistry.presets.filter {
            it.apiKeyUrl != null &&
                if (forRewording) it.capabilities.chat else it.capabilities.transcription
        }
    }
    var selectedProviderId by rememberSaveable {
        mutableStateOf(offered.firstOrNull { it.id in savedKeys }?.id ?: RECOMMENDED_PROVIDER_ID)
    }
    var apiKey by rememberSaveable { mutableStateOf(savedKeys[selectedProviderId].orEmpty()) }
    var showManualEntry by rememberSaveable { mutableStateOf(false) }
    var pasteHint by remember { mutableStateOf<String?>(null) }
    var providerMenuExpanded by remember { mutableStateOf(false) }

    val selectedPreset = ProviderRegistry.byId(selectedProviderId) ?: ProviderRegistry.GROQ
    val isRecommended = selectedProviderId == RECOMMENDED_PROVIDER_ID

    // The whole key flow in one card. The provider's own mark sits at the top: it is what the user is about
    // to open in a browser, and recognising the logo there is half of not getting lost.
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconPlate(providerIcon(selectedProviderId), accent = true)
                Text(
                    text = selectedPreset.displayName,
                    modifier = Modifier.padding(start = 14.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (isRecommended) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringRes(
                        if (forRewording) {
                            R.string.rewording_setup__recommended
                        } else {
                            R.string.setup__provider__recommended
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringRes(R.string.setup__provider__what_is_key),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
            NumberedSteps(
                if (isRecommended) {
                    stringRes(R.string.setup__provider__steps_groq)
                } else {
                    stringRes(R.string.setup__provider__steps_generic, "provider" to selectedPreset.displayName)
                },
            )

            // The strongest button is always the next one to press: this until there is a key, then the one
            // that saves it.
            Spacer(modifier = Modifier.height(20.dp))
            SetupButton(
                label = stringRes(R.string.setup__provider__open_btn, "provider" to selectedPreset.displayName),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                weight = if (apiKey.isBlank()) ButtonWeight.MAIN else ButtonWeight.OTHER,
                onClick = { selectedPreset.apiKeyUrl?.let { context.launchUrl(it) } },
            )

            // Paste-first: the user has just copied the key on the provider page, so the common path
            // needs no on-screen keyboard — which would otherwise cover this cramped step. Typing
            // stays available underneath.
            val clipboardEmptyMsg = stringRes(R.string.setup__provider__clipboard_empty)
            Spacer(modifier = Modifier.height(10.dp))
            SetupButton(
                label = stringRes(R.string.setup__provider__paste_btn),
                icon = Icons.Default.ContentPaste,
                onClick = {
                    val pasted = readClipboardText(context)?.trim()
                    if (pasted.isNullOrBlank()) {
                        pasteHint = clipboardEmptyMsg
                    } else {
                        apiKey = pasted
                        pasteHint = null
                    }
                },
            )

            if (apiKey.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringRes(R.string.setup__provider__key_detected, "key" to maskKey(apiKey)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
            pasteHint?.let { hint ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            SetupButton(
                label = stringRes(R.string.setup__provider__enter_manually),
                icon = Icons.Default.Keyboard,
                weight = ButtonWeight.PAST,
                onClick = { showManualEntry = !showManualEntry },
            )
            if (showManualEntry) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text(stringRes(R.string.setup__provider__key_field)) },
                )
            }

            if (apiKey.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                SetupButton(
                    label = stringRes(R.string.setup__provider__save_btn),
                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                    weight = ButtonWeight.MAIN,
                    onClick = { onSaveKey(selectedProviderId, apiKey) },
                )
            }
        }
    }

    // Changing provider is its own card rather than a disclosure triangle: it is a decision, not a
    // detail, and the marks make the choice legible before the menu is even opened.
    Spacer(modifier = Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringRes(R.string.setup__provider__other_provider),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringRes(R.string.setup__provider__other_provider_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box {
                SelectButton(
                    label = selectedPreset.displayName,
                    icon = providerIcon(selectedProviderId),
                    onClick = { providerMenuExpanded = true },
                )
                DropdownMenu(
                    expanded = providerMenuExpanded,
                    onDismissRequest = { providerMenuExpanded = false },
                ) {
                    offered.forEach { preset ->
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = providerIcon(preset.id),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            text = { Text(preset.displayName) },
                            onClick = {
                                // A key belongs to its provider: the one filled in for the provider before
                                // goes, one that was typed in stays.
                                if (apiKey.isBlank() || apiKey == savedKeys[selectedProviderId]) {
                                    apiKey = savedKeys[preset.id].orEmpty()
                                }
                                selectedProviderId = preset.id
                                providerMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The language spoken, and the one or two models for it rather than the catalog's two dozen.
 *
 * The language is asked because a model stands or falls with it, and the phone's own is only a guess: plenty of
 * people keep their phone in English and speak something else.
 *
 * A first-run screen listing every download is not a choice, it is an obstacle — so the wizard offers
 * the one that fits the language and the bigger one for anyone willing to trade storage for
 * accuracy, and leaves the rest one tap away in the settings list, which is built for browsing.
 *
 * Nothing is selected from here when a download lands: the user is usually on another page by then, so that is
 * settled where it lands, in [LocalModelDownloads].
 */
@Composable
private fun FlorisStepLayoutScope.OnDeviceModels(
    language: String,
    onChooseLanguage: (code: String) -> Unit,
    offer: SetupModels,
    activeModelId: String?,
    onDownload: (LocalModelSpec) -> Unit,
    onUse: (LocalModelSpec) -> Unit,
    onOpenAllModels: () -> Unit,
) {
    val picks = offer.picks
    val context = LocalContext.current
    val downloads by LocalModelDownloads.state.collectAsState()
    val installedTick by LocalModelDownloads.installedTick.collectAsState()
    // Only the two on offer, not the whole catalog: this runs during composition.
    val installed = remember(installedTick, picks) {
        picks.filter { LocalModelManager.isInstalled(context, it.id) }.map { it.id }.toSet()
    }

    StepText(stringRes(R.string.setup__provider__local_intro))
    Spacer(modifier = Modifier.height(16.dp))
    SpokenLanguage(language, onChooseLanguage)
    if (offer.weak) {
        Text(
            text = stringRes(
                R.string.setup__choose__phone_weak,
                "language" to DictateLanguages.of(language).displayName(),
            ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    picks.forEachIndexed { index, spec ->
        if (index > 0) Spacer(modifier = Modifier.height(12.dp))
        val note = stringRes(
            if (index == 0) R.string.setup__provider__local_recommended else R.string.setup__provider__local_bigger,
        )
        val percent = downloads[spec.id]?.takeIf { it.error == null }?.percent
        Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
            Column(modifier = Modifier.padding(20.dp)) {
                ModelHeading(spec)
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                )
                when {
                    percent != null -> ModelStatus(
                        stringRes(R.string.dictate__local_model_downloading, "percent" to percent),
                        Icons.Default.Download,
                    )
                    spec.id !in installed -> SetupButton(
                        label = stringRes(R.string.setup__provider__local_download_btn),
                        icon = Icons.Default.Download,
                        onClick = { onDownload(spec) },
                    )
                    spec.id == activeModelId -> ModelStatus(
                        stringRes(R.string.dictate__local_model_status_active),
                        Icons.Default.CheckCircle,
                    )
                    else -> SetupButton(
                        label = stringRes(R.string.setup__provider__local_use_btn),
                        icon = Icons.Default.Check,
                        onClick = { onUse(spec) },
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    SetupButton(
        label = stringRes(R.string.setup__provider__local_all_models),
        icon = Icons.AutoMirrored.Filled.List,
        weight = ButtonWeight.PAST,
        onClick = onOpenAllModels,
    )
}

/** "Spoken language: German", over every language Dictate knows: Whisper alone reads all but Cantonese. */
@Composable
private fun SpokenLanguage(language: String, onChoose: (code: String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val languages = remember {
        DictateLanguages.sortedForDisplay(DictateLanguages.all.filter { it.code != DictateLanguages.DETECT })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringRes(R.string.setup__local__language),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(end = 12.dp),
        )
        Box {
            SelectButton(DictateLanguages.of(language).displayName(), onClick = { expanded = true })
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                languages.forEach {
                    DropdownMenuItem(
                        text = { Text(it.displayName()) },
                        onClick = {
                            expanded = false
                            onChoose(it.code)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelStatus(text: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** What a model is called, what it covers and how big it is: the size decides, so it stands before any button. */
@Composable
internal fun ModelHeading(spec: LocalModelSpec) {
    Text(
        text = spec.displayName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = modelLanguagesAndSize(spec),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** One quiet offer: a whole-width row, so the tap target is the row and not a small link. */
@Composable
internal fun MoreWayRow(
    icon: ImageVector,
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // As wide as the plate of a WayCard, so that the texts line up under each other.
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            IconPlate(icon, accent = false, size = 36.dp)
        }
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One of the main ways. The whole card is the button: with a button inside each of them the three did not fit on
 * one screen, and a choice that has to be scrolled is decided by what is on top.
 */
@Composable
private fun WayCard(
    icon: ImageVector,
    title: String,
    body: String,
    note: String? = null,
    onClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors(), onClick = onClick) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconPlate(icon, accent = true)
            Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Reads the current clipboard text (used to paste an API key without opening the on-screen keyboard). */
private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    return cm.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
}

/** Masks an API key for on-screen confirmation, e.g. "gsk_…AB12" (keeps the ends, hides the middle). */
private fun maskKey(key: String): String =
    if (key.length > 8) "${key.take(4)}…${key.takeLast(4)}" else "•".repeat(key.length)
