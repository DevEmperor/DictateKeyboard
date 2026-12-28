/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.cloud

import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderAccounts
import kotlin.test.Test
import kotlin.test.assertEquals

/** What credit is put to use for by itself: only where nothing works yet. */
class CreditTakeoverTest {

    private val credit = ProviderAccount(providerId = "cloud", apiKey = "token", walletId = "wallet")

    private fun takeover(
        transcriptionId: String,
        rewordingId: String,
        vararg accounts: ProviderAccount,
        duringSetup: Boolean = false,
    ) = CreditTakeover.of(
        accounts = ProviderAccounts((accounts.toList() + credit).associateBy { it.providerId }),
        transcriptionId = transcriptionId,
        rewordingId = rewordingId,
        duringSetup = duringSetup,
    )

    @Test
    fun `a fresh install without any key uses it for both`() {
        assertEquals(CreditTakeover(transcription = true, rewording = true), takeover("openai", "openai"))
    }

    // The reason the halves are asked separately: this used to change nothing at all.
    @Test
    fun `whoever dictates on the phone gets their rewording and keeps the phone`() {
        assertEquals(CreditTakeover(transcription = false, rewording = true), takeover("local", "openai"))
    }

    @Test
    fun `during the setup it also replaces the model the wizard put there`() {
        assertEquals(
            CreditTakeover(transcription = true, rewording = true),
            takeover("local", "openai", duringSetup = true),
        )
    }

    @Test
    fun `a key that works is never moved, for either half`() {
        val groq = ProviderAccount(providerId = "groq", apiKey = "gsk")
        assertEquals(CreditTakeover(transcription = false, rewording = false), takeover("groq", "groq", groq))
        assertEquals(CreditTakeover(transcription = false, rewording = false), takeover("local", "groq", groq))
        assertEquals(CreditTakeover(transcription = true, rewording = false), takeover("openai", "groq", groq))
        assertEquals(
            CreditTakeover(transcription = true, rewording = false),
            takeover("local", "groq", groq, duringSetup = true),
        )
    }

    @Test
    fun `a provider that only transcribes leaves the rewording open`() {
        val soniox = ProviderAccount(providerId = "soniox", apiKey = "key")
        assertEquals(CreditTakeover(transcription = false, rewording = true), takeover("soniox", "openai", soniox))
    }

    // Neither has a key to show for itself, and both work.
    @Test
    fun `a server without a key counts as working`() {
        val server = ProviderAccount(providerId = "custom:abc", customBaseUrl = "http://box.lan:8000/v1/")
        assertEquals(
            CreditTakeover(transcription = false, rewording = false),
            takeover("custom:abc", "custom:abc", server),
        )
        assertEquals(CreditTakeover(transcription = false, rewording = false), takeover("local", "ollama"))
    }

    @Test
    fun `a server that was deleted does not`() {
        assertEquals(CreditTakeover(transcription = true, rewording = true), takeover("custom:gone", "custom:gone"))
    }

    @Test
    fun `credit that is in use already changes nothing`() {
        assertEquals(CreditTakeover(transcription = false, rewording = false), takeover("cloud", "cloud"))
    }
}
