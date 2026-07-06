package com.volya.vpn.ui.home

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.volya.vpn.data.api.dto.ServerDto
import com.volya.vpn.data.repository.AccountRepository
import com.volya.vpn.data.repository.AuthRepository
import com.volya.vpn.data.repository.ServerRepository
import com.volya.vpn.data.repository.SubscriptionRequiredException
import com.volya.vpn.data.repository.VpnRepository
import com.volya.vpn.tunnel.TunnelManager
import com.volya.vpn.tunnel.VpnState
import dagger.hilt.android.lifecycle.HiltViewModel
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
    // One-shot: set true to route to the paywall, cleared by onPaywallShown().
    val navigateToPaywall: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val vpnRepository: VpnRepository,
    private val authRepository: AuthRepository,
    private val accountRepository: AccountRepository,
    val tunnelManager: TunnelManager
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
                            ?: servers.find { it.displayName == tunnelManager.connectedServer.value }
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

                tunnelManager.connect(response.vpnSession, server.displayName)
            } catch (e: SubscriptionRequiredException) {
                // No active subscription: send the user to the paywall instead of a
                // dead-end error. The reactive counterpart to the proactive /me check.
                _uiState.value = _uiState.value.copy(isSubscribed = false, navigateToPaywall = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = e.message ?: "Connection failed: ${e.javaClass.simpleName}"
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
                _uiState.value = _uiState.value.copy(isSubscribed = entitlement.subscribed)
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
                    error = e.message ?: "Disconnect failed"
                )
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            if (vpnState.value == VpnState.CONNECTED) {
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
