/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.setup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisAppActivity
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.dictate.ProviderSetupHandoff
import dev.patrickgold.florisboard.app.settings.dictate.providerIcon
import dev.patrickgold.florisboard.dictate.cloud.DictateCloud
import dev.patrickgold.florisboard.dictate.provider.ProviderListing
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.RewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.rewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.rewordingKeyFor
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.FlorisIconButton
import org.florisboard.lib.compose.FlorisStepLayoutScope
import org.florisboard.lib.compose.autoMirrorForRtl
import org.florisboard.lib.compose.stringRes

/**
 * Sets rewording up on its own, for someone who dictates without an online service.
 *
 * Since the setup leads with the model on the phone, this is where most new users meet the online services for
 * the first time: they tap a prompt, and there is nothing to send it to. The provider list this used to open is
 * for people who know what a provider is. These are the wizard's own pages instead, with their explanations and
 * the step-by-step way to a key, and they leave dictation alone.
 *
 * Reached only from the notice such a prompt answers with. So every way out of it, the back arrow included, leads
 * back to the text the user wanted reworded: it closes the app, or the page if that text is in this app itself.
 */
@Composable
fun RewordingSetupScreen() = FlorisScreen {
    title = stringRes(R.string.rewording_setup__title)

    val prefs by FlorisPreferenceStore
    val navController = LocalNavController.current
    val activity = LocalActivity.current
    val onTop = rememberSaveable {
        activity?.intent?.getBooleanExtra(FlorisAppActivity.EXTRA_REWORDING_SETUP_ON_TOP, false) == true
    }
    var onKeyPage by rememberSaveable { mutableStateOf(false) }

    fun close() {
        if (onTop) navController.popBackStack() else activity?.finish()
    }

    navigationIcon {
        FlorisIconButton(
            onClick = { if (onKeyPage) onKeyPage = false else close() },
            modifier = Modifier.autoMirrorForRtl(),
            icon = Icons.AutoMirrored.Filled.ArrowBack,
        )
    }

    content {
        val scope = rememberCoroutineScope()
        val accounts by prefs.dictate.providerAccounts.collectAsState()
        val transcriptionId by prefs.dictate.transcriptionProviderId.collectAsState()
        val rewordingId by prefs.dictate.rewordingProviderId.collectAsState()

        val account = accounts.getOrEmpty(rewordingId)
        val blocker = rewordingBlocker(
            account = account,
            preset = if (account.isCustom) {
                ProviderRegistry.custom(account.customBaseUrl)
            } else {
                ProviderRegistry.byId(rewordingId) ?: ProviderRegistry.OPENAI
            },
            key = rewordingKeyFor(account, accounts.getOrEmpty(transcriptionId)),
        )

        // Coming back from the credit screen via "use my own provider" lands on the key page.
        val ownKeyRequested by DictateCloud.ownKeyRequested.collectAsState()
        LaunchedEffect(ownKeyRequested) {
            if (ownKeyRequested) {
                onKeyPage = true
                DictateCloud.ownKeyRequested.value = false
            }
        }
        BackHandler { if (onKeyPage) onKeyPage = false else close() }

        fun openEditor(target: String) {
            ProviderSetupHandoff.openEditorFor = target
            ProviderSetupHandoff.forRewording = true
            navController.navigate(Routes.Settings.DictateProviders)
        }

        if (blocker == null) ReadyDialog(onDone = { close() })

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            with(FlorisStepLayoutScope(this)) {
                when {
                    onKeyPage -> OwnKeyPage(
                        forRewording = true,
                        savedKeys = accounts.accounts.filterValues { it.hasKey }.mapValues { it.value.apiKey },
                        onSaveKey = { providerId, key ->
                            onKeyPage = false
                            scope.launch {
                                val updated = accounts.edit(providerId) { it.copy(apiKey = key.trim()) }
                                prefs.dictate.providerAccounts.set(updated)
                                prefs.dictate.rewordingProviderId.set(providerId)
                            }
                        },
                    )

                    else -> {
                        StepText(stringRes(R.string.rewording_setup__intro))
                        if (transcriptionId == ProviderRegistry.LOCAL.id) {
                            Spacer(Modifier.height(8.dp))
                            StepText(stringRes(R.string.rewording_setup__dictation_stays))
                        }
                        Spacer(Modifier.height(16.dp))
                        // A few providers have too many models, changing too fast, for one of them to be the
                        // default here. Whoever picked one of those is one step short.
                        if (blocker == RewordingBlocker.NO_MODEL) {
                            val name = ProviderListing.displayNameOf(rewordingId, accounts)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = SetupCardShape,
                                colors = setupCardColors(),
                            ) {
                                MoreWayRow(
                                    icon = if (account.isCustom) Icons.Default.Dns else providerIcon(rewordingId),
                                    title = name,
                                    body = stringRes(R.string.dictate__error_no_rewording_model).format(name),
                                    onClick = { openEditor(rewordingId) },
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        OnlineWays(
                            forRewording = true,
                            onCloud = {
                                if (accounts.getOrEmpty(ProviderRegistry.CLOUD.id).hasWallet) {
                                    scope.launch {
                                        prefs.dictate.rewordingProviderId.set(ProviderRegistry.CLOUD.id)
                                    }
                                } else {
                                    DictateCloud.openedFrom = DictateCloud.OpenedFrom.REWORDING_SETUP
                                    navController.navigate(Routes.Settings.DictateCloud)
                                }
                            },
                            onOwnKey = { onKeyPage = true },
                            onServer = { openEditor(ProviderSetupHandoff.ADD_CUSTOM) },
                        )
                        Spacer(Modifier.height(24.dp))
                        StepText(stringRes(R.string.rewording_setup__hide_text))
                        Spacer(Modifier.height(12.dp))
                        SetupButton(
                            label = stringRes(R.string.rewording_setup__hide_btn),
                            icon = Icons.Default.VisibilityOff,
                            weight = ButtonWeight.PAST,
                        ) {
                            scope.launch {
                                prefs.dictate.rewordingEnabled.set(false)
                                close()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The end of it, over the page it was set up on: there is nothing left to do here, so every way out of this
 * window leads back to the text.
 */
@Composable
private fun ReadyDialog(onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        icon = { BouncingCheck(56.dp) },
        title = { Text(stringRes(R.string.rewording_setup__ready_title), textAlign = TextAlign.Center) },
        text = {
            Text(
                text = stringRes(R.string.rewording_setup__ready_text),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            SetupButton(stringRes(R.string.action__done), weight = ButtonWeight.MAIN, onClick = onDone)
        },
    )
}
