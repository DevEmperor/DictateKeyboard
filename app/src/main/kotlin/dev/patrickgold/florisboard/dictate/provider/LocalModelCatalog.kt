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

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The on-device models this phone knows (#104, #549): those of `models/on-device-models.json`, as the app was built
 * with it or as last fetched from the repository, whichever is newer. What is in the file and how to change it is
 * told in `docs/on-device-models.md`, where the notes on the single models are, too.
 *
 * Fetched only when somebody opens a screen that lists the models ([refresh]), never by the keyboard.
 */
object LocalModelCatalog {
    private const val TAG = "LocalModelCatalog"
    private const val FILE_NAME = "on-device-models.json"

    /** Every version since 6.7 asks for this very address. The file must not move. */
    private const val URL = "https://raw.githubusercontent.com/DevEmperor/DictateKeyboard/main/models/$FILE_NAME"

    private const val REFRESH_EVERY_MILLIS = 60 * 60 * 1000L
    private const val RETRY_AFTER_MILLIS = 60 * 1000L

    /** The file the app was built with. */
    val bundled: OnDeviceCatalog by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream("/$FILE_NAME")) { "the app lacks $FILE_NAME" }
            .use { it.readBytes().decodeToString() }
        parse(text)
    }

    @Volatile private var fetched: File? = null
    private val state = lazy { MutableStateFlow(load()) }

    val current: StateFlow<OnDeviceCatalog> by lazy { state.value.asStateFlow() }

    val all: List<LocalModelSpec> get() = current.value.models

    /** Names the directory the fetched file is kept in. Before this, and before the phone is unlocked, [bundled] is all. */
    fun keepIn(directory: File) {
        fetched = File(directory, FILE_NAME)
        if (state.isInitialized()) state.value.value = load()
    }

    private fun load(): OnDeviceCatalog = bundled.newer(
        fetched?.takeIf { it.isFile }?.let { file ->
            runCatching { parse(file.readText()) }.onFailure { Log.w(TAG, "the fetched catalog is unusable", it) }.getOrNull()
        },
    )

    private fun parse(text: String) =
        OnDeviceCatalog.parse(text) { id, reason -> Log.i(TAG, "without $id: $reason") }

    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }
    private val refreshing = Mutex()
    private var nextRefreshAt = 0L

    /** Fetches the catalog, at most once an hour. Without a connection everything stays as it is. */
    suspend fun refresh() = refreshing.withLock {
        val now = SystemClock.elapsedRealtime()
        if (now < nextRefreshAt) return@withLock
        // each page of a model asks again, so a source that does not answer is left alone for a moment, too
        nextRefreshAt = now + RETRY_AFTER_MILLIS
        withContext(Dispatchers.IO) {
            runCatching {
                val text = client.newCall(Request.Builder().url(URL).build()).execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    response.body.string()
                }
                nextRefreshAt = now + REFRESH_EVERY_MILLIS
                if (parse(text).revision <= current.value.revision) return@runCatching
                val file = fetched ?: return@runCatching
                val staging = File(file.path + ".new")
                staging.writeText(text)
                check(staging.renameTo(file)) { "could not keep the catalog" }
                state.value.value = load()
            }.onFailure { Log.i(TAG, "the catalog was not fetched: $it") }
        }
    }

    fun byId(id: String): LocalModelSpec? = all.firstOrNull { it.id == id }

    /** The engine [id] needs; Whisper for an id that is in no catalog, a setting from long ago. */
    fun kindOf(id: String): LocalModelKind = byId(id)?.kind ?: LocalModelKind.WHISPER

    fun isStreaming(id: String): Boolean = byId(id)?.isStreaming == true

    /** What the setup offers for [language], a code of [dev.patrickgold.florisboard.dictate.DictateLanguages]. */
    fun forSetup(language: String): SetupModels = LocalModelChoice.forSetup(current.value, language)

    const val SMART_TURN_ID = "smart-turn-v3"

    /**
     * Smart Turn v3.2, which tells whether a sentence is over, for the automatic split of long recordings (#191). It
     * transcribes nothing, so it is not in the catalog, and is downloaded from its own switch in the settings.
     */
    val SMART_TURN = LocalModelSpec(
        id = SMART_TURN_ID,
        displayName = "Smart Turn v3",
        files = listOf(
            LocalModelFile(
                url = "https://github.com/DevEmperor/DictateKeyboard/releases/download/whisper-models-v1/smart-turn-v3.2-cpu.onnx",
                destName = "smart-turn.onnx",
                sizeBytes = 8_840_701,
                sha256 = "7e7bfa1924cf89bd12ca9ba8f6d9165e3154884c377944911926ed9fda2f6bab",
            ),
        ),
    )
}
