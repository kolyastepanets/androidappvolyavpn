package com.volya.vpn.data.repository

import android.content.Context
import com.volya.vpn.R
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.ServerDto

class ServerRepository(private val api: VolyaApi, private val context: Context) {

    suspend fun getServers(): Result<List<ServerDto>> {
        return try {
            Result.success(api.getServers())
        } catch (e: Exception) {
            Result.failure(Exception(context.getString(R.string.error_load_servers, e.message.orEmpty())))
        }
    }
}
