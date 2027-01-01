/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

/**
 * What a downloaded on-device model is used for, once it has landed.
 *
 * Several hundred megabytes take minutes, so the dialog a download was started from is usually closed by
 * then, and only that dialog used to select the model. The settings went on saying "No model downloaded
 * yet" with the model on disk. A fresh install points at OpenAI without a key, so for someone who had
 * skipped the setup wizard every tap on the mic said "No API key set", too.
 *
 * Two answers, both of which only fill a gap:
 *  - the model is selected for the on-device engine when nothing usable is selected there;
 *  - the on-device engine becomes the transcription provider while no provider could transcribe at all.
 *
 * A provider that works is never replaced. That is what #343 was narrowed for: a second model downloaded
 * months later must not move a working setup, quietly, on a screen the user may not look at again.
 *
 * Answered here rather than in the screens so the rules can be tested without Android.
 */
object LocalModelActivation {

    /** The keyring to store, and whether the on-device engine becomes the transcription provider with it. */
    data class Change(val accounts: ProviderAccounts, val takesOver: Boolean)

    /**
     * Whether [providerId] could transcribe right now: its credential is there, or it needs none, or for
     * the on-device engine one of its two models is on disk (the dictation path falls back from the
     * one-shot to the live one).
     */
    fun canTranscribe(
        accounts: ProviderAccounts,
        providerId: String,
        isModelInstalled: (String) -> Boolean,
    ): Boolean {
        if (providerId == ProviderRegistry.LOCAL.id) {
            return ProviderListing.isSetUp(ProviderRegistry.LOCAL, accounts, isModelInstalled)
        }
        val account = accounts.getOrEmpty(providerId)
        return account.hasKey || !account.requiresCredential
    }

    /**
     * The model that reads a finished recording in [language] on the phone, [account] being the on-device one and a
     * null language one that is left to the model.
     *
     * It holds two picks (#233), and someone who only has the live model still records in one go: with real-time
     * off, from the floating button, from a shared file, from the watch. All of those then use the live one, rather
     * than reporting that no model is there. The one-shot pick is the answer when nothing is on disk, being the
     * one an error message should name.
     *
     * A pick that does not speak the language gives way to one of [installed] that does ([LocalModelChoice]).
     */
    fun modelInUse(account: ProviderAccount, language: String?, installed: List<LocalModelSpec>): String {
        val oneShot = account.transcriptionModel.ifBlank { ProviderRegistry.LOCAL.defaultTranscriptionModel.orEmpty() }
        val picked = installed.firstOrNull { it.id == oneShot }
            ?: installed.firstOrNull { it.id == account.realtimeModel }
            ?: installed.firstOrNull()
            ?: return oneShot
        return LocalModelChoice.forLanguage(picked, installed, language)?.id ?: oneShot
    }

    /**
     * The model that writes along while somebody speaks [language], by [modelInUse]'s rule among the models that can,
     * or null where none of them speaks it: then the one-shot model writes it in one go, which beats writing it
     * wrong. The one-shot pick counts, too: a live model could once only be picked there.
     */
    fun liveModelInUse(account: ProviderAccount, language: String?, installed: List<LocalModelSpec>): String? {
        val live = installed.filter { it.isStreaming }
        val picked = live.firstOrNull { it.id == account.realtimeModel }
            ?: live.firstOrNull { it.id == account.transcriptionModel }
            ?: live.firstOrNull()
        return LocalModelChoice.forLanguage(picked, live, language)?.takeIf { language == null || it.speaks(language) }?.id
    }

    /**
     * What an installed model does at the moment: it is the one [picked], or takes over from it for [languages], or
     * only writes the [live] text. None of it for a model that just lies there.
     */
    data class Role(val picked: Boolean = false, val languages: List<String> = emptyList(), val live: Boolean = false)

    /** The [Role] of [spec] for somebody who dictates in [spoken], with real-time transcription on if [realtime]. */
    fun roleOf(
        spec: LocalModelSpec,
        account: ProviderAccount,
        spoken: List<String>,
        realtime: Boolean,
        installed: List<LocalModelSpec>,
    ) = Role(
        picked = modelInUse(account, null, installed) == spec.id,
        languages = spoken.filter { modelInUse(account, it, installed) == spec.id },
        live = realtime && (spoken + null).any { liveModelInUse(account, it, installed) == spec.id },
    )

