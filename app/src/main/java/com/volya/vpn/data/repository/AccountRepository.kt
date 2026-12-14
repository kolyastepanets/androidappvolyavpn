package com.volya.vpn.data.repository

import android.content.Context
import com.volya.vpn.R
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.EntitlementResponse

/** Reads current account + entitlement (GET /api/v1/me) for the proactive paywall. */
class AccountRepository(private val api: VolyaApi, private val context: Context) {

    suspend fun getEntitlement(): Result<EntitlementResponse> =
        try {
            Result.success(api.me())
        } catch (e: Exception) {
            Result.failure(Exception(context.getString(R.string.error_load_account, e.message.orEmpty())))
        }
}
