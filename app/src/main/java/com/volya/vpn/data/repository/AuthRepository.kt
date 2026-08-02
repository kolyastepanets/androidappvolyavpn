package com.volya.vpn.data.repository

import com.squareup.moshi.Moshi
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.AuthResponse
import com.volya.vpn.data.api.dto.ErrorResponse
import com.volya.vpn.data.api.dto.GoogleAuthRequest
import com.volya.vpn.data.api.dto.LoginCredentials
import com.volya.vpn.data.api.dto.LoginRequest
import com.volya.vpn.data.api.dto.SignupCredentials
import com.volya.vpn.data.api.dto.SignupRequest
import com.volya.vpn.data.local.TokenStore
import retrofit2.Response

class AuthRepository(
    private val api: VolyaApi,
    private val tokenStore: TokenStore,
    private val moshi: Moshi
) {

    private val errorAdapter = moshi.adapter(ErrorResponse::class.java)

    /**
     * Pulls the server's real error message out of a failed response body, falling
     * back to [default] when the body is missing or unparseable. The Rails API sends
     * `{ "errors": [...] }` (e.g. "Email has already been taken") on validation
     * failures — surfacing that beats a generic HTTP-code string.
     */
    private fun errorMessage(response: Response<*>, default: String): String {
        val body = try {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { errorAdapter.fromJson(it) }
        } catch (_: Exception) {
            null
        }
        val fromErrors = body?.errors?.filter { it.isNotBlank() }?.joinToString(", ")
        return fromErrors?.takeIf { it.isNotBlank() }
            ?: body?.message?.takeIf { it.isNotBlank() }
            ?: default
    }

    fun isLoggedIn(): Boolean = tokenStore.isLoggedIn()

    /** Locally cached email of the logged-in account, or null if unknown. */
    fun currentEmail(): String? = tokenStore.getEmail()

    suspend fun login(email: String, password: String): Result<AuthResponse> {
        return try {
            val response = api.login(LoginRequest(LoginCredentials(email, password)))
            if (response.isSuccessful && response.body() != null) {
                tokenStore.saveEmail(response.body()!!.user.email)
                Result.success(response.body()!!)
            } else {
                val default = when (response.code()) {
                    401 -> "Invalid email or password"
                    else -> "Login failed (${response.code()})"
                }
                Result.failure(Exception(errorMessage(response, default)))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Network error: ${e.message}"))
        }
    }

    suspend fun signup(email: String, password: String, passwordConfirmation: String): Result<AuthResponse> {
        return try {
            val response = api.signup(
                SignupRequest(SignupCredentials(email, password, passwordConfirmation))
            )
            if (response.isSuccessful && response.body() != null) {
                tokenStore.saveEmail(response.body()!!.user.email)
                Result.success(response.body()!!)
            } else {
                val default = when (response.code()) {
                    422 -> "Invalid registration details"
                    else -> "Signup failed (${response.code()})"
                }
                Result.failure(Exception(errorMessage(response, default)))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Network error: ${e.message}"))
        }
    }

    suspend fun loginWithGoogle(idToken: String): Result<AuthResponse> {
        return try {
            val response = api.googleAuth(GoogleAuthRequest(idToken))
            if (response.isSuccessful && response.body() != null) {
                tokenStore.saveEmail(response.body()!!.user.email)
                Result.success(response.body()!!)
            } else {
                val default = when (response.code()) {
                    401 -> "Google sign in failed"
                    else -> "Google sign in failed (${response.code()})"
                }
                Result.failure(Exception(errorMessage(response, default)))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Network error: ${e.message}"))
        }
    }

    suspend fun logout() {
        try {
            api.logout()
        } catch (_: Exception) {
            // Best effort — clear token regardless
        }
        tokenStore.clearToken()
    }
}
