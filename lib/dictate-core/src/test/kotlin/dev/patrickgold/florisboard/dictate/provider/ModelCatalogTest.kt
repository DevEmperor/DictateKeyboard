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

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.LocalDate

/**
 * The model catalog against the presets, and against itself.
 *
 * The presets' curated lists are made from the catalog, but their defaults are still named in the presets,
 * and a default the catalog does not know is exactly the drift the catalog is there to end. So every id a
 * preset offers, its default included, must have an entry here with the role it is offered for.
 */
class ModelCatalogTest : FunSpec({

    // Their models are the user's: a local server, the on-device engine.
    val userModels = setOf(ProviderRegistry.OLLAMA.id, ProviderRegistry.LOCAL.id)
    val presets = ProviderRegistry.presets.filter { it.id !in userModels }

    test("every shipped provider has an entry, apart from those whose models are the user's") {
        presets.map { it.id }.filter { it !in ModelCatalog.providerIds }.shouldBeEmpty()
        (ModelCatalog.providerIds - ProviderRegistry.presets.map { it.id }.toSet()).shouldBeEmpty()
    }

    test("every model a preset offers has an entry with the role it is offered for") {
        for (preset in presets) {
            val offered = listOf(
                ModelRole.CHAT to preset.curatedChatModels + listOfNotNull(preset.defaultChatModel),
                ModelRole.TRANSCRIPTION to preset.curatedTranscriptionModels + listOfNotNull(preset.defaultTranscriptionModel),
                ModelRole.REALTIME to preset.curatedRealtimeModels + listOfNotNull(preset.defaultRealtimeModel),
            )
            for ((role, ids) in offered) {
                for (id in ids.distinct()) {
                    withClue("${preset.id} offers $id for $role") {
                        val spec = ModelCatalog.spec(preset.id, id)
                        spec shouldNotBe null
                        spec!!.roles shouldContain role
                    }
                }
            }
        }
    }

    test("a preset's curated lists are the catalog's models for that role, in catalog order") {
        for (preset in presets) {
            withClue(preset.id) {
                preset.curatedChatModels shouldBe ModelCatalog.idsOf(preset.id, ModelRole.CHAT)
                preset.curatedTranscriptionModels shouldBe ModelCatalog.idsOf(preset.id, ModelRole.TRANSCRIPTION)
                preset.curatedRealtimeModels shouldBe ModelCatalog.idsOf(preset.id, ModelRole.REALTIME)
            }
        }
    }

    test("a default stays first where it was first, so the picker opens on it") {
        ProviderRegistry.GEMINI.curatedTranscriptionModels.first() shouldBe ProviderRegistry.GEMINI.defaultTranscriptionModel
        ProviderRegistry.OPENAI.curatedRealtimeModels.first() shouldBe ProviderRegistry.OPENAI.defaultRealtimeModel
        ProviderRegistry.OPENAI.curatedChatModels.first() shouldBe ProviderRegistry.OPENAI.defaultChatModel
    }

    test("no id or alias appears twice for a provider") {
        for (id in ModelCatalog.providerIds) {
            val names = ModelCatalog.modelsOf(id).flatMap { listOf(it.id) + it.aliases }
            withClue(id) { names.groupBy { it }.filterValues { it.size > 1 }.keys.shouldBeEmpty() }
        }
    }

    test("reasoning values are distinct words of the scale, least thinking first") {
        for (id in ModelCatalog.providerIds) {
            for (spec in ModelCatalog.modelsOf(id)) {
                val reasoning = spec.reasoning ?: continue
                withClue("$id ${spec.id}") {
                    reasoning.values.isEmpty() shouldBe false
                    val positions = reasoning.values.map { ReasoningSpec.SCALE.indexOf(it) }
                    positions.filter { it < 0 }.shouldBeEmpty()
                    positions shouldBe positions.sorted().distinct()
                    reasoning.whenOmitted?.let { reasoning.values shouldContain it }
                }
            }
        }
    }

    test("only a chat model has a reasoning setting") {
        for (id in ModelCatalog.providerIds) {
            ModelCatalog.modelsOf(id).filter { it.reasoning != null && ModelRole.CHAT !in it.roles }
                .map { it.id }.shouldBeEmpty()
        }
    }

    test("what a model is sent by default is a word it takes") {
        for (id in ModelCatalog.providerIds) {
            for (spec in ModelCatalog.modelsOf(id)) {
                val reasoning = spec.reasoning ?: continue
                for (word in listOfNotNull(reasoning.sentByDefault, reasoning.transcriptionDefault)) {
                    withClue("$id ${spec.id} $word") { reasoning.values shouldContain word }
                }
            }
        }
    }

    test("a default for transcriptions only on a model that transcribes") {
        for (id in ModelCatalog.providerIds) {
            ModelCatalog.modelsOf(id)
                .filter { it.reasoning?.transcriptionDefault != null && ModelRole.TRANSCRIPTION !in it.roles }
                .map { "$id ${it.id}" }.shouldBeEmpty()
        }
    }

    test("a model that was never confirmed says why") {
        for (id in ModelCatalog.providerIds) {
            ModelCatalog.modelsOf(id).filter { it.verified == null && it.note.isNullOrBlank() }
                .map { "$id ${it.id}" }.shouldBeEmpty()
        }
    }

    test("an alias finds its model") {
        ModelCatalog.spec(ProviderRegistry.DEEPGRAM.id, "nova-3-general")?.id shouldBe "nova-3"
        ModelCatalog.spec(ProviderRegistry.DEEPGRAM.id, "nova-9") shouldBe null
    }

    test("a retiring model is found by its id and its snapshots, and only at its own provider (#503)") {
        val openai = ProviderRegistry.OPENAI.id
        ModelCatalog.retirement(openai, "gpt-5")?.on shouldBe LocalDate.of(2026, 12, 11)
        ModelCatalog.retirement(openai, "gpt-5-2025-08-07")?.id shouldBe "gpt-5"
        ModelCatalog.retirement(openai, " gpt-5-mini ")?.replacement shouldBe "gpt-6.1-terra"
        ModelCatalog.retirement(openai, "gpt-6-luna") shouldBe null
        ModelCatalog.retirement(openai, "") shouldBe null
        // The same name at another provider is another provider's model and its own business.
        ModelCatalog.retirement(ProviderRegistry.OPENROUTER.id, "gpt-5") shouldBe null
    }

    test("no retiring model is offered, and none is a preset's default") {
        for (preset in ProviderRegistry.presets) {
            val offered = preset.curatedChatModels + preset.curatedTranscriptionModels + preset.curatedRealtimeModels +
                listOfNotNull(preset.defaultChatModel, preset.defaultTranscriptionModel, preset.defaultRealtimeModel)
            withClue(preset.id) { offered.filter { ModelCatalog.retirement(preset.id, it) != null }.shouldBeEmpty() }
        }
    }

    test("a replacement is not retiring itself, and no retiring id appears twice") {
        for (id in ModelCatalog.providerIds) {
            val retiring = ModelCatalog.retirementsOf(id)
            withClue(id) {
                retiring.mapNotNull { it.replacement }.filter { ModelCatalog.retirement(id, it) != null }.shouldBeEmpty()
                retiring.flatMap { listOf(it.id) + it.aliases }.groupBy { it }.filterValues { it.size > 1 }.keys
                    .shouldBeEmpty()
            }
        }
    }

    test("the next model to tell about is the first chosen one with a date the user was not told of") {
        val openai = ProviderRegistry.OPENAI.id
        val chosen = listOf(openai to "gpt-6-luna", openai to "whisper-1", openai to "gpt-5")
        val (provider, first) = ModelCatalog.nextToTell(chosen, told = emptySet())!!
        provider shouldBe openai
        first.id shouldBe "whisper-1"
        ModelCatalog.nextToTell(chosen, told = setOf(first.key(openai)))?.second?.id shouldBe "gpt-5"
        val all = setOf("openai/whisper-1/2027-02-26", "openai/gpt-5/2026-12-11")
        ModelCatalog.nextToTell(chosen, told = all) shouldBe null
        // A new date for the same model is news again.
        ModelCatalog.nextToTell(chosen, told = setOf("openai/whisper-1/2027-01-01"))?.second?.id shouldBe "whisper-1"
    }
})
