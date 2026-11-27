package com.volya.vpn.data.api

import com.volya.vpn.data.api.dto.AuthResponse
import com.volya.vpn.data.api.dto.ConnectReportRequest
import com.volya.vpn.data.api.dto.EntitlementResponse
import com.volya.vpn.data.api.dto.GoogleAuthRequest
import com.volya.vpn.data.api.dto.LoginRequest
import com.volya.vpn.data.api.dto.PlayPurchaseRequest
import com.volya.vpn.data.api.dto.ServerDto
import com.volya.vpn.data.api.dto.SignupRequest
import com.volya.vpn.data.api.dto.VpnSessionRequest
import com.volya.vpn.data.api.dto.VpnSessionResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST

interface VolyaApi {

    @POST("/api/v1/signup")
    suspend fun signup(@Body request: SignupRequest): Response<AuthResponse>

    @POST("/api/v1/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("/api/v1/auth/google")
    suspend fun googleAuth(@Body request: GoogleAuthRequest): Response<AuthResponse>

    @DELETE("/api/v1/logout")
    suspend fun logout(): Response<Unit>

    @GET("/api/v1/servers")
    suspend fun getServers(): List<ServerDto>

    @POST("/api/v1/vpn_sessions")
    suspend fun createVpnSession(@Body request: VpnSessionRequest): VpnSessionResponse

    @POST("/api/v1/connect_reports")
    suspend fun createConnectReport(@Body request: ConnectReportRequest): Response<Unit>

    @GET("/api/v1/me")
    suspend fun me(): EntitlementResponse

    @POST("/api/v1/play_purchases")
    suspend fun verifyPlayPurchase(@Body request: PlayPurchaseRequest): EntitlementResponse
}
