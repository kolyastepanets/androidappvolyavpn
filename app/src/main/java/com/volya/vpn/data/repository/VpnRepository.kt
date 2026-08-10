package com.volya.vpn.data.repository

import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.VpnSessionRequest
import com.volya.vpn.data.api.dto.VpnSessionResponse
import java.net.HttpURLConnection
import org.json.JSONObject
import retrofit2.HttpException

class VpnRepository(private val api: VolyaApi) {

    suspend fun createVpnSession(
        serverId: Long,
        deviceName: String,
        devicePublicKey: String
    ): Result<VpnSessionResponse> {
        return try {
            val response = api.createVpnSession(
                VpnSessionRequest(serverId, deviceName, devicePublicKey)
            )
            Result.success(response)
        } catch (e: HttpException) {
            // 401 means the JWT is missing/expired/invalid — the local token can still be
            // present, so surface a typed failure the UI can use to bounce back to login.
            if (e.code() == HttpURLConnection.HTTP_UNAUTHORIZED) {
                return Result.failure(
                    UnauthorizedException(serverError(e) ?: "Session expired")
                )
            }
            // 402 means "no active subscription" — surface a typed failure so the UI
            // can route into the paywall rather than showing it as a plain error.
            if (e.code() == HttpURLConnection.HTTP_PAYMENT_REQUIRED) {
                return Result.failure(
                    SubscriptionRequiredException(serverError(e) ?: "Subscription required")
                )
            }
            // The API returns a human-readable reason (e.g. the device limit or an
            // account suspension) in {"error": "..."} — surface it instead of a bare
            // "HTTP 403". Fall back to the generic message if the body is missing.
            Result.failure(Exception(serverError(e) ?: "Failed to create VPN session: ${e.message}"))
        } catch (e: Exception) {
            Result.failure(Exception("Failed to create VPN session: ${e.message}"))
        }
    }

    private fun serverError(e: HttpException): String? =
        try {
            e.response()?.errorBody()?.string()?.takeIf { it.isNotBlank() }
                ?.let { JSONObject(it).optString("error").takeIf(String::isNotBlank) }
        } catch (_: Exception) {
            null
        }
}
