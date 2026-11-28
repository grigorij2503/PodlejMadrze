package pl.pointblank.podlejmadrze.monetization

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import java.lang.ref.WeakReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import pl.pointblank.podlejmadrze.BuildConfig
import pl.pointblank.podlejmadrze.domain.PlantRepository

enum class RewardResult { EARNED, UNAVAILABLE, DISMISSED }

class AdsManager(
    private val context: Context,
    private val repository: PlantRepository,
    private val scope: CoroutineScope,
) {
    private val _ready = MutableStateFlow(false)
    val ready = _ready.asStateFlow()
    private var initializing = false
    private val _rewardBusy = MutableStateFlow(false)
    val rewardBusy = _rewardBusy.asStateFlow()

    fun initialize() {
        if (initializing || _ready.value) return
        initializing = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    MobileAds.initialize(context) { _ready.value = true }
                }
            } catch (failure: RuntimeException) {
                if (failure is CancellationException) throw failure
                android.util.Log.w("SoilSense", "Mobile Ads initialization failed", failure)
                initializing = false
            }
        }
    }

    fun watchForSlot(activity: Activity, onResult: (RewardResult) -> Unit) {
        if (_rewardBusy.value) return
        _rewardBusy.value = true
        val host = WeakReference(activity)
        initialize()
        scope.launch {
            if (withTimeoutOrNull(35_000) { ready.first { it } } == null) {
                finish(RewardResult.UNAVAILABLE, onResult)
                return@launch
            }
            RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdFailedToLoad(error: LoadAdError) = finish(RewardResult.UNAVAILABLE, onResult)

                    override fun onAdLoaded(ad: RewardedAd) {
                        val currentActivity = host.get()
                        if (currentActivity == null || currentActivity.isFinishing || currentActivity.isDestroyed) {
                            finish(RewardResult.UNAVAILABLE, onResult)
                            return
                        }
                        var earned = false
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() {
                                if (!earned) finish(RewardResult.DISMISSED, onResult)
                            }

                            override fun onAdFailedToShowFullScreenContent(error: AdError) =
                                finish(RewardResult.UNAVAILABLE, onResult)
                        }
                        ad.show(currentActivity) {
                            if (!earned) {
                                earned = true
                                scope.launch {
                                    try {
                                        repository.grantRewardSlot()
                                        finish(RewardResult.EARNED, onResult)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        finish(RewardResult.UNAVAILABLE, onResult)
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }

    private fun finish(result: RewardResult, callback: (RewardResult) -> Unit) {
        _rewardBusy.value = false
        callback(result)
    }
}
