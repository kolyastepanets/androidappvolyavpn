package com.volya.vpn.data.repository

import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.ServerDto

class ServerRepository(private val api: VolyaApi) {

    suspend fun getServers(): Result<List<ServerDto>> {
        return try {
            Result.success(api.getServers())
        } catch (e: Exception) {
            Result.failure(Exception("Failed to load servers: ${e.message}"))
        }
    }
}
