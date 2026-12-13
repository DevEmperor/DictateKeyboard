// SPDX-License-Identifier: Apache-2.0
package dev.patrickgold.florisboard.ime.text.gestures

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlideBackupTest {
    private val original = "123/en-AU/core:aud/core:qwerty"
    private val recreated = "456/en-AU/core:aud/core:qwerty"

    private fun trained() = GlideLearningHistory().apply {
        repeat(6) {
            update(original, 0) {
                val chosen = GlideRanker.Features(0.1, 0.8, -0.2, 0.4, 0.2, 0.0)
                val rejected = GlideRanker.Features(0.9, 0.2, -0.3, 0.1, 0.0, 0.0)
                it.copy(corrections = it.corrections.note("later", "latter"))
                    .withSpatial(it.spatial.learn(listOf(GlideSpatialModel.Residual(2, 0.3f, 0.1f))))
                    .withRanker(it.ranker.corrected(chosen, rejected))
            }
        }
    }

    @Test fun reinstallPreservesAllModelsAndSeparatesLayouts() {
        val source = trained()
        val bytes = GlideBackup.encode(source)
        assertFalse("latter" in bytes.decodeToString())
        val loaded = GlideBackup.decode(bytes.inputStream())
        val next = GlideLearningHistory().restored(loaded, replace = true)
        assertEquals(source.read(original).extras, next.read(recreated).extras)
        assertEquals(0.6, next.read(recreated).corrections.bonus("later", "latter"))
        assertTrue(next.read("456/en-AU/core:aud/core:dvorak").extras.isEmpty())
        assertTrue(next.read("456/de/core:eur/core:qwerty").extras.isEmpty())
        assertFalse(next.update(recreated, 0) { error("stale callback") })
        assertTrue(next.update(recreated, 1) { it })
    }

    @Test fun oldOnDeviceFormatMigratesBeforeExport() {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeInt(1)
            it.writeInt(1)
            it.writeUTF(original)
            trained().read(original).corrections.write(it)
            it.writeInt(0)
        }
        val old = GlideLearningHistory.load(java.io.DataInputStream(bytes.toByteArray().inputStream()))
        val restored = GlideBackup.decode(GlideBackup.encode(old).inputStream())
        assertEquals(0.6, restored.read(recreated).corrections.bonus("later", "latter"))
    }

    @Test fun mergeKeepsExistingLayoutsAndReplacementRemovesThem() {
        val existing = GlideLearningHistory()
        existing.update(recreated, 0) { it }
        existing.update("de/qwertz", 0) { it }
        val merged = existing.restored(trained(), replace = false)
        assertEquals(2, merged.size)
        assertEquals(0.0, merged.read(original).corrections.bonus("later", "latter"))
        val replaced = existing.restored(trained(), replace = true)
        assertEquals(1, replaced.size)
        assertEquals(0.6, replaced.read(original).corrections.bonus("later", "latter"))
    }

    @Test fun damagedUnknownOversizedAndTrailingDataAreRejected() {
        val bytes = GlideBackup.encode(trained())
        for (index in listOf(0, 7, 8, 16, bytes.lastIndex)) {
            val damaged = bytes.clone()
            damaged[index] = (damaged[index].toInt() xor 1).toByte()
            assertFails { GlideBackup.decode(damaged.inputStream()) }
        }
        assertFails { GlideBackup.decode(bytes.copyOf(18).inputStream()) }
        assertFails { GlideBackup.decode((bytes + 0.toByte()).inputStream()) }
        val invalid = trained()
        invalid.update(original, 0) { it.withExtra("ranker", "bad") }
        assertFails { GlideBackup.encode(invalid) }
    }
}
