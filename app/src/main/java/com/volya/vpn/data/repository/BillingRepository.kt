package com.volya.vpn.data.repository

import android.app.Activity
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.EntitlementResponse
import com.volya.vpn.data.api.dto.PlayPurchaseRequest
import com.volya.vpn.data.billing.BillingManager
import com.volya.vpn.data.billing.PlanOption
import org.json.JSONObject
import retrofit2.HttpException

/**
 * Bridges Google Play [BillingManager] and the backend: lists plans, launches the
 * billing flow, and submits purchase tokens for server-side verification (which is
 * what actually grants entitlement — the client never acknowledges locally).
 */
class BillingRepository(
    private val api: VolyaApi,
    private val billingManager: BillingManager
) {

    val purchases = billingManager.purchases

    val purchaseErrors = billingManager.purchaseErrors

    /**
     * Start the Play purchase UI; the resulting purchase arrives via [purchases].
     * Returns an error message if Play wouldn't open the sheet.
     */
    suspend fun launchPurchase(activity: Activity, plan: PlanOption): String? =
        billingManager.launchPurchase(activity, plan)

    suspend fun loadPlans(productId: String): Result<List<PlanOption>> =
        try {
            Result.success(billingManager.queryPlans(productId))
        } catch (e: Exception) {
            Result.failure(Exception("Failed to load plans: ${e.message}"))
        }

    /** Send a Play purchase token to the backend, which verifies + acknowledges it. */
    suspend fun verifyPurchase(purchaseToken: String): Result<EntitlementResponse> =
        try {
            Result.success(api.verifyPlayPurchase(PlayPurchaseRequest(purchaseToken)))
        } catch (e: HttpException) {
            Result.failure(Exception(serverError(e) ?: "Purchase verification failed: ${e.message}"))
        } catch (e: Exception) {
            Result.failure(Exception("Purchase verification failed: ${e.message}"))
        }

    /** Re-verify purchases the account already owns (e.g. after reinstall). */
    suspend fun restorePurchases(): Result<Boolean> =
        try {
            var entitled = false
            billingManager.queryActivePurchases().forEach { purchase ->
                verifyPurchase(purchase.purchaseToken).getOrNull()?.let { entitled = entitled || it.subscribed }
            }
            Result.success(entitled)
        } catch (e: Exception) {
            Result.failure(Exception("Failed to restore purchases: ${e.message}"))
        }

    private fun serverError(e: HttpException): String? =
        try {
            e.response()?.errorBody()?.string()?.takeIf { it.isNotBlank() }
                ?.let { JSONObject(it).optString("error").takeIf(String::isNotBlank) }
        } catch (_: Exception) {
            null
        }
}
