package com.volya.vpn.data.api

import com.volya.vpn.data.local.TokenStore
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val tokenStore: TokenStore) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()

        val request = tokenStore.getToken()?.let { token ->
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } ?: original

        val response = chain.proceed(request)

        // Extract JWT from Authorization header on login/signup responses
        response.header("Authorization")?.let { authHeader ->
            val token = authHeader.removePrefix("Bearer ").trim()
            if (token.isNotEmpty()) {
                tokenStore.saveToken(token)
            }
        }

        return response
    }
}
