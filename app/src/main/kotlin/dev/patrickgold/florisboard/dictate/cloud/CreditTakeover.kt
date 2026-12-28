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
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.rewordingKeyFor

/**
 * What credit is used for the moment it arrives: dictation, rewording, both or neither.
 *
 * Credit fills a gap and never replaces something that works. Someone may buy it while happily using their own
 * key, for a spare or for another phone, and moving their dictation would be a decision made on their behalf.
 * Someone without a key anywhere paid for exactly this, and would otherwise hold a balance in front of a
 * keyboard that refuses to use it.
 *
 * The two halves are asked separately. They used to be one question, about dictation alone, so somebody who
 * dictates on the phone and bought credit to reword with it had bought nothing: dictation worked, and with that
 * the rewording stayed where it was, on a provider without a key.
 *
 * Answered here rather than in [DictateCloud] so the rule can be tested without Android.
 */
data class CreditTakeover(val transcription: Boolean, val rewording: Boolean) {
    companion object {
        /**
         * [duringSetup] is for credit bought from the setup wizard's own page: the on-device engine is then what
         * the wizard put there and not what the user chose, and the credit is their answer to it.
         */
        fun of(
            accounts: ProviderAccounts,
            transcriptionId: String,
            rewordingId: String,
            duringSetup: Boolean,
        ): CreditTakeover {
            val transcription = accounts.getOrEmpty(transcriptionId)
            val rewording = accounts.getOrEmpty(rewordingId)
            return CreditTakeover(
                transcription = transcriptionId != ProviderRegistry.CLOUD.id && (
                    (duringSetup && transcriptionId == ProviderRegistry.LOCAL.id) ||
                        accounts.cannotUse(transcription, transcription.apiKey)
                    ),
                rewording = rewordingId != ProviderRegistry.CLOUD.id &&
                    accounts.cannotUse(rewording, rewordingKeyFor(rewording, transcription)),
            )
        }

        /**
         * A provider that wants a key and has none, or a server of the user's own that they deleted. One that is
         * still there works without a key, like Ollama and the on-device engine.
         */
        private fun ProviderAccounts.cannotUse(account: ProviderAccount, key: String): Boolean =
            if (account.isCustom) this[account.providerId] == null else account.requiresCredential && key.isBlank()
    }
}
