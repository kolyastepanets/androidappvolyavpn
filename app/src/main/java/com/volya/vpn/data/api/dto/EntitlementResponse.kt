package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Shared entitlement shape returned by both POST /api/v1/play_purchases and
 * GET /api/v1/me. [subscription] is null when the account has never subscribed.
 */
@JsonClass(generateAdapter = true)
data class EntitlementResponse(
    @Json(name = "subscribed") val subscribed: Boolean,
    @Json(name = "plan_key") val planKey: String? = null,
    @Json(name = "plan") val plan: String? = null,
    @Json(name = "free") val free: FreeUsageDto? = null,
    @Json(name = "subscription") val subscription: SubscriptionDto? = null,
    @Json(name = "user") val user: UserDto? = null
)

@JsonClass(generateAdapter = true)
data class SubscriptionDto(
    @Json(name = "provider") val provider: String,
    @Json(name = "plan_key") val planKey: String?,
    @Json(name = "status") val status: String,
    @Json(name = "current_period_end") val currentPeriodEnd: String?,
    @Json(name = "cancel_at_period_end") val cancelAtPeriodEnd: Boolean
)

@JsonClass(generateAdapter = true)
data class FreeUsageDto(
    @Json(name = "used_bytes") val usedBytes: Long,
    @Json(name = "cap_bytes") val capBytes: Long
)
