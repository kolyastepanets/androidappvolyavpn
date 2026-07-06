package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PlayPurchaseRequest(
    @Json(name = "purchase_token") val purchaseToken: String
)
