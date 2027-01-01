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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The catalog of the repository, as the app carries it. */
internal fun bundledCatalog(onSkipped: (String, String) -> Unit = { _, _ -> }): OnDeviceCatalog {
    val directory = File(System.getProperty("user.dir") ?: ".").absoluteFile
    val file = generateSequence(directory) { it.parentFile }.map { File(it, "models/on-device-models.json") }.first { it.isFile }
    return OnDeviceCatalog.parse(file.readText(), onSkipped)
}

class OnDeviceCatalogTest {
    private val sha = "a".repeat(64)

    private fun file(name: String, url: String = "https://example.org/$name", size: Int = 5, sha256: String = sha) =
        """{"as": "$name", "url": "$url", "size": $size, "sha256": "$sha256"}"""

    private fun model(
        id: String,
        engine: String = "sense-voice",
        files: String = file("model.onnx") + "," + file("tokens.txt"),
        more: String = "",
    ) = """{"id": "$id", "name": "$id", "engine": "$engine", "languages": ["de"], $more
        "credit": {"author": "a", "license": "b", "url": "https://example.org"}, "files": [$files]}"""

    private fun catalog(vararg models: String, revision: Int = 1, format: Int = 1, more: String = "") =
        """{"format": $format, "revision": $revision, "updated": "2027-01-01", $more "models": [${models.joinToString()}]}"""

    private fun skippedOf(vararg models: String): Map<String, String> {
        val skipped = HashMap<String, String>()
        val parsed = OnDeviceCatalog.parse(catalog(model("good"), *models)) { id, reason -> skipped[id] = reason }
        assertEquals(listOf("good"), parsed.models.map { it.id })
        return skipped
    }

    @Test
    fun `nothing in the repository's catalog is skipped`() {
        val catalog = bundledCatalog { id, reason -> error("$id: $reason") }
        assertTrue(catalog.models.size >= 60)
        for ((language, ids) in catalog.setup) {
            for (id in ids) {
                val spec = assertNotNull(catalog.models.firstOrNull { it.id == id }, "$id, to be recommended for $language")
                assertTrue(spec.speaks(language))
            }
        }
        for (spec in catalog.models) {
            spec.supersededBy?.let { id -> assertTrue(catalog.models.any { it.id == id }, "${spec.id} is replaced by $id") }
            val unknown = spec.errorRates.keys - spec.languages.toSet()
            assertTrue(unknown.isEmpty(), "${spec.id} has error rates for $unknown, which it does not speak")
            assertTrue(spec.errorRates.values.all { it.percent > 0 }, spec.id)
        }
    }

    @Test
    fun `an entry this version cannot use costs only itself`() {
        assertEquals(
            setOf("newer", "short", "insecure", "unhashed", "../up", "twice-the-file", "empty"),
            skippedOf(
                model("newer", engine = "not-invented-yet"),
                model("short", files = file("model.onnx")),
                model("insecure", files = file("model.onnx", url = "http://example.org/m") + "," + file("tokens.txt")),
                model("unhashed", files = file("model.onnx", sha256 = "abc") + "," + file("tokens.txt")),
                model("../up"),
                model("twice-the-file", files = listOf("model.onnx", "model.onnx", "tokens.txt").joinToString { file(it) }),
                model("empty", files = file("model.onnx", size = 0) + "," + file("tokens.txt")),
            ).keys,
        )
        assertEquals("listed twice", skippedOf(model("good"))["good"])
        assertEquals(setOf("?"), skippedOf("""{"no": "model"}""").keys)
        assertTrue("languages" in skippedOf(model("mute").replace("[\"de\"]", "[]")).getValue("mute"))
    }

    @Test
    fun `a file name cannot lead out of the model's directory`() {
        val files = listOf("model.onnx", "tokens.txt", "../../shared_prefs/x").joinToString { file(it) }
        assertEquals(setOf("sly"), skippedOf(model("sly", files = files)).keys)
    }

    @Test
    fun `what a newer app adds to an entry does not get in the way`() {
        val parsed = OnDeviceCatalog.parse(catalog(model("m", more = """"colour": "blue", "errors": {},""")))
        assertEquals("m", parsed.models.single().id)
    }

    @Test
    fun `a file in another format, or without a model, is no catalog`() {
        assertFailsWith<IllegalArgumentException> { OnDeviceCatalog.parse(catalog(model("m"), format = 2)) }
        assertFailsWith<IllegalArgumentException> { OnDeviceCatalog.parse(catalog(model("m", engine = "x"))) }
        assertFailsWith<Exception> { OnDeviceCatalog.parse("<html>404</html>") }
    }

    @Test
    fun `shared files and tests are looked up`() {
        val more = """"shared": {"words": ${file("tokens.txt")}}, "tests": {"t": {"name": "FLEURS", "by": "us"}},"""
        val entry = model("m", files = file("model.onnx"), more = """"uses": ["words"], "errors": {"t": {"de": 4.5}},""")
        val spec = OnDeviceCatalog.parse(catalog(entry, more = more)).models.single()
        assertEquals(listOf("model.onnx", "tokens.txt"), spec.files.map { it.destName })
        assertEquals(ErrorRate(4.5, SpeechTest("FLEURS", "us")), spec.errorRate("de-DE"))
        assertNull(spec.errorRate("en"))
        assertEquals(10, spec.totalBytes)
    }

    @Test
    fun `the newer catalog wins and takes no model away`() {
        val old = OnDeviceCatalog.parse(catalog(model("a"), model("b"), revision = 3))
        val new = OnDeviceCatalog.parse(catalog(model("c"), model("a"), revision = 4))
        assertEquals(listOf("c", "a", "b"), old.newer(new).models.map { it.id })
        assertSame(new, new.newer(old))
        assertSame(old, old.newer(old.copy()))
        assertSame(old, old.newer(null))
    }

    @Test
    fun `a changed file is a new version, a moved one is not`() {
        val before = OnDeviceCatalog.parse(catalog(model("m"))).models.single()
        val moved = before.copy(files = before.files.map { it.copy(url = "https://elsewhere.org/x") })
        val changed = before.copy(files = before.files.map { it.copy(sha256 = "b".repeat(64)) })
        assertEquals(before.version, moved.version)
        assertTrue(before.version != changed.version)
    }

    @Test
    fun `codes of one language are one`() {
        assertContentEquals(
            listOf("zh", "pt", "he", "id", "no", "nn", "fil", "jv"),
            listOf("zh_TW", "pt-BR", "iw", "in", "nb-NO", "nn", "tl", "jw").map { LocalModelLanguages.base(it) },
        )
    }
}
