package info.cafferata.alltrexx

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Vrijblijvende fooienpot (3 verbruiksartikelen, dezelfde id's als iOS). Geen extra functies, puur een bedankje. */
class Fooienpot(context: Context) {
    companion object {
        val productIds = listOf(
            "info.cafferata.alltrexx.tip.klein",
            "info.cafferata.alltrexx.tip.gemiddeld",
            "info.cafferata.alltrexx.tip.groot",
        )
        fun label(id: String) = when {
            id.endsWith(".klein") -> R.string.fooi_klein
            id.endsWith(".gemiddeld") -> R.string.fooi_gemiddeld
            else -> R.string.fooi_groot
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var producten by mutableStateOf<List<ProductDetails>>(emptyList()); private set
    var laden by mutableStateOf(true); private set
    var bedankt by mutableStateOf(false)

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { r, aankopen -> if (r.responseCode == BillingClient.BillingResponseCode.OK) aankopen?.forEach { verbruik(it, true) } }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() = client.startConnection(object : BillingClientStateListener {
        override fun onBillingSetupFinished(r: BillingResult) {
            if (r.responseCode != BillingClient.BillingResponseCode.OK) { laden = false; return }
            scope.launch {
                val params = QueryProductDetailsParams.newBuilder().setProductList(productIds.map {
                    QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
                }).build()
                producten = (client.queryProductDetails(params).productDetailsList ?: emptyList())
                    .sortedBy { it.oneTimePurchaseOfferDetails?.priceAmountMicros ?: 0 }
                laden = false
                client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
                    .purchasesList.forEach { verbruik(it, false) }
            }
        }
        override fun onBillingServiceDisconnected() {}
    })

    fun stop() = client.endConnection()

    fun koop(activity: Activity, p: ProductDetails) {
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p).build())).build())
    }

    private fun verbruik(a: Purchase, toon: Boolean) {
        if (a.purchaseState != Purchase.PurchaseState.PURCHASED) return
        scope.launch {
            client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(a.purchaseToken).build())
            if (toon) bedankt = true
        }
    }
}
