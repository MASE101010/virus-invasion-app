package com.sapirproductions.virusinvasion

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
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
import org.json.JSONArray
import org.json.JSONObject

/**
 * Google Play Billing for the one-time (non-consumable) products.
 * buy() answers true/false, restore() answers a JSON array of owned SKUs.
 */
class BillingManager(
    private val activity: Activity,
    private val onResult: (id: String, jsonResult: String) -> Unit,
    private val onPrices: (json: String) -> Unit
) : PurchasesUpdatedListener {

    companion object {
        val SKUS = listOf(
            "everything_pack", "ship_michael", "ship_shiran",
            "ship_alin", "ship_elroei", "ship_elaor"
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private val details = mutableMapOf<String, ProductDetails>()
    private var pendingBuyId: String? = null
    private var pendingBuySku: String? = null
    private var retries = 0
    private var destroyed = false

    private val client: BillingClient = BillingClient.newBuilder(activity)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() = connect()

    private fun connect(then: (() -> Unit)? = null) {
        if (destroyed) return
        if (client.isReady) { then?.invoke(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                handler.post {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        retries = 0
                        queryDetails()
                        then?.invoke()
                    } else {
                        then?.invoke()
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                if (destroyed) return
                handler.postDelayed({ connect() }, (2000L shl minOf(retries++, 5)))
            }
        })
    }

    private fun queryDetails() {
        val products = SKUS.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        client.queryProductDetailsAsync(params) { result, list ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            handler.post {
                for (d in list.productDetailsList) details[d.productId] = d
                pushPrices()
            }
        }
    }

    fun pushPrices() {
        if (details.isEmpty()) return
        val json = JSONObject()
        for ((sku, d) in details) {
            d.oneTimePurchaseOfferDetails?.formattedPrice?.let { json.put(sku, it) }
        }
        onPrices(json.toString())
    }

    fun buy(sku: String, id: String) {
        if (pendingBuyId != null) { onResult(id, "false"); return }
        connect {
            val d = details[sku]
            if (!client.isReady || d == null) {
                onResult(id, "false")
                if (client.isReady) queryDetails()
                return@connect
            }
            val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(d)
                .build()
            val flow = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(productParams))
                .build()
            pendingBuyId = id
            pendingBuySku = sku
            val r = client.launchBillingFlow(activity, flow)
            if (r.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                finishBuy(true)
            } else if (r.responseCode != BillingClient.BillingResponseCode.OK) {
                finishBuy(false)
            }
        }
    }

    private fun finishBuy(ok: Boolean) {
        val id = pendingBuyId ?: return
        pendingBuyId = null
        pendingBuySku = null
        onResult(id, ok.toString())
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        handler.post {
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    var gotIt = false
                    purchases?.forEach { p ->
                        if (p.purchaseState == Purchase.PurchaseState.PURCHASED) {
                            acknowledge(p)
                            if (p.products.contains(pendingBuySku)) gotIt = true
                        }
                    }
                    finishBuy(gotIt)
                }
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> finishBuy(true)
                else -> finishBuy(false)
            }
        }
    }

    private fun acknowledge(p: Purchase) {
        if (p.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
        client.acknowledgePurchase(params) { }
    }

    fun restore(id: String) {
        connect {
            if (!client.isReady) { onResult(id, "[]"); return@connect }
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
            client.queryPurchasesAsync(params) { result, list ->
                handler.post {
                    val owned = JSONArray()
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { p ->
                            acknowledge(p)
                            p.products.forEach { owned.put(it) }
                        }
                    }
                    onResult(id, owned.toString())
                }
            }
        }
    }

    fun destroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        if (client.isReady) client.endConnection()
    }
}
