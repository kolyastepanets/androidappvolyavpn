package com.volya.vpn.data.api

import com.volya.vpn.data.local.TokenStore
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-wide session state. Anything that discovers the session is no longer valid
 * (chiefly [AuthInterceptor] on a 401, but also proactive local checks) calls
 * [notifySessionExpired]; the UI observes [sessionExpired] and routes back to login.
 *
 * The signal is a one-shot event, not retained state, so it uses a buffered
 * [MutableSharedFlow] that can be emitted from a non-suspending context (the OkHttp
 * interceptor thread) via [MutableSharedFlow.tryEmit].
 */
@Singleton
class SessionManager @Inject constructor(
    private val tokenStore: TokenStore
) {

    private val _sessionExpired = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    /**
     * Drops the dead local session and signals observers to route to login. Safe to
     * call from any thread and idempotent — repeat calls just re-emit the event, which
     * the login navigation coalesces.
     */
    fun notifySessionExpired() {
        tokenStore.clearToken()
        _sessionExpired.tryEmit(Unit)
    }
}
