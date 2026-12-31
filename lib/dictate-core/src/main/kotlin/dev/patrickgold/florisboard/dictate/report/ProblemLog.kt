/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.report

import dev.patrickgold.florisboard.dictate.provider.DictateApiException

/**
 * One thing that went wrong, the way a problem report names it (issue #541): when, during what and what kind.
 *
 * The provider's own words are left out on purpose. They can quote a key, name the address of a private server or
 * repeat what was said, and nobody checks a technical message for that before sending it.
 */
data class ProblemEvent(
    val atMillis: Long,
    /** What was being done: "transcription", "rewording", … */
    val step: String,
    /** What kind of failure it was, or the app's own notice where there is no kind. */
    val problem: String,
    val httpStatus: Int? = null,
    /** The provider's machine-readable error code, kept only if it looks like one ([ProblemReport.safeCode]). */
    val code: String? = null,
    /** Provider and model, from [ProblemReport.engine]. */
    val engine: String? = null,
    /** What the app did about it by itself, "fallback took over" for example. */
    val outcome: String? = null,
)

/**
 * The last few [ProblemEvent]s and the last dictation, for the problem report. In memory only: it is gone when the app
 * is ended, is never written to the phone and goes nowhere unless somebody sends a report.
 */
object ProblemLog {
    private const val MAX_EVENTS = 8

    private val events = ArrayDeque<ProblemEvent>()

    /** Where the last dictation was started and when, or null before the first one. */
    @Volatile
    var lastDictation: Pair<Long, String>? = null

    fun add(event: ProblemEvent) = synchronized(events) {
        events.addLast(event)
        while (events.size > MAX_EVENTS) events.removeFirst()
    }

    fun add(step: String, problem: String, engine: String? = null, outcome: String? = null) =
        add(ProblemEvent(System.currentTimeMillis(), step, problem, engine = engine, outcome = outcome))

    /**
     * [failure] by its kind and the class behind it, which tells a refused connection from an unknown host, or by its
     * class alone where nobody foresaw it. The messages of both stay out.
     */
    fun add(step: String, failure: Throwable, engine: String? = null, outcome: String? = null) {
        val error = failure as? DictateApiException
        val cause = error?.cause?.let { " (${it.javaClass.simpleName})" }.orEmpty()
        add(
            ProblemEvent(
                atMillis = System.currentTimeMillis(),
                step = step,
                problem = error?.let { it.kind.name + cause } ?: "unexpected ${failure.javaClass.simpleName}",
                httpStatus = error?.httpStatus,
                code = error?.code,
                engine = engine,
                outcome = outcome,
            ),
        )
    }

    /** Newest first. Not `reversed()`: on a mutable list that is a method only Android 15 has. */
    fun recent(): List<ProblemEvent> = synchronized(events) { events.asReversed().toList() }

    fun clear() {
        synchronized(events) { events.clear() }
        lastDictation = null
    }
}
