package com.volya.vpn.data.repository

/**
 * Thrown when the backend rejects a request with HTTP 401 (missing/expired/invalid
 * JWT). The local token may still be present, so [TokenStore.isLoggedIn] can't catch
 * this — the UI branches on this exception to clear the stale session and route the
 * user back to the login screen instead of showing a generic error.
 */
class UnauthorizedException(message: String) : Exception(message)
