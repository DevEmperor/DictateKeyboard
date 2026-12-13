/*
 * Licensed under the Apache License, Version 2.0
 */
package dev.patrickgold.florisboard.ime.text.gestures

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** No Android backup, no exported dictionary entries, and no file access on the input thread. */
internal object GlideLearningStore {
    private val worker = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()
    private var cached: GlideLearningHistory? = null

    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "glide-learning.bin"))

    private fun history(context: Context): GlideLearningHistory {
        cached?.let { return it }
        val loaded = try {
            DataInputStream(file(context).openRead().buffered()).use { GlideLearningHistory.load(it) }
        } catch (_: IOException) {
            GlideLearningHistory()
        } catch (_: IllegalArgumentException) {
            GlideLearningHistory()
        }
        cached = loaded
        return loaded
    }

    suspend fun read(context: Context, scope: String): GlideLearningState = withContext(Dispatchers.IO) {
        lock.withLock { history(context).read(scope) }
    }

    fun update(
        context: Context,
        scope: String,
        expectedGeneration: Long,
        change: (GlideLearningState) -> GlideLearningState,
    ) {
        worker.launch {
            lock.withLock {
                val history = history(context)
                if (!history.update(scope, expectedGeneration, change)) return@withLock
                try {
                    save(context, history)
                } catch (_: IOException) {
                    // Keep the preference in memory if the device is out of space.
                }
            }
        }
    }

    private fun save(context: Context, history: GlideLearningHistory) {
        val file = file(context)
        val stream = file.startWrite()
        try {
            val out = DataOutputStream(stream.buffered())
            history.write(out)
            out.flush()
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    suspend fun export(context: Context): ByteArray = withContext(Dispatchers.IO) {
        lock.withLock { GlideBackup.encode(history(context)) }
    }

    suspend fun restore(context: Context, input: InputStream, replace: Boolean) = withContext(Dispatchers.IO) {
        // Never hold the keyboard lock while reading from a potentially remote document provider.
        val incoming = GlideBackup.decode(input)
        lock.withLock {
            val next = history(context).restored(incoming, replace)
            save(context, next)
            cached = next
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO + NonCancellable) {
        lock.withLock {
            val history = cached ?: GlideLearningHistory().also { cached = it }
            history.clear()
            file(context).delete()
        }
    }
}
