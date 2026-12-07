package com.volya.vpn.tunnel

import com.volya.vpn.data.api.ApiHosts
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * The probe's job is to tell a working exit from a throttled one, where "throttled"
 * means the payload trickles in below a usable rate. MockWebServer's throttleBody lets
 * us reproduce exactly that — a body that streams too slowly to finish in time — which
 * is the case that motivated the probe (TSPU choking foreign exits by destination IP).
 */
class TunnelHealthProbeTest {

    private lateinit var server: MockWebServer
    private lateinit var probe: TunnelHealthProbe

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        probe = TunnelHealthProbe(ApiHosts(listOf(server.url("/").toString()))).apply {
            // Tiny threshold + short deadline so the throttled case trips in ~1s
            // instead of the production 10s, keeping the test fast.
            minBytes = MIN_BYTES
            client = TunnelHealthProbe.buildClient(TIMEOUT_MS)
        }
    }

    @After
    fun teardown() {
        // Tolerant: the "unreachable" test shuts the server down itself.
        runCatching { server.shutdown() }
    }

    private fun bodyOf(size: Int): Buffer = Buffer().apply { write(ByteArray(size)) }

    @Test
    fun `usable when a full-size body arrives quickly`() = runTest {
        server.enqueue(MockResponse().setBody(bodyOf(MIN_BYTES.toInt() * 2)))

        assertTrue(probe.isExitUsable())
    }

    @Test
    fun `not usable when the body is throttled below the deadline`() = runTest {
        // 256 B/s can't deliver the threshold within the ~1s call timeout, so the read
        // aborts — the same shape as a destination-IP-throttled tunnel.
        server.enqueue(
            MockResponse()
                .setBody(bodyOf(MIN_BYTES.toInt() * 4))
                .throttleBody(256L, 1L, TimeUnit.SECONDS)
        )

        assertFalse(probe.isExitUsable())
    }

    @Test
    fun `not usable on a non-2xx response`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        assertFalse(probe.isExitUsable())
    }

    @Test
    fun `not usable when the body is shorter than the threshold`() = runTest {
        server.enqueue(MockResponse().setBody(bodyOf(MIN_BYTES.toInt() / 2)))

        assertFalse(probe.isExitUsable())
    }

    @Test
    fun `not usable when the server is unreachable`() = runTest {
        server.shutdown() // nothing listening → connection refused

        assertFalse(probe.isExitUsable())
    }

    private companion object {
        const val MIN_BYTES = 4L * 1024
        const val TIMEOUT_MS = 1_000L
    }
}
