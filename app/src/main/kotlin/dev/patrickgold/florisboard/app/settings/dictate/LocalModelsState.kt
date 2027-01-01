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
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.SpokenLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelActivation
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelDownloads
import dev.patrickgold.florisboard.dictate.provider.LocalModelLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelManager
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.OnDeviceCatalog
import dev.patrickgold.florisboard.dictate.provider.ProviderAccounts
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.resourcesContext
import dev.patrickgold.jetpref.datastore.model.collectAsState as collectPrefAsState

/**
 * A model picked from the list for the setup wizard. The wizard downloads and uses it its own way, so in its name
 * the list only answers the question which one.
 */
object LocalModelHandoff {
    data class Pick(val modelId: String, val language: String?)

    private var pick: Pick? = null

    fun put(modelId: String, language: String?) {
        pick = Pick(modelId, language)
    }

    fun take(): Pick? = pick.also { pick = null }
}

/** The on-device models as both of their pages show them, and what can be done with one. */
internal class LocalModelsState(
    private val context: Context,
    private val texts: Context,
    private val prefs: FlorisPreferenceModel,
    private val scope: CoroutineScope,
    val catalog: OnDeviceCatalog,
    val installed: List<LocalModelSpec>,
    /** What an update would download, for the models that have one. */
    private val updates: Map<String, Long>,
    private val downloads: Map<String, LocalModelDownloads.State>,
    private val accounts: ProviderAccounts,
    private val transcriptionProviderId: String,
    private val activeLanguage: String,
    /** The languages picked for dictation. */
    private val spoken: List<String>,
    /** The user's languages as the catalog names them, also where none was picked. */
    val own: List<String>,
    private val realtime: Boolean,
    private val onDeleted: () -> Unit,
) {
    private val account = accounts.getOrEmpty(ProviderRegistry.LOCAL.id)

    /** Who transcribes instead of this phone, or null when the phone does. */
    val otherProvider: String? = transcriptionProviderId.takeIf { it != ProviderRegistry.LOCAL.id }

    fun isInstalled(spec: LocalModelSpec) = installed.any { it.id == spec.id }

    fun updateBytes(spec: LocalModelSpec): Long? = updates[spec.id]

    val hasUpdates: Boolean get() = updates.isNotEmpty()

    fun percentOf(spec: LocalModelSpec): Int? = downloads[spec.id]?.takeIf { it.error == null }?.percent

    fun hasFailed(spec: LocalModelSpec) = downloads[spec.id]?.error != null

    /** On this phone or on the way to it. */
    val present: List<LocalModelSpec> = catalog.models.filter { isInstalled(it) || percentOf(it) != null }

    fun roleOf(spec: LocalModelSpec) = LocalModelActivation.roleOf(spec, account, spoken, realtime, installed)

    /** Whether choosing [spec] would change nothing. */
    fun isChosen(spec: LocalModelSpec): Boolean {
        val oneShot = LocalModelActivation.modelInUse(account, null, installed)
        return spec.id == oneShot && (!spec.isStreaming || account.realtimeModel == spec.id)
    }

    /**
     * Gets [spec], whose [language] the user was looking for: that one is dictated in from now on. The model is used
     * as soon as it lands, or nobody could try one out without coming back here.
     */
    fun download(spec: LocalModelSpec, language: String?) {
        LocalModelDownloads.clearError(spec.id)
        val replaces = LocalModelActivation.mayReplacePick(
            spec, account, spoken, detecting = activeLanguage == DictateLanguages.DETECT, installed,
        )
        LocalModelDownloads.start(context, spec, chosen = !isInstalled(spec) && replaces)
        addLanguage(language) ?: say(texts.getString(R.string.dictate__local_model_download_background))
    }

    fun cancel(spec: LocalModelSpec) = LocalModelDownloads.cancel(spec.id)

    fun use(spec: LocalModelSpec, language: String?) {
        addLanguage(language)
        scope.launch {
            prefs.dictate.providerAccounts.set(LocalModelActivation.select(prefs.dictate.providerAccounts.get(), spec))
            // A provider that works keeps its place, and the page says that it does (#343).
            if (!LocalModelActivation.canTranscribe(accounts, transcriptionProviderId) { isInstalledId(it) }) dictateHere()
        }
    }

    fun dictateHere() {
        scope.launch { prefs.dictate.transcriptionProviderId.set(ProviderRegistry.LOCAL.id) }
    }

    fun delete(spec: LocalModelSpec) {
        LocalModelManager.delete(context, spec.id)
        scope.launch {
            prefs.dictate.providerAccounts.set(
                LocalModelActivation.afterDelete(prefs.dictate.providerAccounts.get(), spec.id, installed),
            )
        }
        onDeleted()
    }

    private fun isInstalledId(id: String) = installed.any { it.id == id }

    /** Makes [language], a code of the catalog, one of those dictated in. Null where there was nothing to say. */
    private fun addLanguage(language: String?): Unit? {
        val code = SpokenLanguages.codeOf(context, prefs, language ?: return null) ?: return null
        if (SpokenLanguages.isPicked(prefs, code)) return null
        scope.launch { SpokenLanguages.add(prefs, code) }
        say(
            texts.getString(R.string.dictate__local_model_language_added)
                .replace("{language}", DictateLanguages.displayNameOf(language)),
        )
        return Unit
    }

    private fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/** [LocalModelsState] for a page that follows every change of it. The catalog is fetched when the page opens. */
@Composable
internal fun rememberLocalModels(): LocalModelsState {
    val context = LocalContext.current
    val texts = resourcesContext()
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { LocalModelCatalog.refresh() }

    val catalog by LocalModelCatalog.current.collectAsState()
    val downloads by LocalModelDownloads.state.collectAsState()
    val landed by LocalModelDownloads.installedTick.collectAsState()
    var deleted by remember { mutableIntStateOf(0) }
    val installed = remember(catalog, landed, deleted) { LocalModelManager.installed(context) }
    // an update that lands changes the files and not which models are installed
    val updates = remember(installed, landed) {
        installed.associate { it.id to LocalModelManager.updateBytes(context, it) }.filterValues { it > 0 }
    }
    val accounts by prefs.dictate.providerAccounts.collectPrefAsState()
    val providerId by prefs.dictate.transcriptionProviderId.collectPrefAsState()
    val activeLanguage by prefs.dictate.activeInputLanguage.collectPrefAsState()
    val selection by prefs.dictate.inputLanguages.collectPrefAsState()
    val realtime by prefs.dictate.realtimeTranscription.collectPrefAsState()
    return LocalModelsState(
        context = context.applicationContext,
        texts = texts,
        prefs = prefs,
        scope = scope,
        catalog = catalog,
        installed = installed,
        updates = updates,
        downloads = downloads,
        accounts = accounts,
        transcriptionProviderId = providerId,
        activeLanguage = activeLanguage,
        spoken = SpokenLanguages.merge(selection, emptyList()),
        // taking a model for a new language adds that one while the page is open
        own = remember(selection) { SpokenLanguages.of(context, prefs).map { LocalModelLanguages.base(it) }.distinct() },
        realtime = realtime,
        onDeleted = { deleted++ },
    )
}
