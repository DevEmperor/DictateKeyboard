/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import android.content.Context
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.provider.Retirement
import org.florisboard.lib.android.stringRes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The words for a model its provider switches off (#503), in one place for the three spots that say them: the
 * Smartbar notice, the warning under the model field and the error once a request was refused.
 *
 * The date is written the way the text's language writes dates, medium length ("Dec 11, 2026", "11.12.2026"):
 * the short form is ambiguous between day and month, the long one takes a second line in the Smartbar. The
 * language is the one of [Context] passed in, not the phone's default, because the keyboard can speak its
 * layout's language instead of the system's, and a German sentence with an English date reads broken.
 */
object ModelRetirementText {

    fun date(context: Context, date: LocalDate): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(context.resources.configuration.locales[0])
            .format(date)

    /**
     * Day and month in the text's language ("Feb 1", "1. Feb."), with the year only when the day is
     * further away than this: the Smartbar has two short lines, and with a model id like
     * universal-streaming-english the medium date lost its year to the ellipsis (#503, emulator).
     */
    fun dayAndMonth(context: Context, date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val locale = context.resources.configuration.locales[0]
        val skeleton = if (date.isAfter(today.plusDays(DAY_AND_MONTH_WITHIN_DAYS))) "MMMdy" else "MMMd"
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    /** Within this, a day and month without the year cannot be read as last year's or next year's. */
    private const val DAY_AND_MONTH_WITHIN_DAYS = 300L

    /** "OpenAI switches off gpt-5 on Dec 11", or "OpenAI switched off gpt-5" once the day has come. */
    fun short(context: Context, provider: String, model: String, retirement: Retirement, today: LocalDate = LocalDate.now()): String =
        if (today.isBefore(retirement.on)) {
            context.stringRes(
                R.string.dictate__model_retiring_short,
                "provider" to provider, "model" to model, "date" to dayAndMonth(context, retirement.on, today),
            )
        } else {
            retired(context, provider, model)
        }

    /** "OpenAI switched off gpt-5": the notice after the date, and the error once a request was refused. */
    fun retired(context: Context, provider: String, model: String): String =
        context.stringRes(R.string.dictate__model_retired_short, "provider" to provider, "model" to model)

    /** The warning under a model field: the date, and the replacement where the provider names one. */
    fun field(context: Context, provider: String, retirement: Retirement, today: LocalDate = LocalDate.now()): String {
        val first = context.stringRes(
            if (today.isBefore(retirement.on)) R.string.dictate__model_retiring_field else R.string.dictate__model_retired_field,
            "provider" to provider, "date" to date(context, retirement.on),
        )
        return listOfNotNull(first, replacement(context, retirement)).joinToString(" ")
    }

    /** "Recommended instead: gpt-6.2-sol", or null where the provider names nothing. */
    fun replacement(context: Context, retirement: Retirement): String? =
        retirement.replacement?.let { context.stringRes(R.string.dictate__model_replacement, "model" to it) }
}
