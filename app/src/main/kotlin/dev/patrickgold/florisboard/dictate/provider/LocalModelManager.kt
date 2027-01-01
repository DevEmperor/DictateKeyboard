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

import android.content.Context
import android.util.Log
import dev.patrickgold.florisboard.dictate.DictateLanguages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

/**
 * Downloads, installs, updates and removes the on-device transcription models consumed by
 * [LocalTranscriptionProvider] (issue #104). A model is a small set of files ([LocalModelSpec]) fetched
 * over HTTPS into the app's private storage; no audio or telemetry is ever sent.
 *
 * Installs are atomic: files download into a `.tmp-<id>` staging dir, are size/checksum-verified, and
 * only then replace the real model dir. A failed or cancelled download leaves any previously installed
 * model untouched. All work runs on [Dispatchers.IO] and honours coroutine cancellation.
 */
object LocalModelManager {
    private const val TAG = "LocalModelManager"

    /** Which files of the catalog a model was installed from, as [LocalModelSpec.version]. */
    private const val VERSION_FILE = "version.txt"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS) // model files are large; no overall cap on the download
            .build()
    }

    /** True if [modelId] is fully installed (all required files present). */
    fun isInstalled(context: Context, modelId: String): Boolean =
        LocalTranscriptionProvider.isInstalled(context, modelId)

    /**
     * The model a recording in [language], a code of [DictateLanguages], is read with when the on-device engine
     * transcribes; see [LocalModelActivation.modelInUse].
     */
    fun inUse(context: Context, account: ProviderAccount, language: String): String =
        LocalModelActivation.modelInUse(account, language.takeIf { it != DictateLanguages.DETECT }, installed(context))

    /** The model that writes along while somebody speaks [language], or null where none can. */
    fun liveInUse(context: Context, account: ProviderAccount, language: String): String? =
        LocalModelActivation.liveModelInUse(account, language.takeIf { it != DictateLanguages.DETECT }, installed(context))

    /** All models of the catalog that are on this phone, in its order. */
    fun installed(context: Context): List<LocalModelSpec> {
        // what lies there first, as the catalog is long and this is asked at every dictation
        val present = LocalTranscriptionProvider.modelsRoot(context).list()?.toSet().orEmpty()
        return LocalModelCatalog.all.filter { it.id in present && isInstalled(context, it.id) }
    }

    /** Ids of all catalog models currently installed on disk. */
    fun installedIds(context: Context): List<String> = installed(context).map { it.id }

    /** Removes an installed model. Returns true if the directory is gone afterwards. */
    fun delete(context: Context, modelId: String): Boolean {
        val dir = LocalTranscriptionProvider.modelDir(context, modelId)
        if (!dir.exists()) return true
        return dir.deleteRecursively().also { LocalTranscriptionProvider.unloadCachedModel() }
    }

    /** On-disk size of an installed model in bytes (0 if not installed). */
    fun installedSizeBytes(context: Context, modelId: String): Long {
        val dir = LocalTranscriptionProvider.modelDir(context, modelId)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * What an update of the installed [spec] has to download, in bytes: the files that are not the catalog's. 0 for
     * a model that is up to date.
     */
    fun updateBytes(context: Context, spec: LocalModelSpec): Long {
        val dir = LocalTranscriptionProvider.modelDir(context, spec.id)
        val recorded = recordedChecksums(dir)
        return spec.files.filterNot { isCurrent(it, dir, recorded) }.sumOf { it.sizeBytes }
    }

    /** The checksums of the downloads [dir] was installed from, by file name, or null for a model from before #549. */
    private fun recordedChecksums(dir: File): Map<String, String>? {
        val record = File(dir, VERSION_FILE).takeIf { it.isFile } ?: return null
        return record.readLines().filter { ' ' in it }.associate { it.substringBefore(' ') to it.substringAfter(' ') }
    }

    /**
     * Whether [file] is the one in [dir]. Models from before #549 carry no record; of those the size decides, which
     * is what every one of them was checked by when it was downloaded.
     */
    private fun isCurrent(file: LocalModelFile, dir: File, recorded: Map<String, String>?): Boolean {
        val installed = File(dir, file.destName)
        if (!installed.isFile) return false
        return if (recorded != null) recorded[file.destName] == file.sha256 else installed.length() == file.sizeBytes
    }

    /**
     * Downloads and installs [spec], or brings it up to date: a file that is already on the phone is not fetched
     * again. [onProgress] is invoked with `(downloadedBytes, totalBytes)` as the
     * download proceeds (frequently — throttle on the UI side). Suspends until done; throws on any
     * failure (network, HTTP, size/checksum mismatch) after cleaning up the staging dir.
     */
    suspend fun download(
        context: Context,
        spec: LocalModelSpec,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): Unit = withContext(Dispatchers.IO) {
        val root = LocalTranscriptionProvider.modelsRoot(context)
        val finalDir = LocalTranscriptionProvider.modelDir(context, spec.id)
        val tmpDir = File(root, ".tmp-${spec.id}")
        tmpDir.deleteRecursively()
        check(tmpDir.mkdirs()) { "could not create staging dir ${tmpDir.absolutePath}" }
        try {
            val recorded = recordedChecksums(finalDir)
            val (kept, missing) = spec.files.partition { isCurrent(it, finalDir, recorded) }
            for (f in kept) File(finalDir, f.destName).copyTo(File(tmpDir, f.destName))
            val total = missing.sumOf { it.sizeBytes }
            var completed = 0L
            for (f in missing) {
                fetch(f, File(tmpDir, f.destName)) { onProgress(completed + it, total) }
                completed += f.sizeBytes
                onProgress(completed, total)
            }
            File(tmpDir, VERSION_FILE).writeText(spec.version)
            // Swap staging dir into place atomically (same filesystem); copy-fallback if rename fails.
            finalDir.deleteRecursively()
            finalDir.parentFile?.mkdirs()
            if (!tmpDir.renameTo(finalDir)) {
                tmpDir.copyRecursively(finalDir, overwrite = true)
                tmpDir.deleteRecursively()
            }
            // The next dictation is to run the new files, not what is still in memory of the old ones.
            LocalTranscriptionProvider.unloadCachedModel()
        } catch (t: Throwable) {
            tmpDir.deleteRecursively()
            throw t
        }
    }

    /**
     * Gets [file] from its source, or our copy of it where the source does not answer or serves something else. What
     * went wrong at the source is what is reported when both fail.
     */
    private suspend fun fetch(file: LocalModelFile, dest: File, onProgress: (downloaded: Long) -> Unit) {
        val download = if (file.gzipped) File(dest.path + ".gz") else dest
        try {
            fetchFrom(file.url, file, download, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mirror = file.mirror ?: throw e
            Log.w(TAG, "${file.destName} comes from our copy: $e")
            runCatching { fetchFrom(mirror, file, download, onProgress) }.onFailure {
                if (it is CancellationException) throw it
                e.addSuppressed(it)
                throw e
            }
        }
        if (file.gzipped) {
            GZIPInputStream(download.inputStream().buffered()).use { packed ->
                dest.outputStream().use { packed.copyTo(it) }
            }
            download.delete()
        }
    }

    private suspend fun fetchFrom(url: String, file: LocalModelFile, dest: File, onProgress: (downloaded: Long) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} downloading $url" }
            response.body.byteStream().use { input ->
                dest.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive() // cancellation-aware
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        done += read
                        onProgress(done)
                    }
                }
            }
        }
        check(dest.length() == file.sizeBytes) {
            "size mismatch for ${file.destName}: expected ${file.sizeBytes}, got ${dest.length()}"
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == file.sha256) { "checksum mismatch for ${file.destName}" }
    }
}
