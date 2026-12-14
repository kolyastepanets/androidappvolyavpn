package com.volya.vpn.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryPurchasesAsync
import com.volya.vpn.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * One purchasable base plan of the subscription product, flattened for the UI. Keeps
 * the underlying [ProductDetails] + offer token so [BillingManager.launchPurchase]
 * can start the billing flow without the UI touching billing types.
 */
data class PlanOption(
    val basePlanId: String,
    val offerToken: String,
    val formattedPrice: String,
    val billingPeriod: String,
    val productDetails: ProductDetails
)

/**
 * Thin wrapper around Play [BillingClient]. Owns the single client, surfaces new
 * purchases as a flow (verified server-side by the repository — we never acknowledge
 * locally), and exposes suspend helpers for querying plans and restoring purchases.
 */
@Singleton
class BillingManager @Inject constructor(
    @ApplicationContext private val context: Context
) : PurchasesUpdatedListener {

    private val _purchases = MutableSharedFlow<Purchase>(extraBufferCapacity = 8)

    /** New/updated purchases from the billing flow, to be verified with the backend. */
    val purchases: SharedFlow<Purchase> = _purchases

    private val _purchaseErrors = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Billing-flow failures other than the user backing out, for the UI to surface. */
    val purchaseErrors: SharedFlow<String> = _purchaseErrors

    private val billingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .build()

    /** Connect (idempotent) so callers can `if (!ensureConnected()) return`. */
    suspend fun ensureConnected(): Boolean {
        if (billingClient.isReady) return true

        return suspendCancellableCoroutine { cont ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /**
     * The base plans available under [productId], newest offer per base plan. Throws
     * with a readable reason instead of returning an empty list, so the paywall can say
     * *why* there are no plans (there is no other way to see it without adb).
     */
    suspend fun queryPlans(productId: String): List<PlanOption> {
        if (!ensureConnected()) {
            throw IllegalStateException(
                "can't connect to Google Play billing (app not installed from Play, outdated Play Store, or no Google account)"
            )
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(productId)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()

        // Billing 8 hands back a QueryProductDetailsResult (found + unfetched products)
        // instead of a bare list, so call the async API directly rather than relying on
        // the ktx wrapper's result shape.
        val (billingResult, products) = suspendCancellableCoroutine { cont ->
            billingClient.queryProductDetailsAsync(params) { billingResult, queryResult ->
                if (cont.isActive) cont.resume(billingResult to queryResult.productDetailsList)
            }
        }
        if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            throw IllegalStateException(describe(billingResult))
        }

        val product = products.firstOrNull() ?: throw IllegalStateException(
            "subscription '$productId' not found on Google Play (wrong ID, not active yet, or not available in your country)"
        )

        // One entry per base plan; take its first pricing phase (the recurring price).
        val plans = product.subscriptionOfferDetails.orEmpty()
            .mapNotNull { offer ->
                val phase = offer.pricingPhases.pricingPhaseList.firstOrNull() ?: return@mapNotNull null
                PlanOption(
                    basePlanId = offer.basePlanId,
                    offerToken = offer.offerToken,
                    formattedPrice = phase.formattedPrice,
                    billingPeriod = phase.billingPeriod,
                    productDetails = product
                )
            }
            // Collapse multiple offers for the same base plan to one (first wins).
            .distinctBy { it.basePlanId }

        if (plans.isEmpty()) {
            throw IllegalStateException(
                "subscription '$productId' has no active base plans available in your country"
            )
        }
        return plans
    }

    /**
     * Launch the Play purchase UI for [plan]. Results arrive via [purchases]; returns an
     * error message when Play refuses to open the sheet (otherwise the tap does nothing).
     */
    suspend fun launchPurchase(activity: Activity, plan: PlanOption): String? {
        // The connection can drop while the paywall sits open; reconnect before launching.
        if (!ensureConnected()) {
            return context.getString(R.string.error_billing_unavailable)
        }

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(plan.productDetails)
                        .setOfferToken(plan.offerToken)
                        .build()
                )
            )
            .build()

        val result = billingClient.launchBillingFlow(activity, params)
        if (result.responseCode == BillingClient.BillingResponseCode.OK) return null

        Log.w(TAG, "launchBillingFlow failed: ${result.responseCode} ${result.debugMessage}")
        return describe(result)
    }

    /** Purchases the account already owns — used to restore/re-verify on screen open. */
    suspend fun queryActivePurchases(): List<Purchase> {
        if (!ensureConnected()) return emptyList()

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val result = billingClient.queryPurchasesAsync(params)
        return result.purchasesList.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when {
            result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null ->
                purchases.forEach { _purchases.tryEmit(it) }
            result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED ->
                Log.d(TAG, "onPurchasesUpdated: user canceled")
            else -> {
                Log.w(TAG, "onPurchasesUpdated: ${result.responseCode} ${result.debugMessage}")
                _purchaseErrors.tryEmit(describe(result))
            }
        }
    }

    private fun describe(result: BillingResult): String =
        context.getString(R.string.error_play_billing, result.responseCode) +
            result.debugMessage.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()

    private companion object {
        const val TAG = "BillingManager"
    }
}
