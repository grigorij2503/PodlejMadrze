package pl.pointblank.podlejmadrze.monetization

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.lang.ref.WeakReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.pointblank.podlejmadrze.domain.PlantRepository

enum class BillingNotice { UNAVAILABLE, PURCHASED, RESTORED, NO_PURCHASE, PENDING }

class BillingManager(context: Context, private val repository: PlantRepository, private val scope: CoroutineScope) {
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _notice = MutableStateFlow<BillingNotice?>(null)
    val notice = _notice.asStateFlow()

    private val client = BillingClient.newBuilder(context)
        .setListener(::purchaseUpdated)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun acknowledgeNotice() {
        _notice.value = null
    }

    fun purchase(activity: Activity) {
        val host = WeakReference(activity)
        connect {
            val product = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
            val query = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
            client.queryProductDetailsAsync(query) { result, products ->
                val currentActivity = host.get()
                val details = products.productDetailsList.firstOrNull()
                if (result.responseCode != BillingClient.BillingResponseCode.OK || details == null ||
                    currentActivity == null || currentActivity.isFinishing || currentActivity.isDestroyed
                ) {
                    finish(BillingNotice.UNAVAILABLE)
                    return@queryProductDetailsAsync
                }
                val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
                details.oneTimePurchaseOfferDetails?.offerToken?.takeIf(String::isNotBlank)?.let(item::setOfferToken)
                val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build()
                when (client.launchBillingFlow(currentActivity, params).responseCode) {
                    BillingClient.BillingResponseCode.OK -> Unit
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> queryOwned(silent = false)
                    BillingClient.BillingResponseCode.USER_CANCELED -> finish()
                    else -> finish(BillingNotice.UNAVAILABLE)
                }
            }
        }
    }

    fun restore(silent: Boolean = false) = connect(silent) { queryOwned(silent) }

    private fun queryOwned(silent: Boolean) {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                process(purchases, if (silent) null else BillingNotice.RESTORED, silent)
            } else {
                finish(if (silent) null else BillingNotice.UNAVAILABLE)
            }
        }
    }

    private fun purchaseUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> process(purchases.orEmpty(), BillingNotice.PURCHASED, silent = false)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> queryOwned(silent = false)
            BillingClient.BillingResponseCode.USER_CANCELED -> finish()
            else -> finish(BillingNotice.UNAVAILABLE)
        }
    }

    private fun process(purchases: List<Purchase>, success: BillingNotice?, silent: Boolean) {
        val matching = purchases.filter { PRODUCT_ID in it.products }
        val completed = matching.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        if (completed == null) {
            val feedback = if (matching.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                BillingNotice.PENDING
            } else {
                BillingNotice.NO_PURCHASE
            }
            finish(if (silent) null else feedback)
            return
        }
        scope.launch {
            try {
                repository.grantPro()
                if (!completed.isAcknowledged) {
                    val params = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(completed.purchaseToken).build()
                    client.acknowledgePurchase(params) { result ->
                        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                            // A later restore retries acknowledgement through Play.
                            android.util.Log.w("SoilSense", "Play acknowledgement will be retried")
                        }
                    }
                }
                finish(success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                finish(if (silent) null else BillingNotice.UNAVAILABLE)
            }
        }
    }

    private fun connect(silent: Boolean = false, afterConnect: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        if (client.isReady) {
            afterConnect()
        } else {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) afterConnect()
                    else finish(if (silent) null else BillingNotice.UNAVAILABLE)
                }

                override fun onBillingServiceDisconnected() {
                    if (!client.isReady) finish(if (silent) null else BillingNotice.UNAVAILABLE)
                }
            })
        }
    }

    private fun finish(notice: BillingNotice? = null) {
        _busy.value = false
        if (notice != null) _notice.value = notice
    }

    private companion object {
        const val PRODUCT_ID = "unlock_pro"
    }
}
