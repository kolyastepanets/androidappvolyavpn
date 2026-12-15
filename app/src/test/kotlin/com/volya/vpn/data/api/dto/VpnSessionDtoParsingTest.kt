package com.volya.vpn.data.api.dto

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnSessionDtoParsingTest {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val sessionAdapter = moshi.adapter(VpnSessionResponse::class.java)

    private fun sessionJson(extra: String = "") = """
        {"vpn_session": {
          "peer_id": 45,
          "interface": {"address": "10.8.0.21/32", "dns": "1.1.1.1", "mtu": 1200},
          "peer": {"public_key": "key", "endpoint": "130.0.238.92:51820",
                   "allowed_ips": "0.0.0.0/0, ::/0", "persistent_keepalive": 25}
          $extra
        }}
    """.trimIndent()

    @Test
    fun `plain session has no transport blocks`() {
        val session = sessionAdapter.fromJson(sessionJson())!!.vpnSession

        assertNull(session.transport)
        assertNull(session.fallbackTransport)
        assertFalse(session.fallbackFirst)
        assertNull(session.relayEndpoint)
        assertFalse(session.relayFirst)
    }

    @Test
    fun `relay_endpoint and relay_first are parsed`() {
        val session = sessionAdapter.fromJson(
            sessionJson(""", "relay_endpoint": "185.200.84.45:41642", "relay_first": true""")
        )!!.vpnSession

        assertEquals("185.200.84.45:41642", session.relayEndpoint)
        assertTrue(session.relayFirst)
    }

    @Test
    fun `fallback_first is parsed`() {
        val session = sessionAdapter.fromJson(sessionJson(""", "fallback_first": true"""))!!.vpnSession

        assertTrue(session.fallbackFirst)
    }

    @Test
    fun `fallback_transport is parsed with its remote_port`() {
        val session = sessionAdapter.fromJson(
            sessionJson(
                """, "fallback_transport": {"type": "wss", "host": "front.example", "port": 443,
                     "path": "secret", "local_port": 51820, "remote_port": 51820}"""
            )
        )!!.vpnSession

        assertNull(session.transport)
        val fallback = session.fallbackTransport!!
        assertTrue(fallback.isWss)
        assertEquals("front.example", fallback.host)
        assertEquals("secret", fallback.path)
        assertEquals(51820, fallback.remotePort)
    }

    @Test
    fun `transport without remote_port keeps the legacy 443 remote`() {
        val session = sessionAdapter.fromJson(
            sessionJson(
                """, "transport": {"type": "wss", "host": "front.example", "port": 443,
                     "path": "secret", "local_port": 51820}"""
            )
        )!!.vpnSession

        assertEquals(443, session.transport!!.remotePort)
        assertNull(session.fallbackTransport)
    }

    @Test
    fun `connect report serializes snake_case keys and omits a null error`() {
        val json = moshi.adapter(ConnectReportRequest::class.java).toJson(
            ConnectReportRequest(
                ConnectReportDto(
                    peerId = 45,
                    outcome = "handshake_timeout",
                    transport = "direct",
                    attempts = 3,
                    durationMs = 25_400,
                    networkType = "wifi",
                    appVersion = "1.0.12 (13)",
                    platform = "android"
                )
            )
        )

        assertTrue(json.startsWith("{\"connect_report\":{"))
        assertTrue(json.contains("\"peer_id\":45"))
        assertTrue(json.contains("\"duration_ms\":25400"))
        assertTrue(json.contains("\"network_type\":\"wifi\""))
        assertTrue(json.contains("\"app_version\":\"1.0.12 (13)\""))
        assertFalse(json.contains("error_message"))
    }
}
