package com.volya.vpn.data.repository

import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.VpnSessionRequest
import com.volya.vpn.data.api.dto.VpnSessionResponse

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
        } catch (e: Exception) {
            Result.failure(Exception("Failed to create VPN session: ${e.message}"))
        }
    }
}
