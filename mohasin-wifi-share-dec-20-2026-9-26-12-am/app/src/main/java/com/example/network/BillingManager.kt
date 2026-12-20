package com.example.network

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.ProductDetails
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface BillingUiState {
    data object Idle : BillingUiState
    data object Connecting : BillingUiState
    data class Ready(val formattedPrice: String) : BillingUiState
    data class Purchased(val orderId: String?) : BillingUiState
    data class Unavailable(val message: String) : BillingUiState
}

/**
 * Integrates Google Play BillingClient cleanly and honestly.
 * Never fakes a purchase: if Google Play or the Play Console product ID
 * (mohasin_wifi_share_pro) is not configured, reports BillingUiState.Unavailable.
 */
class BillingManager(context: Context) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val _uiState = MutableStateFlow<BillingUiState>(BillingUiState.Idle)
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    private var productDetails: ProductDetails? = null
    private var billingClient: BillingClient? = null

    fun connectAndQuery() {
        _uiState.value = BillingUiState.Connecting
        if (billingClient == null) {
            val pendingParams = PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
            billingClient = BillingClient.newBuilder(appContext)
                .setListener(this)
                .enablePendingPurchases(pendingParams)
                .build()
        }
        val client = billingClient ?: return
        if (client.isReady) {
            queryProductAndPurchases(client)
            return
        }
        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryProductAndPurchases(client)
                    } else {
                        _uiState.value = BillingUiState.Unavailable(
                            "Google Play Billing is unavailable on this device (${result.debugMessage.ifBlank { "code ${result.responseCode}" }}). " +
                                "Ensure the app is published to a Play Console track with product ID '$PRO_PRODUCT_ID'."
                        )
                    }
                }

                override fun onBillingServiceDisconnected() {
                    if (_uiState.value !is BillingUiState.Purchased) {
                        _uiState.value = BillingUiState.Unavailable(
                            "Disconnected from Google Play Billing service. Try again when online."
                        )
                    }
                }
            })
        } catch (e: Exception) {
            _uiState.value = BillingUiState.Unavailable(
                "Could not initialize Play Billing: ${e.localizedMessage ?: "Not configured"}"
            )
        }
    }

    private fun queryProductAndPurchases(client: BillingClient) {
        val purchasesParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryPurchasesAsync(purchasesParams) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val owned = purchases.firstOrNull {
                    it.products.contains(PRO_PRODUCT_ID) &&
                        it.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                if (owned != null) {
                    acknowledgeIfNeeded(client, owned)
                    _uiState.value = BillingUiState.Purchased(owned.orderId)
                    return@queryPurchasesAsync
                }
            }
            queryProductDetails(client)
        }
    }

    private fun queryProductDetails(client: BillingClient) {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRO_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        client.queryProductDetailsAsync(params) { result, detailsList ->
            val details = detailsList.firstOrNull()
            if (result.responseCode == BillingClient.BillingResponseCode.OK && details != null) {
                productDetails = details
                val price = details.oneTimePurchaseOfferDetails?.formattedPrice ?: "One-time"
                _uiState.value = BillingUiState.Ready(price)
            } else {
                _uiState.value = BillingUiState.Unavailable(
                    "Google Play Billing is not configured yet for product ID '$PRO_PRODUCT_ID'. " +
                        "Publish the signed app bundle to Google Play Console and create the one-time in-app product to enable checkout."
                )
            }
        }
    }

    fun launchPurchaseFlow(activity: Activity) {
        val client = billingClient
        val details = productDetails
        if (client == null || !client.isReady || details == null) {
            connectAndQuery()
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val result = client.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.value = BillingUiState.Unavailable(
                result.debugMessage.ifBlank { "Unable to open Google Play checkout (code ${result.responseCode})." }
            )
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val matched = purchases?.firstOrNull {
                    it.products.contains(PRO_PRODUCT_ID) &&
                        it.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                val client = billingClient
                if (matched != null && client != null) {
                    acknowledgeIfNeeded(client, matched)
                    _uiState.value = BillingUiState.Purchased(matched.orderId)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                productDetails?.oneTimePurchaseOfferDetails?.formattedPrice?.let { price ->
                    _uiState.value = BillingUiState.Ready(price)
                }
            }
            else -> {
                _uiState.value = BillingUiState.Unavailable(
                    result.debugMessage.ifBlank { "Purchase did not complete (code ${result.responseCode})." }
                )
            }
        }
    }

    private fun acknowledgeIfNeeded(client: BillingClient, purchase: Purchase) {
        if (purchase.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        client.acknowledgePurchase(params) { /* handled asynchronously */ }
    }

    fun release() {
        billingClient?.endConnection()
        billingClient = null
    }

    companion object {
        const val PRO_PRODUCT_ID = "mohasin_wifi_share_pro"
    }
}
