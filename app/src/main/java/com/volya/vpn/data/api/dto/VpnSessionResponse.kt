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
    @Json(name = "mtu") val mtu: Int
)

@JsonClass(generateAdapter = true)
data class PeerDto(
    @Json(name = "public_key") val publicKey: String,
    @Json(name = "endpoint") val endpoint: String,
    @Json(name = "allowed_ips") val allowedIps: String,
    @Json(name = "persistent_keepalive") val persistentKeepalive: Int
)
