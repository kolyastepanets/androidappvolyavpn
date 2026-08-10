package com.volya.vpn.data.api

import com.volya.vpn.data.local.TokenStore
import okhttp3.Interceptor
import okhttp3.Response
import java.net.HttpURLConnection

class AuthInterceptor(
    private val tokenStore: TokenStore,
    private val sessionManager: SessionManager
) : Interceptor {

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

        // A 401 on any authenticated call means the JWT is missing/expired/invalid:
        // clear the session and signal the UI to route to login. Auth endpoints are
        // exempt — there a 401 means "bad credentials", not "session expired".
        if (response.code == HttpURLConnection.HTTP_UNAUTHORIZED && !isAuthEndpoint(original)) {
            sessionManager.notifySessionExpired()
        }

        return response
    }

    /** True for login/signup/google — endpoints where 401 is a credential failure. */
    private fun isAuthEndpoint(request: okhttp3.Request): Boolean {
        val path = request.url.encodedPath
        return path.endsWith("/login") ||
            path.endsWith("/signup") ||
            path.endsWith("/auth/google")
    }
}
