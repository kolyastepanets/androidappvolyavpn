package com.volya.vpn.ui.home

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.volya.vpn.R
import com.volya.vpn.data.api.SessionManager
import com.volya.vpn.data.api.dto.FreeUsageDto
import com.volya.vpn.data.api.dto.ServerDto
import com.volya.vpn.data.repository.AccountRepository
import com.volya.vpn.data.repository.AuthRepository
import com.volya.vpn.data.repository.ServerRepository
import com.volya.vpn.data.repository.SubscriptionRequiredException
import com.volya.vpn.data.repository.UnauthorizedException
import com.volya.vpn.data.repository.VpnRepository
import com.volya.vpn.data.telemetry.ConnectReporter
import com.volya.vpn.tunnel.ExitUnreachableException
import com.volya.vpn.tunnel.HandshakeTimeoutException
import com.volya.vpn.tunnel.TunnelConnectException
import com.volya.vpn.tunnel.TunnelManager
import com.volya.vpn.tunnel.VpnState
import com.volya.vpn.ui.components.label
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val servers: List<ServerDto> = emptyList(),
    val selectedServer: ServerDto? = null,
    val isLoadingServers: Boolean = false,
    val isConnecting: Boolean = false,
    val error: String? = null,
    val isLoggedOut: Boolean = false,
    // Null until the first /me check resolves; false shows the "Subscribe" affordance.
    val isSubscribed: Boolean? = null,
    val freeUsage: FreeUsageDto? = null,
    // One-shot: set true to route to the paywall, cleared by onPaywallShown().
    val navigateToPaywall: Boolean = false,
    // Set when the picked exit handshaked but is being throttled from this network;
    // drives a "switch to another location" prompt. Cleared by dismissSuggestion().
    val connectionSuggestion: ConnectionSuggestion? = null
)

/**
 * A throttled-exit prompt: [failedServer] is the exit that couldn't carry traffic,
 * [alternative] is a location to offer instead (a Ukraine exit when available, since
 * foreign-destination throttling doesn't touch it), or null if none is available.
 */