    /**
     * Whether [spec] may become the pick without being asked to, having just been downloaded. Not where that takes
     * a language away: on "detect automatically" the pick hears everything, and a Polish model in the place of one
     * for Polish and German would leave the German out. TinyASR's packs find the right one among them by themselves.
     */
    fun mayReplacePick(
        spec: LocalModelSpec,
        account: ProviderAccount,
        spoken: List<String>,
        detecting: Boolean,
        installed: List<LocalModelSpec>,
    ): Boolean {
        val picked = installed.firstOrNull { it.id == modelInUse(account, null, installed) }
        if (!detecting || picked == null) return true
        if (picked.kind == LocalModelKind.TINY_ASR && spec.kind == LocalModelKind.TINY_ASR) return true
        return spoken.all { !picked.speaks(it) || spec.speaks(it) }
    }

    /** The keyring once [modelId] is gone: what it was picked for goes to one of those still [installed]. */
    fun afterDelete(accounts: ProviderAccounts, modelId: String, installed: List<LocalModelSpec>): ProviderAccounts {
        val left = installed.filter { it.id != modelId }
        fun ProviderAccount.without(): ProviderAccount = copy(
            transcriptionModel = if (transcriptionModel == modelId) left.firstOrNull()?.id.orEmpty() else transcriptionModel,
            realtimeModel = if (realtimeModel == modelId) left.firstOrNull { it.isStreaming }?.id.orEmpty() else realtimeModel,
        )
        return accounts.edit(ProviderRegistry.LOCAL.id) { it.without() }
    }

    /**
     * What changes now that [modelId] has been downloaded, or null when everything stays as it is.
     * [isModelInstalled] answers for the models that were there before it.
     *
     * A one-shot and a live model are selected side by side, so each only looks at its own slot. An id that
     * is not a transcription model changes nothing: Smart Turn is downloaded the same way and transcribes
     * nothing.
     *
     * [chosen] is the setup wizard's: there the model was picked to be the one that transcribes on this phone,
     * so it takes its slot from the model before it. That has to be settled here, when it lands, because the
     * wizard no longer waits for it and is usually over by then. It still does not displace a provider that
     * works: someone who typed in a key while the download ran decided later than this.
     *
     * Except for [insteadOf], the provider that worked when the model was picked. Whoever had one and then said
     * "on my phone" meant instead of it, and it steps aside unless it has been replaced since.
     */
    fun afterDownload(
        modelId: String,
        accounts: ProviderAccounts,
        activeProviderId: String,
        chosen: Boolean = false,
        insteadOf: String? = null,
        isModelInstalled: (String) -> Boolean,
    ): Change? {
        val spec = LocalModelCatalog.byId(modelId) ?: return null
        val takesOver = !canTranscribe(accounts, activeProviderId, isModelInstalled) ||
            (activeProviderId == insteadOf && activeProviderId != ProviderRegistry.LOCAL.id)
        val account = accounts.getOrEmpty(ProviderRegistry.LOCAL.id)
        val selected = if (spec.isStreaming) {
            account.realtimeModel
        } else {
            // A blank one-shot pick is the preset's default, as it is when dictating.
            account.transcriptionModel.ifBlank { ProviderRegistry.LOCAL.defaultTranscriptionModel.orEmpty() }
        }
        if (!chosen && !takesOver && selected.isNotBlank() && isModelInstalled(selected)) return null
        return Change(if (chosen) select(accounts, spec) else fill(accounts, spec), takesOver)
    }

    /** Puts [spec] into the slot of its own kind. */
    private fun fill(accounts: ProviderAccounts, spec: LocalModelSpec) = accounts.edit(ProviderRegistry.LOCAL.id) {
        if (spec.isStreaming) it.copy(realtimeModel = spec.id) else it.copy(transcriptionModel = spec.id)
    }

    /**
     * Makes [spec] *the* model on this phone, which is what picking it in the setup means. A live one takes both
     * slots: in its own alone, a one-shot model from before would go on reading everything that is not live.
     */
    fun select(accounts: ProviderAccounts, spec: LocalModelSpec): ProviderAccounts =
        fill(accounts, spec).edit(ProviderRegistry.LOCAL.id) { it.copy(transcriptionModel = spec.id) }
}
