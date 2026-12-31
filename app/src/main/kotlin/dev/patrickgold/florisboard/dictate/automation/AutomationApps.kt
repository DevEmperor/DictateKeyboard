/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.automation

import dev.patrickgold.florisboard.lib.devtools.flogError
import dev.patrickgold.jetpref.datastore.model.PreferenceSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The apps that may start and stop a dictation from outside (issue #540), each with a key of its own.
 *
 * An app cannot be recognised by its package: a broadcast does not say who sent it. So what an entry holds is a
 * key that the other app has to send along, and what makes it *that* app's entry is only that the user pasted the
 * key there. One key for everything would do the same job until someone wants to take it away from one of two apps.
 */
@Serializable
data class AutomationApps(
    val entries: List<Entry> = emptyList(),
) {
    /** [id] names the entry in the settings and never changes; [key] is the secret and is never shown. */
    @Serializable
    data class Entry(
        val id: String,
        val name: String,
        val key: String,
    )

    operator fun get(id: String): Entry? = entries.find { it.id == id }

    /** With [entry] in place of the one that has its id, or at the end. */
    fun with(entry: Entry): AutomationApps =
        if (get(entry.id) == null) {
            AutomationApps(entries + entry)
        } else {
            AutomationApps(entries.map { if (it.id == entry.id) entry else it })
        }

    fun without(id: String): AutomationApps = AutomationApps(entries.filterNot { it.id == id })

    /**
     * Whether [key] belongs to one of the entries. Space around it is forgiven, since it is pasted by hand.
     *
     * Compared in constant time and against every entry: any app on the phone can send as many guesses as it likes.
     */
    fun accepts(key: String?): Boolean {
        val given = key?.trim().orEmpty().toByteArray()
        if (given.isEmpty()) return false
        return entries.fold(false) { accepted, entry ->
            (entry.key.isNotEmpty() && MessageDigest.isEqual(entry.key.toByteArray(), given)) || accepted
        }
    }

    object Serializer : PreferenceSerializer<AutomationApps> {
        override fun serialize(value: AutomationApps): String = Json.encodeToString(value)

        override fun deserialize(value: String): AutomationApps = try {
            Json.decodeFromString(value)
        } catch (e: Throwable) {
            // Without the message: it quotes the text it failed on, and that text holds the keys.
            flogError { "Failed to deserialize AutomationApps: ${e::class.simpleName}" }
            Empty
        }
    }

    companion object {
        val Empty = AutomationApps()

        /** Letters and digits only: Tasker separates the name of an extra from its value with a colon. */
        private const val KEY_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        private const val KEY_LENGTH = 32
        private const val ID_LENGTH = 8

        private fun random(length: Int): String {
            val source = SecureRandom()
            return String(CharArray(length) { KEY_ALPHABET[source.nextInt(KEY_ALPHABET.length)] })
        }

        /** A new entry with a fresh key. */
        fun newEntry(name: String): Entry = Entry(id = random(ID_LENGTH), name = cleanName(name), key = random(KEY_LENGTH))

        /** [name] on one line, which is how the settings show it. */
        fun cleanName(name: String): String = name.replace(Regex("\\s+"), " ").trim()
    }
}
