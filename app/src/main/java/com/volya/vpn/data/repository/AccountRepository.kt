package com.volya.vpn.data.repository

import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.EntitlementResponse

/** Reads current account + entitlement (GET /api/v1/me) for the proactive paywall. */
class AccountRepository(private val api: VolyaApi) {

    suspend fun getEntitlement(): Result<EntitlementResponse> =
        try {
            Result.success(api.me())
        } catch (e: Exception) {
            Result.failure(Exception("Failed to load account: ${e.message}"))
        }
}
