package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ConnectReportRequest(
    @Json(name = "connect_report") val connectReport: ConnectReportDto
)

@JsonClass(generateAdapter = true)
data class ConnectReportDto(
    @Json(name = "peer_id") val peerId: Long,
    @Json(name = "outcome") val outcome: String,
    @Json(name = "transport") val transport: String,
    @Json(name = "attempts") val attempts: Int,
    @Json(name = "duration_ms") val durationMs: Long,
    @Json(name = "network_type") val networkType: String,
    @Json(name = "error_message") val errorMessage: String? = null,
    @Json(name = "app_version") val appVersion: String,
    @Json(name = "platform") val platform: String
)
