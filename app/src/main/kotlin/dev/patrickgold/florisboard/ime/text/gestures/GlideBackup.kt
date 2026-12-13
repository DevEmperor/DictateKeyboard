// SPDX-License-Identifier: Apache-2.0
package dev.patrickgold.florisboard.ime.text.gestures

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.security.MessageDigest

/** A versioned, size-limited snapshot. SHA-256 detects corruption, it does not encrypt the file. */
internal object GlideBackup {
    private const val MAGIC = 0x444B474C // DKGL
    private const val VERSION = 1
    private const val LIMIT = 64 * 1024

    fun encode(history: GlideLearningHistory): ByteArray {
        history.validateBackup()
        val bytes = ByteArrayOutputStream()
        history.write(DataOutputStream(bytes))
        val payload = bytes.toByteArray()
        require(payload.size <= LIMIT)
        val result = ByteArrayOutputStream()
        DataOutputStream(result).use {
            it.writeInt(MAGIC)
            it.writeInt(VERSION)
            it.writeInt(payload.size)
            it.write(payload)
            it.write(MessageDigest.getInstance("SHA-256").digest(payload))
        }
        return result.toByteArray()
    }

    fun decode(source: InputStream): GlideLearningHistory {
        val input = DataInputStream(source)
        require(input.readInt() == MAGIC && input.readInt() == VERSION)
        val length = input.readInt()
        require(length in 8..LIMIT)
        val bytes = ByteArray(length).also { input.readFully(it) }
        val checksum = ByteArray(32).also { input.readFully(it) }
        require(input.read() == -1 && MessageDigest.isEqual(checksum, MessageDigest.getInstance("SHA-256").digest(bytes)))
        val payload = DataInputStream(bytes.inputStream())
        val history = GlideLearningHistory.load(payload)
        require(payload.read() == -1)
        history.validateBackup()
        return history
    }
}
