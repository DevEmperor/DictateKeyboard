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

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.dictate.modelSizeLabel
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelDownloads
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.ui.RecordingWaveform
import kotlinx.coroutines.delay
import org.florisboard.lib.android.systemServiceOrNull
import org.florisboard.lib.compose.FlorisStepLayoutScope
import org.florisboard.lib.compose.stringRes

/**
 * The page the wizard is built around: the speech model arrives, and the user dictates one sentence.
 *
 * Nothing is asked here. What transcribes was chosen on the page before, a model for the phone is already on its
 * way when this one opens, and what is left to do is speak. Another model and another way are a quiet line each.
 */
@Composable
internal fun FlorisStepLayoutScope.TryItPage(
    trial: SetupTrial,
    onPhoneChosen: Boolean,
    /** Whether what was *chosen* can transcribe, which a provider from before the choice does not count for. */
    canDictate: Boolean,
    /** Whether that is a model on this phone, which has others to offer beside it. */
    onPhone: Boolean,
    /** What does the transcribing, shown under the microphone once there is something. */
    engineName: String,
    /** The model to download while nothing can transcribe yet: the first pick, or what the user chose instead. */
    model: LocalModelSpec,
    downloadStopped: Boolean,
    keyboardReady: Boolean,
    onDownload: () -> Unit,
    onStopDownload: (modelId: String) -> Unit,
    onMicTap: () -> Unit,
    onContinue: () -> Unit,
    onOtherModel: () -> Unit,
    onOtherWay: () -> Unit,
) {
    val running = runningModelDownload()
    val downloads by LocalModelDownloads.state.collectAsState()
    val conditions by rememberDownloadConditions()
    val obstacle = SetupFlow.obstacle(
        failed = downloads[model.id]?.error != null,
        network = conditions.network,
        freeBytes = conditions.freeBytes,
        modelBytes = model.totalBytes,
    )

    val byItself =
        SetupFlow.downloadsByItself(onPhoneChosen, canDictate, running != null, downloadStopped, obstacle)
    LaunchedEffect(byItself) { if (byItself) onDownload() }

    when {
        canDictate -> {
            TrialArea(trial.state, engineName, onMicTap)
            if (running != null) {
                Spacer(modifier = Modifier.height(12.dp))
                ModelDownloadCard(running, onCancel = { onStopDownload(running.modelId) })
            }
            val heard = trial.state is SetupTrial.State.Heard
            if (heard) {
                StepButton(label = stringRes(R.string.setup__try__continue_btn), onClick = onContinue)
                QuietButton(stringRes(R.string.setup__try__again_btn), onClick = onMicTap)
            }
            // Also below what was heard: gibberish is how somebody notices that the model is for the language
            // of the phone and not for the one they speak into it.
            if (onPhone) QuietButton(stringRes(R.string.setup__try__other_model_btn), onClick = onOtherModel)
            if (!heard) {
                QuietButton(stringRes(R.string.setup__try__other_way_btn), onClick = onOtherWay)
                QuietButton(stringRes(R.string.setup__try__skip_btn), onClick = onContinue)
            }
        }
        running != null -> {
            StepText(stringRes(R.string.setup__try__downloading_text))
            Spacer(modifier = Modifier.height(16.dp))
            ModelDownloadCard(running, onCancel = { onStopDownload(running.modelId) })
            StepButton(
                label = stringRes(
                    if (keyboardReady) R.string.setup__try__continue_btn else R.string.setup__try__meanwhile_btn,
                ),
                onClick = onContinue,
            )
            QuietButton(stringRes(R.string.setup__try__other_model_btn), onClick = onOtherModel)
            QuietButton(stringRes(R.string.setup__try__other_way_btn), onClick = onOtherWay)
        }
        else -> {
            StepText(stringRes(R.string.setup__provider__choice_local_body))
            Spacer(modifier = Modifier.height(16.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ModelHeading(model)
                    obstacle?.let {
                        Text(
                            text = obstacleText(it, model),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (it == SetupFlow.Obstacle.COSTS_DATA) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    FilledTonalButton(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        onClick = onDownload,
                    ) {
                        Text(stringRes(R.string.setup__provider__local_download_btn))
                    }
                }
            }
            QuietButton(stringRes(R.string.setup__try__other_model_btn), onClick = onOtherModel)
            QuietButton(stringRes(R.string.setup__try__other_way_btn), onClick = onOtherWay)
            QuietButton(stringRes(R.string.setup__provider__skip_btn), onClick = onContinue)
        }
    }
}

/** One sentence to say, one button, and then what was said. */
@Composable
private fun FlorisStepLayoutScope.TrialArea(state: SetupTrial.State, engineName: String, onMicTap: () -> Unit) {
    val step = this
    // A fixed stage for what changes: without it the button jumped away from under the thumb that has to find
    // it a second time to stop.
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 132.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (state) {
            SetupTrial.State.Ready -> step.SampleSentence(stringRes(R.string.setup__try__say_text))
            is SetupTrial.State.Failed -> step.SampleSentence(
                state.message?.ifEmpty { stringRes(R.string.setup__try__failed) }
                    ?: stringRes(R.string.setup__try__nothing_heard),
            )
            SetupTrial.State.Listening -> {
                RecordingWaveform(
                    color = MaterialTheme.colorScheme.primary,
                    paused = false,
                    frozen = false,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                step.StepText(stringRes(R.string.setup__try__listening))
            }
            SetupTrial.State.Working -> step.StepText(stringRes(R.string.dictate__voice_input_transcribing))
            is SetupTrial.State.Heard -> {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                step.StepText(stringRes(R.string.setup__try__success_text))
            }
        }
    }
    if (state !is SetupTrial.State.Heard) {
        Spacer(modifier = Modifier.height(16.dp))
        MicButton(state, onClick = onMicTap)
        Text(
            text = engineName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun FlorisStepLayoutScope.SampleSentence(lead: String) {
    StepText(lead)
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = stringRes(R.string.setup__try__sample),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun MicButton(state: SetupTrial.State, onClick: () -> Unit) {
    val listening = state == SetupTrial.State.Listening
    val working = state == SetupTrial.State.Working
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(enabled = !working, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (working) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Icon(
                imageVector = if (listening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = stringRes(
                    if (listening) R.string.dictate__voice_input_stop else R.string.setup__try__title,
                ),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** A way around the page's own button: always there, never competing with it. */
@Composable
internal fun QuietButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(modifier = modifier, onClick = onClick) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** The transcription model that is downloading right now, if one is. Smart Turn is not one. */
@Composable
internal fun runningModelDownload(): LocalModelDownloads.State? {
    val downloads by LocalModelDownloads.state.collectAsState()
    return downloads.values.firstOrNull { it.error == null && LocalModelCatalog.byId(it.modelId) != null }
}

@Composable
internal fun ModelDownloadCard(download: LocalModelDownloads.State, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            LocalModelCatalog.byId(download.modelId)?.let { ModelHeading(it) }
            LinearProgressIndicator(
                progress = { download.percent / 100f },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringRes(R.string.dictate__local_model_downloading, "percent" to download.percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) {
                    Text(stringRes(R.string.dictate__local_model_action_cancel))
                }
            }
        }
    }
}

@Composable
private fun obstacleText(obstacle: SetupFlow.Obstacle, model: LocalModelSpec): String = when (obstacle) {
    SetupFlow.Obstacle.NO_SPACE ->
        stringRes(R.string.setup__try__no_space, "size" to modelSizeLabel(model.totalBytes))
    SetupFlow.Obstacle.OFFLINE -> stringRes(R.string.setup__try__offline)
    SetupFlow.Obstacle.COSTS_DATA -> stringRes(R.string.setup__try__costs_data)
    SetupFlow.Obstacle.FAILED -> stringRes(R.string.dictate__local_model_download_failed)
}

private data class DownloadConditions(val network: SetupFlow.Network, val freeBytes: Long)

/**
 * The connection the phone is on and the room left on it, asked again every two seconds while the page is open.
 * Someone told that there is no internet goes and switches the Wi-Fi on, and the download should then start as
 * it would have.
 */
@Composable
private fun rememberDownloadConditions(): State<DownloadConditions> {
    val context = LocalContext.current
    fun now() = DownloadConditions(currentNetwork(context), context.filesDir.usableSpace)
    return produceState(initialValue = remember { now() }) {
        while (true) {
            delay(2_000L)
            value = now()
        }
    }
}

/** What would stand in the way of downloading [model] at this moment, null for nothing. */
internal fun downloadObstacle(context: Context, model: LocalModelSpec): SetupFlow.Obstacle? = SetupFlow.obstacle(
    failed = false,
    network = currentNetwork(context),
    freeBytes = context.filesDir.usableSpace,
    modelBytes = model.totalBytes,
)

private fun currentNetwork(context: Context): SetupFlow.Network {
    // Without the service there is nothing to go by, so the user decides, as on a connection that costs money.
    val manager = context.systemServiceOrNull(ConnectivityManager::class) ?: return SetupFlow.Network.METERED
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
    return when {
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true -> SetupFlow.Network.NONE
        manager.isActiveNetworkMetered -> SetupFlow.Network.METERED
        else -> SetupFlow.Network.UNMETERED
    }
}
