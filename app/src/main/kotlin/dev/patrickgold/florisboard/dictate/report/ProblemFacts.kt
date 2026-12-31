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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import dev.patrickgold.florisboard.BuildConfig
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.settings.dictate.isOverlayServiceEnabled
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.overlay.DictateAccessibilityService
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.lib.devtools.Devtools
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.florisboard.subtypeManager

/** The parts of a problem report the app fills in (issue #541). [title] is what the settings page calls them. */
enum class ProblemPart(@param:StringRes val title: Int) {
    PHONE(R.string.report__part_phone),
    DICTATION(R.string.report__part_dictation),
    STATE(R.string.report__part_state),
    PROBLEMS(R.string.report__part_problems),
}

/**
 * Provider and model of [account] for a report. One place for all of them, because a server of the user's own must not be
 * named anywhere: not by its name, which can be a person's or a company's, and not by its address.
 */
fun engineForReport(account: ProviderAccount, model: String): String = ProblemReport.engine(
    provider = ProviderRegistry.byId(account.providerId)?.displayName ?: account.providerId,
    model = model,
    ownServer = account.isCustom,
)

/** Reads what a problem report says about the app right now. Nothing here is kept between two calls. */
object ProblemFacts {

    /** The version alone, for the subject line. */
    val version: String get() = BuildConfig.VERSION_NAME

    /** Reads files and a database, so not to be called on the main thread. */
    fun collect(context: Context): Map<ProblemPart, ProblemReport.Part> = mapOf(
        ProblemPart.PHONE to ProblemReport.Part(
            "Phone and app",
            listOf(
                "Dictate ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                Devtools.getDeviceName(),
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            ),
        ),
        ProblemPart.DICTATION to ProblemReport.Part("Dictation settings", DictateController.setupForReport(context)),
        ProblemPart.STATE to ProblemReport.Part("What is switched on", state(context)),
        ProblemPart.PROBLEMS to ProblemReport.Part(
            "Recent problems",
            ProblemLog.recent().map { ProblemReport.line(it) }.ifEmpty { listOf(NONE_YET) },
        ),
    )

    private fun state(context: Context): List<String> {
        val prefs by FlorisPreferenceStore
        val microphone = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val subtype = context.subtypeManager().value.activeSubtype
        return listOf(
            "Microphone: " + if (microphone) "allowed" else "not allowed",
            "Keyboard: " + when {
                !InputMethodUtils.isFlorisboardEnabled(context) -> "off"
                !InputMethodUtils.isFlorisboardSelected(context) -> "on, but another keyboard is in use"
                else -> "on and in use"
            },
            "Keyboard language: ${subtype.primaryLocale.languageTag()}, ${subtype.layoutMap.characters.componentId}",
            "Floating button: " + if (prefs.dictate.floatingButtonEnabled.get()) "on" else "off",
            // Switched on is not the same as running, see DictateAccessibilityService.running.
            "Accessibility service: " + when {
                !isOverlayServiceEnabled(context) -> "off"
                !DictateAccessibilityService.running.value -> "on, but not running"
                else -> "on and running"
            },
            "Last dictation: " + (ProblemLog.lastDictation
                ?.let { (at, surface) -> "${ProblemReport.time(at)}, $surface" } ?: NONE_YET),
        )
    }

    private const val NONE_YET = "none since the app was started"
}
