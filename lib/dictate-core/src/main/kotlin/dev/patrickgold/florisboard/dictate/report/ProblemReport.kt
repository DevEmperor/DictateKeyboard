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

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Turns facts about the app into the text of a problem report (issue #541). The report is in English whatever language
 * the app is in, because it is written for the developer, and what the page shows is exactly what the email gets.
 */
object ProblemReport {
    /** What a server of the user's own is called: neither its name nor its address belongs in a report. */
    const val OWN_SERVER = "own server"

    private const val REMOVED = "[removed]"
    private const val MAX_TEXT = 160

    private val codePattern = Regex("[A-Za-z][A-Za-z0-9_.-]{1,59}")
    private val secrets = listOf(
        Regex("""\b[a-z][a-z0-9+.-]*://\S+""", RegexOption.IGNORE_CASE),
        Regex("""\S+@\S+\.\S+"""),
        Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b"""),
        // IPv6 has at least two groups followed by a colon, which a time of day with seconds has as well.
        Regex("""\b(?=[0-9a-f:]*[a-f]|[0-9a-f:]*::)(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}""", RegexOption.IGNORE_CASE),
        // Host names. The endings left alone are those of model names ("small.en", "ggml-large-v3.bin").
        Regex(
            """\b(?:[a-z0-9-]+\.)+(?!(?:en|bin|ggml|gguf|onnx|safetensors)\b)[a-z]{2,}\b(?::\d+)?""",
            RegexOption.IGNORE_CASE,
        ),
        // Keys: "sk-…", "gsk_…" and anything else that is one long run of letters and digits.
        Regex("""\b(?:sk|gsk|xai|pk|rk|key)[-_][A-Za-z0-9*_-]{6,}"""),
        Regex("""\b(?=[A-Za-z0-9_]*\d)[A-Za-z0-9_]{24,}\b"""),
    )

    /**
     * [text] without anything that looks like an address or a key. A second line of defence: what reaches a report is
     * chosen not to hold any.
     */
    fun scrub(text: String): String {
        val out = secrets.fold(text) { rest, secret -> secret.replace(rest, REMOVED) }
        return out.replace(Regex("\\s+"), " ").trim().let { if (it.length > MAX_TEXT) it.take(MAX_TEXT) + "…" else it }
    }

    /** A provider's `error.code`, if it is one: a word such as `insufficient_quota` and not a sentence. */
    fun safeCode(code: String?): String? = code?.takeIf { codePattern.matches(it) && scrub(it) == it }

    /**
     * Provider and model in one piece. For a server of the user's own ([ownServer]) the provider is not named, and of
     * the model only the last part of a path, which is how llama.cpp and the like name a model they loaded from a file.
     */
    fun engine(provider: String, model: String, ownServer: Boolean): String {
        val name = if (ownServer) model.trim().substringAfterLast('/').substringAfterLast('\\') else model.trim()
        return listOf(if (ownServer) OWN_SERVER else provider, if (ownServer) scrub(name) else name)
            .filter { it.isNotBlank() }.joinToString(", ")
    }

    fun time(atMillis: Long, zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = zone }.format(Date(atMillis))

    fun line(event: ProblemEvent, zone: TimeZone = TimeZone.getDefault()): String {
        val details = listOfNotNull(
            event.problem,
            event.httpStatus?.let { "HTTP $it" },
            safeCode(event.code),
            event.engine?.takeIf { it.isNotBlank() },
        ).joinToString(", ")
        return "${time(event.atMillis, zone)} ${event.step}: $details" + event.outcome?.let { " ($it)" }.orEmpty()
    }

    /** One part of the report: a heading and its lines. */
    data class Part(val title: String, val lines: List<String>)

    /**
     * The body of the email: what the user wrote first, then [parts]. The question about the problem is always there,
     * so that there is a place to answer it in the email; the other two only where they were answered.
     */
    fun body(problem: String, said: String, appeared: String, parts: List<Part>): String {
        val written = listOf(
            Part("What went wrong", listOf(problem.trim())),
            Part("What I said", listOf(said.trim())).takeIf { said.isNotBlank() },
            Part("What appeared", listOf(appeared.trim())).takeIf { appeared.isNotBlank() },
        )
        return (written + parts).filterNotNull()
            .joinToString("\n\n") { part -> "${part.title}:\n${part.lines.joinToString("\n")}" } + "\n"
    }

    /** The link that opens an email with everything filled in (RFC 6068). */
    fun mailto(address: String, subject: String, body: String): String {
        fun encoded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        return "mailto:$address?subject=${encoded(subject)}&body=${encoded(body)}"
    }
}
