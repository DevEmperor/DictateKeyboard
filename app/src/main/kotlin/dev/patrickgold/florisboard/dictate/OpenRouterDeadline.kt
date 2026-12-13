package dev.patrickgold.florisboard.dictate

import kotlinx.coroutines.withTimeoutOrNull

/** Bounds the whole cloud attempt, without swallowing caller cancellation or nested timeouts. */
internal suspend fun <T : Any> withOpenRouterDeadline(seconds: Int, cloud: suspend () -> T): T? =
    if (seconds <= 0) cloud() else withTimeoutOrNull(seconds * 1_000L) { cloud() }
