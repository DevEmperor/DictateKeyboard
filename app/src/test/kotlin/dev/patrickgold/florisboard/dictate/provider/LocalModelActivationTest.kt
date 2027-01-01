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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A downloaded model fills the gap when nothing can transcribe, and never takes a working setup's place. */
class LocalModelActivationTest {

    private val local = ProviderRegistry.LOCAL.id
    private val openai = ProviderRegistry.OPENAI.id
    private val batch = LocalModelCatalog.all.first { !it.isStreaming }.id
    private val otherBatch = LocalModelCatalog.all.last { !it.isStreaming }.id
    private val live = LocalModelCatalog.all.first { it.isStreaming }.id

    private fun accountsOf(vararg accounts: ProviderAccount) =
        ProviderAccounts(accounts.associateBy { it.providerId })

    private fun installed(vararg modelIds: String): (String) -> Boolean = { it in modelIds }

    private val openAiWithKey = ProviderAccount(providerId = openai, apiKey = "sk-x")
    private val groqWithKey = ProviderAccount(providerId = ProviderRegistry.GROQ.id, apiKey = "gsk_x")

    private fun afterDownload(
        modelId: String,
        accounts: ProviderAccounts = accountsOf(),
        active: String = openai,
        isInstalled: (String) -> Boolean = installed(),
        chosen: Boolean = false,
        insteadOf: String? = null,
    ) = LocalModelActivation.afterDownload(modelId, accounts, active, chosen, insteadOf, isInstalled)

    @Test
    fun `on a fresh install the first model is selected and transcribes`() {
        val change = assertNotNull(afterDownload(batch))
        assertTrue(change.takesOver)
        assertEquals(batch, change.accounts.getOrEmpty(local).transcriptionModel)
    }

    @Test
    fun `a live model goes into its own slot`() {
        val change = assertNotNull(afterDownload(live))
        assertTrue(change.takesOver)
        assertEquals(live, change.accounts.getOrEmpty(local).realtimeModel)
        assertEquals("", change.accounts.getOrEmpty(local).transcriptionModel)
    }

    @Test
    fun `beside a provider with a key the model is selected, but does not take over`() {
        val change = assertNotNull(afterDownload(batch, accountsOf(openAiWithKey)))
        assertFalse(change.takesOver)
        assertEquals(batch, change.accounts.getOrEmpty(local).transcriptionModel)
        assertEquals(openAiWithKey, change.accounts[openai])
    }

    @Test
    fun `a keyless server of the user's own does not lose its place either`() {
        val id = ProviderAccount.newCustomId()
        val account = ProviderAccount(providerId = id, customBaseUrl = "http://192.168.1.5:8000/v1/")
        assertFalse(assertNotNull(afterDownload(batch, accountsOf(account), active = id)).takesOver)
    }

    @Test
    fun `Dictate Cloud keeps its place with credit on the device, not without`() {
        val cloud = ProviderRegistry.CLOUD.id
        assertTrue(assertNotNull(afterDownload(batch, active = cloud)).takesOver)
        val withCredit = accountsOf(ProviderAccount(providerId = cloud, apiKey = "token"))
        assertFalse(assertNotNull(afterDownload(batch, withCredit, cloud)).takesOver)
    }

    @Test
    fun `a second model does not replace the selected one`() {
        val picked = ProviderAccount(providerId = local, transcriptionModel = otherBatch)
        assertNull(afterDownload(batch, accountsOf(picked), local, installed(otherBatch)))
        assertNull(afterDownload(batch, accountsOf(picked, openAiWithKey), openai, installed(otherBatch)))
    }

