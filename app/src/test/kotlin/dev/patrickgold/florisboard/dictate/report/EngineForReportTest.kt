/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.report

import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a provider is named in a problem report (issue #541). */
class EngineForReportTest {

    @Test
    fun aServerOfTheUsersOwnStaysUnnamed() {
        val account = ProviderAccount(
            providerId = "custom:1", displayName = "Attic Box", apiKey = "sk-secret-key-123456",
            customBaseUrl = "https://box.example.org/v1", transcriptionModel = "models/whisper-large-v3",
        )
        check(account.isCustom)
        assertEquals("own server, whisper-large-v3", engineForReport(account, account.transcriptionModel))
    }

    @Test
    fun aProviderIsNamedWithoutTheAddressItWasGiven() {
        // Ollama is a provider of the app's list, but at an address of the user's own.
        val account = ProviderAccount(providerId = "ollama", customBaseUrl = "http://192.168.178.20:11434/v1")
        val name = ProviderRegistry.byId("ollama")!!.displayName
        assertEquals("$name, llama3.2:latest", engineForReport(account, "llama3.2:latest"))
    }
}
