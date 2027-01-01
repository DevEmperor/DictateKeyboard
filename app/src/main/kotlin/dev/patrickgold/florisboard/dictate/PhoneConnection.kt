/*
 * Copyright (C) 2027 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import android.app.KeyguardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import org.florisboard.lib.android.systemServiceOrNull

/**
 * What a dictation that waits for a connection (#420) asks of the phone, see
 * [dev.patrickgold.florisboard.dictate.provider.ConnectionHold].
 */
internal object PhoneConnection {
    /**
     * Whether there is no network to send anything on. A mobile connection that is there but carries nothing counts
     * as none: the system calls it suspended, in a tunnel for one.
     *
     * Not whether the internet answers. The system's own test of that fails on a network without a way out, where a
     * server at home may well be, and in countries that block the address it asks.
     */
    fun isOffline(context: Context): Boolean {
        // Without the service there is nothing to go by, and a dictation that waits for nothing never goes out.
        val manager = context.systemServiceOrNull(ConnectivityManager::class) ?: return false
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
        // A VPN stays up when the network under it goes, and looks the same as before. So the others are asked.
        if (network.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            @Suppress("DEPRECATION") // the replacement is a callback, and this is asked once a second at most
            val networks = manager.allNetworks.mapNotNull { manager.getNetworkCapabilities(it) }
            return networks.none { !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && carries(it) }
        }
        return !carries(network)
    }

    private fun carries(network: NetworkCapabilities): Boolean {
        val suspended = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            !network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        return !suspended && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Whether the phone is on and unlocked, so that the field the dictation is for can be there. */
    fun isInUse(context: Context): Boolean =
        context.systemServiceOrNull(PowerManager::class)?.isInteractive != false &&
            context.systemServiceOrNull(KeyguardManager::class)?.isKeyguardLocked != true
}
