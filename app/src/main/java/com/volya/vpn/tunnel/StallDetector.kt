package com.volya.vpn.tunnel

internal class StallDetector(
    private val stallAfterMs: Long = STALL_AFTER_MS,
    private val retryAfterMs: Long = RECONNECT_RETRY_AFTER_MS
) {
    private var staleChecks = 0
    private var lastAttemptAt: Long? = null

    fun shouldReconnect(latestHandshakeMs: Long, wallNowMs: Long, monotonicNowMs: Long): Boolean {
        if (latestHandshakeMs > 0 && wallNowMs - latestHandshakeMs <= stallAfterMs) {
            staleChecks = 0
            lastAttemptAt = null
            return false
        }
        staleChecks++
        if (staleChecks < CONFIRMING_CHECKS) return false
        lastAttemptAt?.let { if (monotonicNowMs - it < retryAfterMs) return false }
        lastAttemptAt = monotonicNowMs
        return true
    }
}

internal const val STALL_POLL_INTERVAL_MS = 20_000L
internal const val STALL_AFTER_MS = 180_000L
internal const val RECONNECT_RETRY_AFTER_MS = 300_000L
private const val CONFIRMING_CHECKS = 2
