package com.volya.vpn.tunnel

import org.junit.Assert.assertEquals
import org.junit.Test

class StallRecoveryTest {

    @Test
    fun `premium account gets a fresh session`() {
        assertEquals(Recovery.FRESH_SESSION, recoveryAfterFailedReconnect(PlanCheck.Answered(subscribed = true)))
    }

    @Test
    fun `free or lapsed account disconnects instead of fighting another device`() {
        assertEquals(Recovery.DISCONNECT, recoveryAfterFailedReconnect(PlanCheck.Answered(subscribed = false)))
    }

    @Test
    fun `expired login disconnects`() {
        assertEquals(Recovery.DISCONNECT, recoveryAfterFailedReconnect(PlanCheck.Failed(httpCode = 401)))
    }

    @Test
    fun `unreachable or failing API restores the tunnel`() {
        assertEquals(Recovery.RESTORE, recoveryAfterFailedReconnect(PlanCheck.Failed(httpCode = null)))
        assertEquals(Recovery.RESTORE, recoveryAfterFailedReconnect(PlanCheck.Failed(httpCode = 502)))
    }

    @Test
    fun `refused sessions disconnect`() {
        listOf(401, 402, 403, 404).forEach { assertEquals("HTTP $it", Recovery.DISCONNECT, recoveryAfterSessionError(it)) }
    }

    @Test
    fun `network and server errors on a new session restore the tunnel`() {
        listOf(null, 500, 502, 503).forEach { assertEquals("HTTP $it", Recovery.RESTORE, recoveryAfterSessionError(it)) }
    }
}
