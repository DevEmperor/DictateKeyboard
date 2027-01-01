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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** A model that is freed under a running decode ends the process, which no test on a phone would show reliably. */
class ModelCacheTest {
    private class Model(val name: String)

    private val freed = mutableListOf<String>()
    private val cache = ModelCache<Model> { freed += it.name }
    private var loads = 0

    private fun acquire(name: String) = cache.acquire(name, "test-$name") {
        loads++
        Model(name)
    }

    @Test
    fun `a model is loaded once and stays between dictations`() {
        val first = acquire("a")
        cache.giveBack(first)
        val second = acquire("a")
        assertSame(first.model, second.model)
        assertEquals(1, loads)
        assertTrue("test-a" in ModelCache.resident.value)
        cache.giveBack(second)
        cache.unload()
        assertEquals(listOf("a"), freed)
        assertFalse("test-a" in ModelCache.resident.value)
    }

    @Test
    fun `a model in use outlives the one that takes its place`() {
        val a1 = acquire("a")
        val a2 = acquire("a")
        val b = acquire("b")
        assertEquals(emptyList(), freed)
        cache.giveBack(a1)
        assertEquals(emptyList(), freed)
        cache.giveBack(a2)
        assertEquals(listOf("a"), freed)
        cache.giveBack(b)
        cache.unload()
        assertEquals(listOf("a", "b"), freed)
    }

    @Test
    fun `unloading waits for whoever is using the model, unless it is wanted again`() {
        val lease = acquire("a")
        cache.unload()
        assertEquals(emptyList(), freed)
        val again = acquire("a")
        cache.giveBack(lease)
        cache.giveBack(again)
        assertEquals(emptyList(), freed)
        val last = acquire("a")
        cache.unload()
        cache.giveBack(last)
        assertEquals(listOf("a"), freed)
        assertEquals(1, loads)
    }

    @Test
    fun `an idle model goes after its time`() {
        cache.idleUnloadMillis = 30
        cache.use("a", "test-idle", { Model("a") }) { }
        val until = System.nanoTime() + 5_000_000_000
        while (freed.isEmpty() && System.nanoTime() < until) Thread.sleep(10)
        assertEquals(listOf("a"), freed)
    }

    @Test
    fun `a model that cannot be loaded leaves nothing behind`() {
        runCatching { cache.acquire("x", "test-x") { error("broken file") } }
        assertFalse("test-x" in ModelCache.resident.value)
        cache.unload()
        assertEquals(emptyList(), freed)
    }
}
