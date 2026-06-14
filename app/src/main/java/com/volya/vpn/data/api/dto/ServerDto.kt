package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ServerDto(
    @Json(name = "id") val id: Long,
    @Json(name = "country") val country: String,
    @Json(name = "name") val name: String
) {
    val flagEmoji: String
        get() = when (country.lowercase()) {
            "usa" -> "\uD83C\uDDFA\uD83C\uDDF8"
            "ukraine" -> "\uD83C\uDDFA\uD83C\uDDE6"
            else -> "\uD83C\uDF10"
        }

    val displayName: String
        get() = "$flagEmoji $name"
}
