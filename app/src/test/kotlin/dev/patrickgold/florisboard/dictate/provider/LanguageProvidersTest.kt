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

import dev.patrickgold.florisboard.dictate.DictateLanguages
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Which provider transcribes which language (issue #541). */
class LanguageProvidersTest {

    private val local = ProviderRegistry.LOCAL.id
    private val groq = ProviderRegistry.GROQ.id
    private val openai = ProviderRegistry.OPENAI.id
    private val home = "custom:home"

    private fun providers(
        raw: String,
        mainId: String = openai,
        setUp: Collection<String> = listOf(local, openai, groq, home),
    ) = LanguageProviders(LanguageProviders.parse(raw), mainId) { setUp }

    @Test
    fun `a language goes to its own provider and every other one to the active provider`() {
        val providers = providers("de=$groq,hi=$home")
        assertEquals(groq, providers.idFor("de"))
        assertEquals(home, providers.idFor("hi"))
        assertEquals(openai, providers.idFor("en"))
        assertNull(providers.ownIdFor("en"))
    }

    @Test
    fun `without a pick everything goes to the active provider, and nothing looks for what is set up`() {
        val providers = LanguageProviders(LanguageProviders.parse(""), openai) { error("asked") }
        assertEquals(openai, providers.idFor("de"))
        assertEquals(listOf(openai), providers.idsInUse(listOf("de", "en")))
        assertEquals(emptyMap(), providers.namesFor(listOf("de", "en"), ProviderAccounts.Empty))
    }

    @Test
    fun `auto-detect never has a provider of its own`() {
        assertEquals(openai, providers("${DictateLanguages.DETECT}=$groq").idFor(DictateLanguages.DETECT))
    }

    @Test
    fun `a pick stands down while its provider is not set up, and comes back with it`() {
        val raw = "de=$groq"
        assertEquals(openai, providers(raw, setUp = listOf(openai)).idFor("de"))
        assertEquals(groq, providers(raw).idFor("de"))
    }

    @Test
    fun `a language pinned to the active provider stays there when the active one changes`() {
        assertEquals(openai, providers("de=$openai").ownIdFor("de"))
        assertEquals(openai, providers("de=$openai", mainId = groq).idFor("de"))
    }

    @Test
    fun `a region is a language of its own`() {
        val providers = providers("zh-TW=$groq")
        assertEquals(groq, providers.idFor("zh-TW"))
        assertEquals(openai, providers.idFor("zh-CN"))
    }

    @Test
    fun `the providers in use name the active one first and each only once`() {
        val providers = providers("de=$groq,hi=$groq,fr=$openai")
        assertEquals(listOf(openai, groq), providers.idsInUse(listOf("detect", "de", "hi", "fr")))
        // Only for the languages asked about: a pick for one the user no longer dictates in is not in use.
        assertEquals(listOf(openai), providers.idsInUse(listOf("en", "fr")))
    }

    @Test
    fun `a list of languages names every provider once one of them differs`() {
        val accounts = ProviderAccounts(mapOf(home to ProviderAccount(home, displayName = "Home server")))
        assertEquals(
            mapOf("detect" to "OpenAI", "de" to "Home server", "en" to "OpenAI"),
            providers("de=$home").namesFor(listOf("detect", "de", "en"), accounts),
        )
        assertEquals(emptyMap(), providers("de=$home").namesFor(listOf("detect", "en"), accounts))
    }

    @Test
    fun `a pick is stored, replaced and taken back without touching the others`() {
        val first = LanguageProviders.with("", "de", groq)
        assertEquals("de=$groq", first)
        val second = LanguageProviders.with(first, "hi", home)
        assertEquals(mapOf("de" to groq, "hi" to home), LanguageProviders.parse(second))
        assertEquals(mapOf("de" to local, "hi" to home), LanguageProviders.parse(LanguageProviders.with(second, "de", local)))
        assertEquals("hi=$home", LanguageProviders.with(second, "de", null))
        assertEquals("", LanguageProviders.with("de=$groq", "de", ""))
    }

    @Test
    fun `what is not a pair is left out`() {
        assertEquals(mapOf("de" to groq), LanguageProviders.parse(" de = $groq ,,hi=,=$openai,fr"))
    }

    /**
     * The point of having one place to ask: a path that reads the active provider by itself sends a language
     * with a provider of its own to the wrong one, and nothing on the screen says so. What may still read it
     * is about the active provider as such, not about a dictation.
     */
    @Test
    fun `nothing that transcribes reads the active provider past the language`() {
        var root: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val suffix = "src/main/kotlin/dev/patrickgold/florisboard"
        val sources = generateSequence(root) { it.parentFile }
            .flatMap { sequenceOf(File(it, "app/$suffix"), File(it, suffix)) }
            .first { it.isDirectory }
        val allowed = setOf("ActiveTranscription.kt", "DictateCloud.kt", "LocalModelDownloads.kt", "DictateLegacyMigrator.kt")
        val reads = Regex("""transcriptionProviderId\s*\.get\(\)""")
        val offenders = listOf("dictate", "ime")
            .flatMap { dir -> File(sources, dir).walkTopDown().filter { it.extension == "kt" }.toList() }
        // A guard against the scan finding nothing and so passing on nothing.
        assertTrue(offenders.any { it.name in allowed && reads.containsMatchIn(it.readText()) })
        assertEquals(
            emptyList(),
            offenders.filter { it.name !in allowed && reads.containsMatchIn(it.readText()) }.map { it.name },
        )
    }
}
