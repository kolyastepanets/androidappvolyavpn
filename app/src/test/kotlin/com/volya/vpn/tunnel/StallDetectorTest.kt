package com.volya.vpn.tunnel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StallDetectorTest {

    private val wallNow = 1_800_000_000_000L
    private val fresh = wallNow - 60_000L
    private val stale = wallNow - STALL_AFTER_MS - 1_000L

    @Test
    fun `fresh handshake never reconnects`() {
        val detector = StallDetector()
        repeat(5) { assertFalse(detector.shouldReconnect(fresh, wallNow, it * STALL_POLL_INTERVAL_MS)) }
    }

    @Test
    fun `stale handshake reconnects on the second check`() {
        val detector = StallDetector()
        assertFalse(detector.shouldReconnect(stale, wallNow, 0))
        assertTrue(detector.shouldReconnect(stale, wallNow, STALL_POLL_INTERVAL_MS))
    }

    @Test
    fun `missing handshake counts as stale`() {
        val detector = StallDetector()
        assertFalse(detector.shouldReconnect(0, wallNow, 0))
        assertTrue(detector.shouldReconnect(0, wallNow, STALL_POLL_INTERVAL_MS))
    }

    @Test
    fun `a fresh handshake between checks restarts the confirmation`() {
        val detector = StallDetector()
        assertFalse(detector.shouldReconnect(stale, wallNow, 0))
        assertFalse(detector.shouldReconnect(fresh, wallNow, STALL_POLL_INTERVAL_MS))
        assertFalse(detector.shouldReconnect(stale, wallNow, 2 * STALL_POLL_INTERVAL_MS))
        assertTrue(detector.shouldReconnect(stale, wallNow, 3 * STALL_POLL_INTERVAL_MS))
    }

    @Test
    fun `after a failed reconnect waits before trying again`() {
        val detector = StallDetector()
        detector.shouldReconnect(0, wallNow, 0)
        assertTrue(detector.shouldReconnect(0, wallNow, STALL_POLL_INTERVAL_MS))
        assertFalse(detector.shouldReconnect(0, wallNow, 2 * STALL_POLL_INTERVAL_MS))
        assertFalse(detector.shouldReconnect(0, wallNow, STALL_POLL_INTERVAL_MS + RECONNECT_RETRY_AFTER_MS - 1))
        assertTrue(detector.shouldReconnect(0, wallNow, STALL_POLL_INTERVAL_MS + RECONNECT_RETRY_AFTER_MS))
    }

    @Test
    fun `recovery clears the retry wait`() {
        val detector = StallDetector()
        detector.shouldReconnect(stale, wallNow, 0)
        assertTrue(detector.shouldReconnect(stale, wallNow, STALL_POLL_INTERVAL_MS))
        assertFalse(detector.shouldReconnect(fresh, wallNow, 2 * STALL_POLL_INTERVAL_MS))
        assertFalse(detector.shouldReconnect(stale, wallNow, 3 * STALL_POLL_INTERVAL_MS))
        assertTrue(detector.shouldReconnect(stale, wallNow, 4 * STALL_POLL_INTERVAL_MS))
    }
}
