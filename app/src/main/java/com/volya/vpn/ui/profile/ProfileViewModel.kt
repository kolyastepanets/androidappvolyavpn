package com.volya.vpn.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.volya.vpn.data.api.dto.FreeUsageDto
import com.volya.vpn.data.api.dto.SubscriptionDto
import com.volya.vpn.data.repository.AccountRepository
import com.volya.vpn.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val email: String? = null,
    // Null until the first /me check resolves.
    val subscribed: Boolean? = null,
    val subscription: SubscriptionDto? = null,
    val freeUsage: FreeUsageDto? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        // Seed with the locally cached email so the screen renders instantly and offline.
        ProfileUiState(email = authRepository.currentEmail())
    )
    val uiState: StateFlow<ProfileUiState> = _uiState

    /** Refresh account + entitlement from /api/v1/me; keeps the cached email on failure. */
    fun load() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            accountRepository.getEntitlement()
                .onSuccess { entitlement ->
                    _uiState.value = _uiState.value.copy(
                        email = entitlement.user?.email ?: _uiState.value.email,
                        subscribed = entitlement.subscribed,
                        subscription = entitlement.subscription,
                        freeUsage = entitlement.free.takeIf { entitlement.plan == "free" },
                        isLoading = false
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message
                    )
                }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
