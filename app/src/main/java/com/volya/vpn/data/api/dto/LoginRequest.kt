package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LoginRequest(
    @Json(name = "user") val user: LoginCredentials
)

@JsonClass(generateAdapter = true)
data class LoginCredentials(
    @Json(name = "email") val email: String,
    @Json(name = "password") val password: String
)
