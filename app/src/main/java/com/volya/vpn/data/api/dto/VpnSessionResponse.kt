package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VpnSessionResponse(
    @Json(name = "vpn_session") val vpnSession: VpnSessionDto
)

@JsonClass(generateAdapter = true)
data class VpnSessionDto(
    @Json(name = "peer_id") val peerId: Long,
    @Json(name = "interface") val iface: InterfaceDto,
    @Json(name = "peer") val peer: PeerDto,
    // Present only for servers fronted by a TLS wrapper (wstunnel). Absent → connect
    // straight to the WG endpoint, so older backends and direct servers are unchanged.
    @Json(name = "transport") val transport: TransportDto? = null,
    @Json(name = "fallback_transport") val fallbackTransport: TransportDto? = null,
    @Json(name = "fallback_first") val fallbackFirst: Boolean = false,
    @Json(name = "relay_endpoint") val relayEndpoint: String? = null,
    @Json(name = "relay_first") val relayFirst: Boolean = false
)

@JsonClass(generateAdapter = true)
data class InterfaceDto(
    @Json(name = "address") val address: String,
    @Json(name = "dns") val dns: String,
    @Json(name = "mtu") val mtu: Int,
    // AmneziaWG obfuscation. Defaults keep plain-WireGuard behaviour if the server
    // omits these (e.g. an older backend), so the client is forward/backward compatible.
    @Json(name = "amnezia") val amnezia: Boolean = false,
    @Json(name = "awg") val awg: AwgDto = AwgDto()
)

@JsonClass(generateAdapter = true)
data class AwgDto(
    @Json(name = "jc") val jc: Int = 0,
    @Json(name = "jmin") val jmin: Int = 0,
    @Json(name = "jmax") val jmax: Int = 0,
    @Json(name = "s1") val s1: Int = 0,
    @Json(name = "s2") val s2: Int = 0,
    @Json(name = "h1") val h1: Int = 0,
    @Json(name = "h2") val h2: Int = 0,
    @Json(name = "h3") val h3: Int = 0,
    @Json(name = "h4") val h4: Int = 0
)

/**
 * How to reach the WG endpoint. "wss" wraps WireGuard in WebSocket-over-TLS via a local
 * wstunnel client so the traffic looks like HTTPS (defeats destination-aware DPI that
 * throttles raw foreign UDP). The app runs wstunnel on 127.0.0.1:[localPort] pointed at
 * [host]:[port][path], then sets the awg Endpoint to that local port. See docs/WSTUNNEL.md
 * in the backend repo. Defaults keep this a no-op ("direct") if the server omits fields.
 */
@JsonClass(generateAdapter = true)
data class TransportDto(
    @Json(name = "type") val type: String = "direct",
    @Json(name = "host") val host: String = "",
    @Json(name = "port") val port: Int = 443,
    @Json(name = "path") val path: String = "",
    @Json(name = "local_port") val localPort: Int = 51820,
    @Json(name = "remote_port") val remotePort: Int = 443
) {
    val isWss: Boolean get() = type == "wss"
}

@JsonClass(generateAdapter = true)
data class PeerDto(
    @Json(name = "public_key") val publicKey: String,
    @Json(name = "endpoint") val endpoint: String,
    @Json(name = "allowed_ips") val allowedIps: String,
    @Json(name = "persistent_keepalive") val persistentKeepalive: Int
)
