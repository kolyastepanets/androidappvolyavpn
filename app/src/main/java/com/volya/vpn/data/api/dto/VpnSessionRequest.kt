package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VpnSessionRequest(
    @Json(name = "server_id") val serverId: Long,
    @Json(name = "device_name") val deviceName: String,
    @Json(name = "device_public_key") val devicePublicKey: String
)
