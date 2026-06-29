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
    @Json(name = "peer") val peer: PeerDto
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

@JsonClass(generateAdapter = true)
data class PeerDto(
    @Json(name = "public_key") val publicKey: String,
    @Json(name = "endpoint") val endpoint: String,
    @Json(name = "allowed_ips") val allowedIps: String,
    @Json(name = "persistent_keepalive") val persistentKeepalive: Int
)
