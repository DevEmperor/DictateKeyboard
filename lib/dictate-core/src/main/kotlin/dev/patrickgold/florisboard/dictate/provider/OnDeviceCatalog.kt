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

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * The on-device models on offer, read from `models/on-device-models.json` (#549). The app carries the file as it was
 * at the release and fetches the one in the repository, so that a model can be added, updated or moved without a
 * new version of the app. How to edit it: `docs/on-device-models.md`.
 *
 * What an older version meets in a newer file is left out instead of failing: an entry for an engine it does not
 * have, or one it cannot read. A file of a later [FORMAT] is not read at all.
 */
data class OnDeviceCatalog(
    /** Counts up with every change; the higher one wins ([newer]). */
    val revision: Int,
    /** The day of the last change, as `2027-01-01`. */
    val updated: String,
    val models: List<LocalModelSpec>,
    /** The ids to recommend for a language where the error rates cannot tell ([LocalModelChoice]). */
    val setup: Map<String, List<String>> = emptyMap(),
) {
    /** Every language that one of the models speaks. */
    val languages: List<String> by lazy { models.flatMap { it.languages }.distinct() }

    /**
     * This catalog, or [other] where it is newer. Whatever [other] no longer lists is kept from here: somebody may
     * have the model on the phone, and without its entry could neither use nor delete it.
     */
    fun newer(other: OnDeviceCatalog?): OnDeviceCatalog {
        if (other == null || other.revision <= revision) return this
        val ids = other.models.mapTo(HashSet()) { it.id }
        return other.copy(models = other.models + models.filter { it.id !in ids })
    }

    companion object {
        const val FORMAT = 1

        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Reads a catalog. Throws when it is none, or one of a later [FORMAT]; an entry that cannot be used is left
         * out and reported to [onSkipped] with the reason.
         */
        fun parse(text: String, onSkipped: (id: String, reason: String) -> Unit = { _, _ -> }): OnDeviceCatalog {
            val file = json.decodeFromString<CatalogJson>(text)
            require(file.format == FORMAT) { "catalog format ${file.format}, this version reads $FORMAT" }
            val seen = HashSet<String>()
            val models = file.models.mapNotNull { element ->
                val entry = runCatching { json.decodeFromJsonElement<ModelJson>(element) }.getOrElse {
                    onSkipped("?", it.message.orEmpty())
                    return@mapNotNull null
                }
                runCatching {
                    val spec = spec(entry, file)
                    check(seen.add(spec.id)) { "listed twice" }
                    spec
                }.getOrElse {
                    onSkipped(entry.id, it.message.orEmpty())
                    null
                }
            }
            require(models.isNotEmpty()) { "no usable model in the catalog" }
            return OnDeviceCatalog(file.revision, file.updated, models, file.setup)
        }

        private fun spec(entry: ModelJson, file: CatalogJson): LocalModelSpec {
            // both become names on the phone's storage
            check(SAFE_NAME.matches(entry.id)) { "unusable id" }
            val kind = checkNotNull(LocalModelKind.entries.firstOrNull { it.key == entry.engine }) {
                "needs the engine ${entry.engine}"
            }
            val files = entry.files.map { file(it, it.`as`) } +
                entry.uses.map { name ->
                    val shared = checkNotNull(file.shared[name]) { "no shared file $name" }
                    file(shared, shared.`as`)
                }
            val names = files.map { it.destName }
            check(names.size == names.toSet().size) { "two files of one name" }
            val missing = kind.requiredFiles - names.toSet()
            check(missing.isEmpty()) { "lacks ${missing.joinToString()}" }
            check(entry.languages.isNotEmpty()) { "no languages" }
            val rates = HashMap<String, ErrorRate>()
            for ((id, byLanguage) in entry.errors) {
                val test = checkNotNull(file.tests[id]) { "no test $id" }
                val source = SpeechTest(test.name, test.by, test.url)
                for ((language, percent) in byLanguage) rates[language] = ErrorRate(percent, source)
            }
            return LocalModelSpec(
                id = entry.id,
                displayName = entry.name,
                languages = entry.languages,
                punctuates = entry.punctuation,
                maxSegmentSeconds = entry.maxSeconds,
                files = files,
                kind = kind,
                family = entry.family,
                credit = ModelCredit(entry.credit.author, entry.credit.license, entry.credit.url),
                supersededBy = entry.replacedBy,
                raisesQuietAudio = entry.raiseQuiet,
                trailingSilence = entry.trailingSilence,
                errorRates = rates,
            )
        }

        private fun file(entry: FileJson, name: String): LocalModelFile {
            check(SAFE_NAME.matches(name)) { "unusable file name" }
            check(listOfNotNull(entry.url, entry.mirror).all { it.startsWith("https://") }) { "$name is not on https" }
            check(entry.size > 0) { "$name has no size" }
            check(SHA256.matches(entry.sha256)) { "$name has no sha256" }
            return LocalModelFile(entry.url, name, entry.size, entry.sha256, entry.mirror, entry.gzip)
        }

        private val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
        private val SHA256 = Regex("[0-9a-f]{64}")
    }
}

@Serializable
private data class CatalogJson(
    val format: Int,
    val revision: Int,
    val updated: String = "",
    val tests: Map<String, TestJson> = emptyMap(),
    /** Files that several models bring along, by the name their `uses` lists. */
    val shared: Map<String, FileJson> = emptyMap(),
    val setup: Map<String, List<String>> = emptyMap(),
    /** Read one by one, so that one unreadable entry costs only itself. */
    val models: List<JsonElement>,
)

@Serializable
private data class TestJson(val name: String, val by: String, val url: String? = null)

@Serializable
private data class CreditJson(val author: String, val license: String, val url: String)

@Serializable
private data class FileJson(
    val `as`: String,
    val url: String,
    val mirror: String? = null,
    val size: Long,
    val sha256: String,
    val gzip: Boolean = false,
)

@Serializable
private data class ModelJson(
    val id: String,
    val name: String,
    val engine: String,
    val family: String? = null,
    val languages: List<String>,
    val punctuation: Boolean = false,
    val maxSeconds: Int = 28,
    val raiseQuiet: Boolean = false,
    val trailingSilence: Float = 0f,
    val replacedBy: String? = null,
    val credit: CreditJson,
    /** Test id → language → percent. */
    val errors: Map<String, Map<String, Double>> = emptyMap(),
    val uses: List<String> = emptyList(),
    val files: List<FileJson> = emptyList(),
)
