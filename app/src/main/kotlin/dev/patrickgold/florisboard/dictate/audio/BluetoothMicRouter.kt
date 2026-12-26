/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/**
 * Routes audio capture through a connected Bluetooth (SCO) microphone, mirroring the legacy Dictate
 * behaviour but split out into a small, self-contained helper.
 *
 * Two code paths depending on the platform:
 *  - API 31+ uses the modern, synchronous [AudioManager.setCommunicationDevice].
 *  - API 26–30 uses the deprecated `startBluetoothSco()` and waits for the SCO-connected broadcast
 *    (with a short timeout) before the recorder is started, so we don't capture silence.
 *
 * [activate] returns true only if recording is actually routed to a Bluetooth mic; in that case the
 * caller should record from [MediaRecorder.AudioSource.VOICE_COMMUNICATION]. On false (no device,
 * timeout, error) the caller falls back to the local mic. [deactivate] must always be called once
 * recording ends, regardless of the [activate] result.
 */
class BluetoothMicRouter(context: Context) {

    private val appContext = context.applicationContext
    private val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var activated = false

    /**
     * Product name of the device [activate] routed to, null until it succeeded. Shown to the user by the
     * floating button's microphone switch; it is a name they own, so it is not for logs.
     */
    var activeDeviceName: String? = null
        private set

    /** Whether a Bluetooth SCO input device is currently present and usable. */
    fun isAvailable(): Boolean {
        if (!am.isBluetoothScoAvailableOffCall) return false
        return scoInput() != null
    }

    private fun scoInput(): AudioDeviceInfo? = runCatching {
        am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
    }.getOrNull()

    /** Attempts to route capture to the Bluetooth mic. Returns true if it is now active. */
    suspend fun activate(): Boolean {
        if (!isAvailable()) return false
        activated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activateModern()
        } else {
            activateLegacy().also { ok ->
                if (ok) activeDeviceName = scoInput()?.productName?.toString()
            }
        }
        return activated
    }

    /** Stops Bluetooth routing if it was activated. Safe to call unconditionally. */
    fun deactivate() {
        if (!activated) return
        activated = false
        activeDeviceName = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.stopBluetoothSco()
            }
        }
    }

    private fun activateModern(): Boolean {
        val device = am.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        } ?: return false
        // Deliberately without MODE_IN_COMMUNICATION, although the platform then opens the headset's voice link
        // only once our recorder runs: until the link is up it feeds that recorder from the phone's own
        // microphone, and no word is lost. Taking the mode first and waiting for the link was tried for #448
        // and measured on an A55: a second of nothing after the tap, or a word gone at the handover from the
        // phone's microphone. A headset that stays silent is answered where that is noticed, in
        // DictateController.handleCaptureRouteLost.
        val ok = runCatching { am.setCommunicationDevice(device) }.getOrDefault(false)
        Log.i("DictateLatency", "phase=btRoute mode=${am.mode} accepted=$ok")
        // The device the platform handed us first is the one capture is routed to, so it is the one named
        // when two Bluetooth devices are connected (a headset and a car).
        if (ok) activeDeviceName = device.productName?.toString()
        return ok
    }

    @Suppress("DEPRECATION")
    private suspend fun activateLegacy(): Boolean {
        if (am.isBluetoothScoOn) return true
        return try {
            withTimeout(SCO_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    val receiver = object : BroadcastReceiver() {
                        override fun onReceive(context: Context, intent: Intent) {
                            val state = intent.getIntExtra(
                                AudioManager.EXTRA_SCO_AUDIO_STATE,
                                AudioManager.SCO_AUDIO_STATE_ERROR,
                            )
                            if (state == AudioManager.SCO_AUDIO_STATE_CONNECTED && cont.isActive) {
                                runCatching { appContext.unregisterReceiver(this) }
                                cont.resume(true)
                            }
                        }
                    }
                    val filter = IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                    } else {
                        appContext.registerReceiver(receiver, filter)
                    }
                    cont.invokeOnCancellation {
                        runCatching { appContext.unregisterReceiver(receiver) }
                    }
                    am.startBluetoothSco()
                }
            }
        } catch (e: CancellationException) {
            // Timed out, or the recording was given up while waiting: the request must not stay behind, since
            // [deactivate] only takes back one that succeeded.
            runCatching { am.stopBluetoothSco() }
            if (e !is TimeoutCancellationException) throw e
            false
        }
    }

    companion object {
        private const val SCO_TIMEOUT_MS = 2500L

        /**
         * Whether a Bluetooth input for calls is connected, asked without touching the route. The floating
         * button's microphone switch uses it to decide whether to be on screen at all.
         */
        fun isInputPresent(context: Context): Boolean = BluetoothMicRouter(context).isAvailable()
    }
}
