package pl.pointblank.podlejmadrze.monetization

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import pl.pointblank.podlejmadrze.BuildConfig

@Composable
fun BannerAd(ads: AdsManager, modifier: Modifier = Modifier) {
    val ready by ads.ready.collectAsStateWithLifecycle()
    LaunchedEffect(ads) { ads.initialize() }
    if (!ready) return

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth.value.toInt()
        val orientation = LocalConfiguration.current.orientation
        if (width > 0 && constraints.hasBoundedWidth) {
            key(width, orientation) { AdaptiveBanner(width) }
        }
    }
}

@Composable
private fun AdaptiveBanner(width: Int) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val adSize = remember(context, width) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width) }
    var loaded by remember { mutableStateOf(false) }
    val view = remember(context, adSize) {
        AdView(context).apply {
            adUnitId = BuildConfig.ADMOB_BANNER_ID
            setAdSize(adSize)
            adListener = object : AdListener() {
                override fun onAdLoaded() { loaded = true }
                override fun onAdFailedToLoad(error: LoadAdError) { loaded = false }
            }
        }
    }

    if (adSize.height > 0) {
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxWidth().height(if (loaded) adSize.height.dp else 0.dp),
        )
    }
    DisposableEffect(view, owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.resume()
                Lifecycle.Event.ON_PAUSE -> view.pause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (adSize.height > 0) view.loadAd(AdRequest.Builder().build())
        onDispose {
            owner.lifecycle.removeObserver(observer)
            view.destroy()
        }
    }
}
