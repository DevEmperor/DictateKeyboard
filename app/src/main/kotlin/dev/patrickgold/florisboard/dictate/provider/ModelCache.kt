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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Keeps the last used model of one engine in memory. Loading takes up to seconds and hundreds of megabytes, so it
 * stays between dictations and goes when it was idle for [idleUnloadMillis] or the phone runs out of memory.
 *
 * A model is native memory, and freeing it under a running decode ends the process. So whoever uses one holds a
 * [Lease], and a model that is replaced or unloaded meanwhile is freed by the last of them to return it. That does
 * happen: the pieces of a long dictation are transcribed side by side, and the next one may be in another language.
 */
internal class ModelCache<T : Any>(private val release: (T) -> Unit) {

    class Lease<T : Any> internal constructor(internal val key: String, internal val modelId: String?, val model: T) {
        internal var users = 0
        internal var freeWhenReturned = false
    }

    private var current: Lease<T>? = null
    private var idle: ScheduledFuture<*>? = null

    /** 0: only when memory runs out. */
    @Volatile
    var idleUnloadMillis: Long = 0L

    /**
     * The model of [key], from [load] if it is not the one in memory. Whoever asks while it is being loaded waits for
     * it instead of loading a second one. [modelId] is what [resident] reports it under.
     */
    @Synchronized
    fun acquire(key: String, modelId: String?, load: () -> T): Lease<T> {
        idle?.cancel(false)
        val lease = current?.takeIf { it.key == key } ?: run {
            drop()
            Lease(key, modelId, load()).also {
                current = it
                if (modelId != null) residents.update { ids -> ids + modelId }
            }
        }
        lease.freeWhenReturned = false
        lease.users++
        return lease
    }

    @Synchronized
    fun giveBack(lease: Lease<T>) {
        if (--lease.users > 0) return
        when {
            lease !== current -> release(lease.model)
            lease.freeWhenReturned -> drop()
            idleUnloadMillis > 0 -> idle = scheduler.schedule(::unload, idleUnloadMillis, TimeUnit.MILLISECONDS)
        }
    }

    inline fun <R> use(key: String, modelId: String?, noinline load: () -> T, body: (T) -> R): R {
        val lease = acquire(key, modelId, load)
        try {
            return body(lease.model)
        } finally {
            giveBack(lease)
        }
    }

    /** Frees the model now, or once nobody uses it any more. */
    @Synchronized
    fun unload() {
        val lease = current ?: return
        if (lease.users > 0) lease.freeWhenReturned = true else drop()
    }

    private fun drop() {
        idle?.cancel(false)
        val lease = current ?: return
        current = null
        if (lease.modelId != null) residents.update { it - lease.modelId }
        if (lease.users == 0) release(lease.model)
    }

    companion object {
        private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "stt-unload").apply { isDaemon = true }
        }

        private val residents = MutableStateFlow<Set<String>>(emptySet())

        /** The models in memory and ready, by id. One that is being loaded is not in here yet. */
        val resident: StateFlow<Set<String>> = residents.asStateFlow()

        /** Runs [body] off the calling thread: a cache that is loading a model does not answer until it is done. */
        fun later(body: () -> Unit) = scheduler.execute(body)
    }
}
