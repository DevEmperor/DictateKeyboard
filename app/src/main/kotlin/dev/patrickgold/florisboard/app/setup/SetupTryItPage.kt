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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.dictate.modelSizeLabel
import dev.patrickgold.florisboard.dictate.DictateController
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
 * way when this one opens, and what is left to do is speak. What else there is to do is in [TryItActions].
 */
@Composable
internal fun FlorisStepLayoutScope.TryItPage(
    trial: SetupTrial,
    onPhoneChosen: Boolean,
    /** Whether what was *chosen* can transcribe, which a provider from before the choice does not count for. */
    canDictate: Boolean,
    /** What does the transcribing, shown under the microphone once there is something. */
    engineName: String,
    /** The model to download while nothing can transcribe yet: the first pick, or what the user chose instead. */
    model: LocalModelSpec,
    downloadStopped: Boolean,
    onDownload: () -> Unit,
    onStopDownload: (modelId: String) -> Unit,
    onMicTap: () -> Unit,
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
        }
        running != null -> {
            StepText(stringRes(R.string.setup__try__downloading_text))
            Spacer(modifier = Modifier.height(16.dp))
            ModelDownloadCard(running, onCancel = { onStopDownload(running.modelId) })
        }
        else -> {
            StepText(stringRes(R.string.setup__provider__choice_local_body))
            Spacer(modifier = Modifier.height(16.dp))
            Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    ModelHeading(model)
                    obstacle?.let {
                        Text(
                            text = obstacleText(it, model.totalBytes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (it == SetupFlow.Obstacle.COSTS_DATA) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The buttons of [TryItPage]: on with it once there is something to go on with, and what to change if not. */
@Composable
internal fun TryItActions(
    trial: SetupTrial,
    canDictate: Boolean,
    downloading: Boolean,
    /** Whether a model on this phone transcribes, which has others to offer beside it. */
    onPhone: Boolean,
    keyboardReady: Boolean,
    onDownload: () -> Unit,
    onMicTap: () -> Unit,
    onContinue: () -> Unit,
    onOtherModel: () -> Unit,
    onOtherWay: () -> Unit,
) {
    val again = SetupTile(Icons.Default.Refresh, stringRes(R.string.setup__try__again_btn), onMicTap)
    val otherModel = SetupTile(Icons.Default.Translate, stringRes(R.string.setup__try__other_model_btn), onOtherModel)
    val otherWay = SetupTile(Icons.Default.SwapHoriz, stringRes(R.string.setup__try__other_way_btn), onOtherWay)
    val heard = trial.state is SetupTrial.State.Heard
    when {
        canDictate && heard -> SetupButton(
            label = stringRes(R.string.setup__try__continue_btn),
            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
            weight = ButtonWeight.MAIN,
            onClick = onContinue,
        )
        canDictate -> Unit
        downloading -> SetupButton(
            label = stringRes(
                if (keyboardReady) R.string.setup__try__continue_btn else R.string.setup__try__meanwhile_btn,
            ),
            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
            weight = ButtonWeight.MAIN,
            onClick = onContinue,
        )
        else -> SetupButton(
            label = stringRes(R.string.setup__provider__local_download_btn),
            icon = Icons.Default.Download,
            weight = ButtonWeight.MAIN,
            onClick = onDownload,
        )
    }
    // Another model also beside what was heard: gibberish is how somebody notices that the model is for the language
    // of the phone and not for the one they speak into it.
    SetupTiles(
        listOfNotNull(
            again.takeIf { canDictate && heard },
            otherModel.takeIf { onPhone || !canDictate },
            otherWay.takeIf { !(canDictate && heard) },
        ),
    )
    if (canDictate && !heard || !canDictate && !downloading) {
        SetupButton(
            label = stringRes(
                if (canDictate) R.string.setup__try__skip_btn else R.string.setup__provider__skip_btn,
            ),
            weight = ButtonWeight.PAST,
            onClick = onContinue,
        )
    }
}

/**
 * One sentence to say, one button, and then what was said.
 *
 * The sentence stays where it is while it is being read: it used to make room for the waveform the moment the
 * recording began, which is when it is needed.
 */
@Composable
private fun FlorisStepLayoutScope.TrialArea(state: SetupTrial.State, engineName: String, onMicTap: () -> Unit) {
    if (state is SetupTrial.State.Heard) return HeardBubble(state.text)
    Text(
        text = when (state) {
            SetupTrial.State.Listening -> stringRes(R.string.setup__try__listening)
            SetupTrial.State.Working -> stringRes(R.string.dictate__voice_input_transcribing)
            is SetupTrial.State.Failed -> state.message?.ifEmpty { stringRes(R.string.setup__try__failed) }
                ?: stringRes(R.string.setup__try__nothing_heard)
            else -> stringRes(R.string.setup__try__say_text)
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        // Room for the longest of them, or the button jumps away from under the thumb that has to find it a
        // second time to stop.
        minLines = 2,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringRes(R.string.setup__try__sample),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // Before and after, the row of dots it is without a voice.
            RecordingWaveform(
                color = MaterialTheme.colorScheme.primary,
                paused = state != SetupTrial.State.Listening,
                frozen = false,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(36.dp),
            )
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    MicButton(state, onClick = onMicTap)
    Text(
        text = engineName,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** What was said, as the message it would have been. The page's title and mark say the rest. */
@Composable
private fun HeardBubble(text: String) {
    val appear = remember(text) { Animatable(0f) }
    LaunchedEffect(text) {
        appear.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) {
        Surface(
            modifier = Modifier.graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                scaleX = 0.7f + 0.3f * appear.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(1f, 1f)
            },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 6.dp, bottomStart = 24.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

/** The microphone: it calls for a tap, then moves with the voice, then waits. */
@Composable
private fun MicButton(state: SetupTrial.State, onClick: () -> Unit) {
    val listening = state == SetupTrial.State.Listening
    val working = state == SetupTrial.State.Working
    val corner by animateIntAsState(if (listening) 32 else 50, label = "mic-corner")
    Box(modifier = Modifier.size(MicStage), contentAlignment = Alignment.Center) {
        when {
            listening -> VoiceRing()
            !working -> CallingRings()
        }
        Surface(
            onClick = onClick,
            enabled = !working,
            modifier = Modifier.size(MicSize).semantics { role = Role.Button },
            shape = RoundedCornerShape(corner),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (working) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (listening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = stringRes(
                            if (listening) R.string.dictate__voice_input_stop else R.string.setup__try__title,
                        ),
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
    }
}

private val MicSize = 96.dp

/** The button and the room its rings take. */
private val MicStage = 164.dp

/** Two rings that leave the button one after the other: this is the thing to tap. */
@Composable
private fun CallingRings() {
    val color = MaterialTheme.colorScheme.primary
    val phase by rememberInfiniteTransition(label = "mic-rings").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_600, easing = LinearEasing)),
        label = "mic-rings-phase",
    )
    Canvas(modifier = Modifier.size(MicStage)) {
        val from = MicSize.toPx() / 2
        val to = size.minDimension / 2
        for (offset in listOf(0f, 0.5f)) {
            val way = (phase + offset) % 1f
            drawCircle(color, radius = from + (to - from) * way, alpha = 0.35f * (1f - way))
        }
    }
}

/** As wide as the voice is loud. */
@Composable
private fun VoiceRing() {
    val color = MaterialTheme.colorScheme.primary
    val level by DictateController.audioLevel.collectAsState()
    val width = animateFloatAsState(level, spring(stiffness = Spring.StiffnessMedium), label = "voice")
    Canvas(modifier = Modifier.size(MicStage)) {
        val from = MicSize.toPx() / 2
        val to = size.minDimension / 2
        val voice = width.value.coerceIn(0f, 1f)
        drawCircle(color, radius = from + (to - from) * voice, alpha = 0.18f)
        drawCircle(color, radius = from + (to - from) * voice * 0.55f, alpha = 0.28f)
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
    val progress by animateFloatAsState(download.percent / 100f, label = "model-download")
    Card(modifier = Modifier.fillMaxWidth(), shape = SetupCardShape, colors = setupCardColors()) {
        Column(modifier = Modifier.padding(20.dp)) {
            LocalModelCatalog.byId(download.modelId)?.let { ModelHeading(it) }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringRes(R.string.dictate__local_model_downloading, "percent" to download.percent),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringRes(R.string.dictate__local_model_action_cancel))
                }
            }
        }
    }
}

@Composable
internal fun obstacleText(obstacle: SetupFlow.Obstacle, modelBytes: Long): String = when (obstacle) {
    SetupFlow.Obstacle.NO_SPACE ->
        stringRes(R.string.setup__try__no_space, "size" to modelSizeLabel(modelBytes))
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

/**
 * What would stand in the way of downloading [model] at this moment, null for nothing; [failed] when it was tried
 * and did not work, [bytes] when it is only an update.
 */
internal fun downloadObstacle(
    context: Context,
    model: LocalModelSpec,
    failed: Boolean = false,
    bytes: Long = model.totalBytes,
): SetupFlow.Obstacle? = SetupFlow.obstacle(
    failed = failed,
    network = currentNetwork(context),
    freeBytes = context.filesDir.usableSpace,
    modelBytes = bytes,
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