data class ConnectionSuggestion(
    val failedServer: ServerDto,
    val alternative: ServerDto?
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val vpnRepository: VpnRepository,
    private val authRepository: AuthRepository,
    private val accountRepository: AccountRepository,
    private val sessionManager: SessionManager,
    private val connectReporter: ConnectReporter,
    val tunnelManager: TunnelManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    val vpnState: StateFlow<VpnState> = tunnelManager.state
    val connectedServer: StateFlow<String?> = tunnelManager.connectedServer

    fun refreshServers() {
        viewModelScope.launch {
            // Show the spinner only on first load; background refreshes keep the current list visible.
            if (_uiState.value.servers.isEmpty()) {
                _uiState.value = _uiState.value.copy(isLoadingServers = true)
            }
            serverRepository.getServers()
                .onSuccess { servers ->
                    val selected = _uiState.value.selectedServer
                    // Keep the current pick; otherwise, if the tunnel is already up
                    // (e.g. the ViewModel was recreated while connected), restore the
                    // selection from the connected server so the UI isn't left showing
                    // "Connected" with no server selected. Fall back to the first server.
                    _uiState.value = _uiState.value.copy(
                        servers = servers,
                        selectedServer = servers.find { it.id == selected?.id }
                            ?: servers.find { it.label(context) == tunnelManager.connectedServer.value }
                            ?: servers.firstOrNull(),
                        isLoadingServers = false
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingServers = false,
                        error = e.message
                    )
                }
        }
    }

    fun selectServer(server: ServerDto) {
        _uiState.value = _uiState.value.copy(selectedServer = server)
    }

    /**
     * Pick a location to suggest when [failed] turns out to be throttled: prefer a
     * Ukraine exit (foreign-destination throttling doesn't touch it), otherwise any
     * other server. Null if [failed] is the only server available.
     */
    private fun suggestAlternative(failed: ServerDto?): ServerDto? {
        val servers = _uiState.value.servers
        return servers.firstOrNull {
            it.country.equals("ukraine", ignoreCase = true) && it.id != failed?.id
        } ?: servers.firstOrNull { it.id != failed?.id }
    }

    /** Dismiss the throttled-exit prompt (user declined or accepted the alternative). */
    fun dismissSuggestion() {
        _uiState.value = _uiState.value.copy(connectionSuggestion = null)
    }

    /**
     * Flag the connect flow as in progress as soon as the user taps Connect, before the
     * VPN consent dialog and the create-session request. This drives the spinner and keeps
     * the button from doing anything on repeat taps. Cleared by [connect] or [cancelConnecting].
     */
    fun startConnecting() {
        _uiState.value = _uiState.value.copy(isConnecting = true)
    }

    /** Undo [startConnecting] when the user declines the system VPN consent dialog. */
    fun cancelConnecting() {
        _uiState.value = _uiState.value.copy(isConnecting = false)
    }

    fun connect() {
        // Guard against a locally-cleared session (e.g. the token was wiped after a
        // prior 401): bounce straight to login rather than attempting a doomed request.
        // No network hits here, so the interceptor won't fire — signal expiry directly.
        if (!authRepository.isLoggedIn()) {
            _uiState.value = _uiState.value.copy(isConnecting = false)
            sessionManager.notifySessionExpired()
            return
        }
        val server = _uiState.value.selectedServer ?: run {
            _uiState.value = _uiState.value.copy(isConnecting = false)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(error = null, isConnecting = true)
            try {
                val publicKey = tunnelManager.getPublicKey()
                val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}"

                val response = vpnRepository.createVpnSession(
                    serverId = server.id,
                    deviceName = deviceName,
                    devicePublicKey = publicKey
                ).getOrThrow()

                val session = response.vpnSession
                val report = connectReporter.begin(session.peerId)
                try {
                    val stats = tunnelManager.connect(session, server.label(context))
                    connectReporter.connected(report, stats)
                } catch (e: TunnelConnectException) {
                    connectReporter.failed(report, e)
                    throw e.cause
                }
            } catch (e: ExitUnreachableException) {
                // The exit handshaked but is throttled from this network. Offer a
                // different location instead of a bare error the user can't act on.
                _uiState.value = _uiState.value.copy(
                    connectionSuggestion = ConnectionSuggestion(
                        failedServer = server,
                        alternative = suggestAlternative(server)
                    )
                )
            } catch (e: SubscriptionRequiredException) {
                // No active subscription: send the user to the paywall instead of a
                // dead-end error. The reactive counterpart to the proactive /me check.
                _uiState.value = _uiState.value.copy(isSubscribed = false, navigateToPaywall = true)
            } catch (e: UnauthorizedException) {
                // The token was rejected (expired/invalid). The AuthInterceptor has
                // already cleared the session and signalled the router to go to login,
                // so just swallow the error here — no dead-end snackbar.
            } catch (e: HandshakeTimeoutException) {
                _uiState.value = _uiState.value.copy(
                    error = context.getString(R.string.error_handshake_timeout)
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = e.message ?: context.getString(R.string.error_connection_failed, e.javaClass.simpleName)
                )
            } finally {
                _uiState.value = _uiState.value.copy(isConnecting = false)
            }
        }
    }

    /** Proactively learn entitlement so the UI can offer "Subscribe" before a connect. */
    fun checkEntitlement() {
        viewModelScope.launch {
            accountRepository.getEntitlement().onSuccess { entitlement ->
                _uiState.value = _uiState.value.copy(
                    isSubscribed = entitlement.subscribed,
                    freeUsage = entitlement.free.takeIf { entitlement.plan == "free" }
                )
            }
        }
    }

    /** Open the paywall from an explicit "Subscribe" tap. */
    fun openPaywall() {
        _uiState.value = _uiState.value.copy(navigateToPaywall = true)
    }

    /** Clear the one-shot navigation flag once the paywall has been shown. */
    fun onPaywallShown() {
        _uiState.value = _uiState.value.copy(navigateToPaywall = false)
    }

    fun disconnect() {
        viewModelScope.launch {
            try {
                tunnelManager.disconnect()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = e.message ?: context.getString(R.string.error_disconnect_failed)
                )
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            if (vpnState.value != VpnState.DISCONNECTED) {
                tunnelManager.disconnect()
            }
            authRepository.logout()
            _uiState.value = _uiState.value.copy(isLoggedOut = true)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
