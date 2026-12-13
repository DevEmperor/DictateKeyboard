/*
 * Licensed under the Apache License, Version 2.0
 */
package dev.patrickgold.florisboard.ime.text.gestures

import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * A directional preference between two existing candidates, scoped to one layout.
 * Keep only a salted fingerprint and a small signed count. The salt prevents matching
 * records across installs, but does not encrypt a predictable vocabulary.
 */
internal class GlideCorrections private constructor(
    private val salt: ByteArray,
    private val counts: Map<Long, Int>,
) {
    constructor() : this(ByteArray(16).also { SecureRandom().nextBytes(it) }, emptyMap())

    private fun pair(rejected: String, chosen: String): Pair<Long, Int>? {
        val a = rejected.lowercase()
        val b = chosen.lowercase()
        if (a == b || a.isBlank() || b.isBlank()) return null
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val bytes = digest.digest((if (a < b) "$a\u0000$b" else "$b\u0000$a").toByteArray())
        var key = 0L
        for (i in 0 until 8) key = (key shl 8) or (bytes[i].toLong() and 255)
        return key to if (a < b) 1 else -1
    }

    /** One accidental pick cannot change the ranking. A reverse pick cancels a previous vote. */
    fun bonus(rejected: String, chosen: String): Double {
        if (counts.isEmpty()) return 0.0
        val (key, sign) = pair(rejected, chosen) ?: return 0.0
        val votes = (counts[key] ?: 0) * sign
        return (votes - 1).coerceAtLeast(0) * 0.15
    }

    fun note(rejected: String, chosen: String): GlideCorrections {
        val (key, sign) = pair(rejected, chosen) ?: return this
        val next = LinkedHashMap(counts)
        val votes = ((next.remove(key) ?: 0) + sign).coerceIn(-MAX_VOTES, MAX_VOTES)
        if (votes != 0) next[key] = votes
        if (next.size > CAPACITY) next.remove(next.keys.first())
        return GlideCorrections(salt, next)
    }

    fun write(out: DataOutputStream) {
        out.write(salt)
        out.writeInt(counts.size)
        counts.forEach { (key, votes) ->
            out.writeLong(key)
            out.writeByte(votes)
        }
    }

    companion object {
        private const val CAPACITY = 256
        private const val MAX_VOTES = 5

        fun read(input: DataInputStream): GlideCorrections {
            val salt = ByteArray(16).also { input.readFully(it) }
            val counts = linkedMapOf<Long, Int>()
            repeat(input.readInt().also { require(it in 0..CAPACITY) }) {
                val key = input.readLong()
                val votes = input.readByte().toInt()
                require(key !in counts && votes != 0 && votes in -MAX_VOTES..MAX_VOTES)
                counts[key] = votes
            }
            return GlideCorrections(salt, counts)
        }
    }
}

internal data class GlideLearningState(
    val generation: Long = 0,
    val corrections: GlideCorrections = GlideCorrections(),
    val extras: Map<String, String> = emptyMap(),
) {
    fun withExtra(key: String, value: String) = copy(extras = extras + (key to value))
}

/** Mutated under the store's lock. A reset invalidates even a correction still visible on the strip. */
internal class GlideLearningHistory {
    private val layouts = linkedMapOf<String, GlideLearningState>()
    private var generation = 0L

    val size get() = layouts.size

    // toShortString starts with a timestamp which changes when a subtype is recreated.
    // Migrate existing records on read. A currency change does not change key geometry.
    private fun portable(scope: String): String {
        val parts = scope.split('/', limit = 4)
        return if (parts.size == 4 && parts[0].toLongOrNull() != null) {
            "${parts[1]}/${parts[3]}"
        } else scope
    }

    fun read(scope: String) = layouts[portable(scope)] ?: GlideLearningState(generation)

    /** A restore invalidates all outstanding callbacks, even after an earlier reset. */
    fun restored(incoming: GlideLearningHistory, replace: Boolean): GlideLearningHistory {
        val result = GlideLearningHistory()
        result.generation = generation + 1
        if (!replace) {
            layouts.forEach { (key, value) -> result.layouts[key] = value.copy(generation = result.generation) }
        }
        for ((key, value) in incoming.layouts) {
            if (key !in result.layouts && result.size < MAX_LAYOUTS) {
                result.layouts[key] = value.copy(generation = result.generation)
            }
        }
        return result
    }

    fun validateBackup() {
        for ((key, state) in layouts) {
            require(key.length in 3..512 && '/' in key && key.none { it.isISOControl() })
            for ((name, value) in state.extras) {
                require(value.length <= 1024)
                require(when (name) {
                    "spatial" -> state.spatial.encode() == value
                    "ranker" -> state.ranker.encode() == value
                    else -> false
                })
            }
        }
    }

    fun update(scope: String, expectedGeneration: Long, change: (GlideLearningState) -> GlideLearningState): Boolean {
        if (generation != expectedGeneration) return false
        val changed = change(read(scope))
        val key = portable(scope)
        layouts.remove(key)
        layouts[key] = changed.copy(generation = generation)
        if (layouts.size > MAX_LAYOUTS) layouts.remove(layouts.keys.first())
        return true
    }

    fun clear() {
        generation++
        layouts.clear()
    }

    fun write(out: DataOutputStream) {
        out.writeInt(VERSION)
        out.writeInt(layouts.size)
        layouts.forEach { (scope, state) ->
            out.writeUTF(scope)
            state.corrections.write(out)
            out.writeInt(state.extras.size)
            state.extras.forEach { (key, value) ->
                out.writeUTF(key)
                out.writeUTF(value)
            }
        }
    }

    companion object {
        private const val MAX_LAYOUTS = 8
        private const val VERSION = 1

        fun load(input: DataInputStream): GlideLearningHistory {
            require(input.readInt() == VERSION)
            val history = GlideLearningHistory()
            val seen = mutableSetOf<String>()
            repeat(input.readInt().also { require(it in 0..MAX_LAYOUTS) }) {
                val scope = input.readUTF()
                require(seen.add(scope))
                val corrections = GlideCorrections.read(input)
                val extras = buildMap {
                    repeat(input.readInt().also { require(it in 0..8) }) {
                        require(put(input.readUTF(), input.readUTF()) == null)
                    }
                }
                history.layouts[history.portable(scope)] = GlideLearningState(corrections = corrections, extras = extras)
            }
            return history
        }
    }
}
