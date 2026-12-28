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

    private fun afterDownload(
        modelId: String,
        accounts: ProviderAccounts = accountsOf(),
        active: String = openai,
        isInstalled: (String) -> Boolean = installed(),
    ) = LocalModelActivation.afterDownload(modelId, accounts, active, isInstalled)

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
    fun `the model in use is the one-shot one, or the live one where that is all there is`() {
        val account = ProviderAccount(providerId = local, transcriptionModel = batch, realtimeModel = live)
        assertEquals(batch, LocalModelActivation.modelInUse(account, installed(batch, live)))
        assertEquals(live, LocalModelActivation.modelInUse(account, installed(live)))
        assertEquals(batch, LocalModelActivation.modelInUse(account, installed()))
        val default = ProviderRegistry.LOCAL.defaultTranscriptionModel
        assertEquals(default, LocalModelActivation.modelInUse(ProviderAccount(providerId = local), installed()))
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
        val groq = ProviderAccount(providerId = ProviderRegistry.GROQ.id, apiKey = "gsk_x")
        val change = assertNotNull(afterDownload(batch, accountsOf(groq)))
        assertTrue(change.takesOver)
        assertEquals(groq, change.accounts[groq.providerId])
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