    @Test
    fun `a second model chosen in the setup replaces the first one, but no working provider`() {
        val picked = ProviderAccount(providerId = local, transcriptionModel = otherBatch)
        val change = assertNotNull(
            afterDownload(batch, accountsOf(picked), local, installed(otherBatch), chosen = true),
        )
        assertEquals(batch, change.accounts.getOrEmpty(local).transcriptionModel)
        val besideOpenAi = assertNotNull(
            afterDownload(batch, accountsOf(picked, openAiWithKey), openai, installed(otherBatch), chosen = true),
        )
        assertFalse(besideOpenAi.takesOver)
        assertNull(afterDownload(LocalModelCatalog.SMART_TURN_ID, chosen = true))
    }

    @Test
    fun `the phone picked over a working provider takes its place, unless that has changed since`() {
        fun landed(active: String) = assertNotNull(
            afterDownload(batch, accountsOf(openAiWithKey, groqWithKey), active, chosen = true, insteadOf = openai),
        )
        assertTrue(landed(active = openai).takesOver)
        assertFalse(landed(active = groqWithKey.providerId).takesOver)
    }

    @Test
    fun `a live model chosen in the setup reads everything, not just what is live`() {
        val before = accountsOf(ProviderAccount(providerId = local, transcriptionModel = batch))
        val account = assertNotNull(afterDownload(live, before, local, installed(batch), chosen = true))
            .accounts.getOrEmpty(local)
        assertEquals(live, account.realtimeModel)
        assertEquals(live, LocalModelActivation.modelInUse(account, null, specs(batch, live)))
    }

    private fun specs(vararg modelIds: String) = modelIds.map { assertNotNull(LocalModelCatalog.byId(it), it) }

    @Test
    fun `the model in use is the one-shot one, or the live one where that is all there is`() {
        val account = ProviderAccount(providerId = local, transcriptionModel = batch, realtimeModel = live)
        fun inUse(vararg installed: String) = LocalModelActivation.modelInUse(account, null, specs(*installed))
        assertEquals(batch, inUse(batch, live))
        assertEquals(live, inUse(live))
        assertEquals(batch, inUse())
        assertEquals(otherBatch, inUse(otherBatch))
        val default = ProviderRegistry.LOCAL.defaultTranscriptionModel
        assertEquals(default, LocalModelActivation.modelInUse(ProviderAccount(providerId = local), null, emptyList()))
    }

    private val german = "fastconformer-de"
    private val polish = "tinyasr-pl-cs-sk"
    private val european = "parakeet-ultra"
    private val germanPick = ProviderAccount(providerId = local, transcriptionModel = german)

    @Test
    fun `a language the picked model does not speak goes to one that does`() {
        val installed = specs(german, polish)
        assertEquals(german, LocalModelActivation.modelInUse(germanPick, "de", installed))
        assertEquals(polish, LocalModelActivation.modelInUse(germanPick, "pl", installed))
        assertEquals(german, LocalModelActivation.modelInUse(germanPick, "ja", installed))
        assertEquals(european, LocalModelActivation.modelInUse(germanPick, "fr", installed + specs(european)))
    }

    @Test
    fun `live text only comes from a model that speaks the language`() {
        val installed = specs(german, polish)
        assertEquals(polish, LocalModelActivation.liveModelInUse(germanPick, "pl", installed))
        assertNull(LocalModelActivation.liveModelInUse(germanPick, "de", installed))
        assertNull(LocalModelActivation.liveModelInUse(germanPick, null, specs(german)))
        val both = germanPick.copy(realtimeModel = "tinyasr-fr-de")
        assertEquals("tinyasr-fr-de", LocalModelActivation.liveModelInUse(both, null, specs(german, polish, "tinyasr-fr-de")))
    }

    @Test
    fun `every installed model is shown with what it does`() {
        val installed = specs(german, polish, european)
        fun role(id: String, realtime: Boolean = false) =
            LocalModelActivation.roleOf(specs(id).single(), germanPick, listOf("de", "pl"), realtime, installed)
        assertEquals(LocalModelActivation.Role(picked = true, languages = listOf("de")), role(german))
        // Ultra writes Polish with fewer mistakes than TinyASR
        assertEquals(LocalModelActivation.Role(languages = listOf("pl")), role(european))
        assertEquals(LocalModelActivation.Role(), role(polish))
        assertEquals(LocalModelActivation.Role(live = true), role(polish, realtime = true))
    }

