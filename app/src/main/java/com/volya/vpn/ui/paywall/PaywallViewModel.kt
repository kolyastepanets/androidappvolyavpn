package com.volya.vpn.ui.paywall

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.volya.vpn.BuildConfig
import com.volya.vpn.R
import com.volya.vpn.data.billing.PlanOption
import com.volya.vpn.data.repository.AccountRepository
import com.volya.vpn.data.repository.BillingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlanUi(
    val title: String,
    val price: String,
    val badge: String?,
    val option: PlanOption
)

data class PaywallUiState(
    val plans: List<PlanUi> = emptyList(),
    val isLoading: Boolean = true,
    val isVerifying: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val purchased: Boolean = false
)

@HiltViewModel
class PaywallViewModel @Inject constructor(
    private val billingRepository: BillingRepository,
    private val accountRepository: AccountRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaywallUiState())
    val uiState: StateFlow<PaywallUiState> = _uiState

    // Display order + copy for each base plan (matches the backend PlanCatalog).
    private data class PlanMeta(val order: Int, val title: String, val badge: String?)
    private val planMeta = mapOf(
        "monthly" to PlanMeta(0, context.getString(R.string.plan_monthly), null),
        "yearly" to PlanMeta(1, context.getString(R.string.plan_annual), context.getString(R.string.plan_best_value))
    )

    init {
        observePurchases()
        observePurchaseErrors()
        loadPlans()
        restore()
    }

    private fun loadPlans() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            billingRepository.loadPlans(BuildConfig.PLAY_PRODUCT_ID)
                .onSuccess { options ->
                    val plans = options
                        .sortedBy { planMeta[it.basePlanId]?.order ?: Int.MAX_VALUE }
                        .map { option ->
                            val meta = planMeta[option.basePlanId]
                            PlanUi(
                                title = meta?.title ?: option.basePlanId,
                                price = option.formattedPrice,
                                badge = meta?.badge,
                                option = option
                            )
                        }
                    _uiState.value = _uiState.value.copy(plans = plans, isLoading = false)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
                }
        }
    }

    // A completed purchase (from a new flow or a restore) is verified server-side;
    // only the backend's "subscribed" verdict flips the paywall to purchased.
    private fun observePurchases() {
        viewModelScope.launch {
            billingRepository.purchases.collect { purchase ->
                _uiState.value = _uiState.value.copy(isVerifying = true, error = null)
                billingRepository.verifyPurchase(purchase.purchaseToken)
                    .onSuccess { entitlement ->
                        _uiState.value = _uiState.value.copy(
                            isVerifying = false,
                            purchased = entitlement.subscribed,
                            error = if (entitlement.subscribed) null else context.getString(R.string.paywall_purchase_pending)
                        )
                    }
                    .onFailure { e ->
                        _uiState.value = _uiState.value.copy(isVerifying = false, error = e.message)
                    }
            }
        }
    }

    // Play refusing or failing the purchase (anything but the user backing out) would
    // otherwise leave the Subscribe tap looking dead — show the reason instead.
    private fun observePurchaseErrors() {
        viewModelScope.launch {
            billingRepository.purchaseErrors.collect { message ->
                _uiState.value = _uiState.value.copy(error = message)
            }
        }
    }

    private fun restore() {
        viewModelScope.launch {
            billingRepository.restorePurchases().onSuccess { entitled ->
                if (entitled) _uiState.value = _uiState.value.copy(purchased = true)
            }
        }
    }

    fun purchase(activity: Activity, plan: PlanUi) {
        viewModelScope.launch {
            billingRepository.launchPurchase(activity, plan.option)?.let { message ->
                _uiState.value = _uiState.value.copy(error = message)
            }
        }
    }

    // Re-reads entitlement from the backend (GET /api/v1/me) so a user who just
    // subscribed on the website unlocks without restarting the app. On success we
    // flip `purchased`, which closes the paywall and returns to the connect flow.
    fun refreshEntitlement() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, error = null)
            accountRepository.getEntitlement()
                .onSuccess { entitlement ->
                    _uiState.value = _uiState.value.copy(
                        isRefreshing = false,
                        purchased = entitlement.subscribed,
                        error = if (entitlement.subscribed) null else context.getString(R.string.paywall_no_subscription_found)
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isRefreshing = false, error = e.message)
                }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
