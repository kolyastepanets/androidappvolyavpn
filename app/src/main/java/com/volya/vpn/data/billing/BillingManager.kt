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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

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
    @ApplicationContext context: Context
) : PurchasesUpdatedListener {

    private val _purchases = MutableSharedFlow<Purchase>(extraBufferCapacity = 8)

    /** New/updated purchases from the billing flow, to be verified with the backend. */
    val purchases: SharedFlow<Purchase> = _purchases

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

    /** The base plans available under [productId], newest offer per base plan. */
    suspend fun queryPlans(productId: String): List<PlanOption> {
        if (!ensureConnected()) {
            Log.w(TAG, "queryPlans: billing not connected (app not installed from Play, outdated Play Store, or no Google account)")
            return emptyList()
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
            Log.w(TAG, "queryProductDetails failed: ${billingResult.debugMessage}")
            return emptyList()
        }

        val product = products.firstOrNull() ?: run {
            Log.w(TAG, "queryPlans: no product returned for id='$productId' (id mismatch, plan not Active, or build not recognized by Play)")
            return emptyList()
        }

        // One entry per base plan; take its first pricing phase (the recurring price).
        return product.subscriptionOfferDetails.orEmpty()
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
    }

    /** Launch the Play purchase UI for [plan]. Results arrive via [purchases]. */
    fun launchPurchase(activity: Activity, plan: PlanOption) {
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

        billingClient.launchBillingFlow(activity, params)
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
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            purchases.forEach { _purchases.tryEmit(it) }
        } else {
            Log.d(TAG, "onPurchasesUpdated: ${result.responseCode} ${result.debugMessage}")
        }
    }

    private companion object {
        const val TAG = "BillingManager"
    }
}