    @Test
    fun `a download does not take a language away from somebody who lets it be detected`() {
        val installed = specs(european)
        val pick = ProviderAccount(providerId = local, transcriptionModel = european)
        fun may(id: String, detecting: Boolean, account: ProviderAccount = pick, on: List<LocalModelSpec> = installed) =
            LocalModelActivation.mayReplacePick(specs(id).single(), account, listOf("de", "pl"), detecting, on)
        assertFalse(may(polish, detecting = true))
        assertTrue(may(polish, detecting = false))
        assertTrue(may("fluid-speech-pro", detecting = true))
        assertTrue(may(polish, detecting = true, on = emptyList()))
        // TinyASR's packs find the right one among them
        val tiny = ProviderAccount(providerId = local, transcriptionModel = "tinyasr-fr-de")
        assertTrue(may(polish, detecting = true, account = tiny, on = specs("tinyasr-fr-de")))
    }

    @Test
    fun `a deleted model hands its place to one that is left`() {
        val before = accountsOf(ProviderAccount(providerId = local, transcriptionModel = polish, realtimeModel = polish))
        fun after(vararg installed: String) =
            LocalModelActivation.afterDelete(before, polish, specs(*installed)).getOrEmpty(local)
        assertEquals(german, after(polish, german).transcriptionModel)
        assertEquals("", after(polish, german).realtimeModel)
        assertEquals("tinyasr-fr-de", after(german, "tinyasr-fr-de").realtimeModel)
        assertEquals("", after(polish).transcriptionModel)
        assertEquals(before, LocalModelActivation.afterDelete(before, european, specs(polish)))
    }

    @Test
    fun `a blank pick counts as the default model when that is on disk`() {
        val default = ProviderRegistry.LOCAL.defaultTranscriptionModel!!
        val other = LocalModelCatalog.all.first { !it.isStreaming && it.id != default }.id
        assertNull(afterDownload(other, accountsOf(), local, installed(default)))
    }

    @Test
    fun `a one-shot and a live model stand side by side`() {
        val liveOnly = accountsOf(ProviderAccount(providerId = local, realtimeModel = live))
        val change = assertNotNull(afterDownload(batch, liveOnly, local, installed(live)))
        assertFalse(change.takesOver)
        assertEquals(batch, change.accounts.getOrEmpty(local).transcriptionModel)
        assertEquals(live, change.accounts.getOrEmpty(local).realtimeModel)
    }

    @Test
    fun `on-device with its model deleted takes the new one`() {
        val gone = accountsOf(ProviderAccount(providerId = local, transcriptionModel = otherBatch))
        val change = assertNotNull(afterDownload(batch, gone, local, installed()))
        assertEquals(batch, change.accounts.getOrEmpty(local).transcriptionModel)
    }

    @Test
    fun `a key on a provider that is not active does not count`() {
        val change = assertNotNull(afterDownload(batch, accountsOf(groqWithKey)))
        assertTrue(change.takesOver)
        assertEquals(groqWithKey, change.accounts[groqWithKey.providerId])
    }

    @Test
    fun `Smart Turn is no transcription model and changes nothing`() {
        assertNull(afterDownload(LocalModelCatalog.SMART_TURN_ID))
    }

    @Test
    fun `what can transcribe`() {
        assertFalse(LocalModelActivation.canTranscribe(accountsOf(), openai, installed()))
        assertTrue(LocalModelActivation.canTranscribe(accountsOf(openAiWithKey), openai, installed()))
        assertFalse(LocalModelActivation.canTranscribe(accountsOf(), local, installed()))
        val picked = accountsOf(ProviderAccount(providerId = local, transcriptionModel = batch))
        assertTrue(LocalModelActivation.canTranscribe(picked, local, installed(batch)))
    }
}
