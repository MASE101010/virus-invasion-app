package com.sapirproductions.virusinvasion

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * כל הטיפול ב-AdMob: הסכמה (UMP), באנר, פרסומת מעבר ופרסומת מתגמלת.
 * המזהים מגיעים מ-admob.properties דרך BuildConfig.
 */
class AdsManager(
    private val activity: Activity,
    private val bannerContainer: FrameLayout,
    private val onRewardResult: (requestId: String, success: Boolean) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val consentInfo: ConsentInformation =
        UserMessagingPlatform.getConsentInformation(activity)
    private val sdkStarted = AtomicBoolean(false)

    private var banner: AdView? = null
    private var bannerWanted = false
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var rewardedInterstitial: RewardedInterstitialAd? = null
    private var interstitialRetries = 0
    private var rewardedRetries = 0
    private var destroyed = false

    @Volatile
    var isRewardedReady: Boolean = !BuildConfig.ADS_ENABLED
        private set

    val isPrivacyOptionsRequired: Boolean
        get() = BuildConfig.ADS_ENABLED &&
            consentInfo.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun start() {
        if (!BuildConfig.ADS_ENABLED) {
            bannerContainer.visibility = View.GONE
            return
        }
        val params = ConsentRequestParameters.Builder().build()
        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { startSdk() }
            },
            { startSdk() }
        )
        // אם כבר יש הסכמה מהפעלה קודמת, אפשר להתחיל מיד
        if (consentInfo.canRequestAds()) startSdk()
    }

    private fun startSdk() {
        if (destroyed || !consentInfo.canRequestAds()) return
        if (!sdkStarted.compareAndSet(false, true)) return

        val childTag = if (BuildConfig.CHILD_DIRECTED)
            RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE
        else
            RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED

        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setMaxAdContentRating(BuildConfig.MAX_AD_RATING)
                .setTagForChildDirectedTreatment(childTag)
                .build()
        )

        Thread {
            MobileAds.initialize(activity) {
                handler.post {
                    if (destroyed) return@post
                    loadBanner()
                    loadInterstitial()
                    loadRewarded()
                }
            }
        }.start()
    }

    private fun request(): AdRequest = AdRequest.Builder().build()

    private fun retryDelay(attempt: Int): Long = min(60_000L, 5_000L * (1L shl min(attempt, 4)))

    // ---------- באנר ----------
    private fun loadBanner() {
        bannerContainer.post {
            if (destroyed) return@post
            val metrics = activity.resources.displayMetrics
            val widthPx = if (bannerContainer.width > 0) bannerContainer.width else metrics.widthPixels
            val widthDp = (widthPx / metrics.density).toInt()
            val adView = AdView(activity).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp))
            }
            bannerContainer.removeAllViews()
            bannerContainer.addView(adView)
            bannerContainer.visibility = if (bannerWanted) View.VISIBLE else View.GONE
            adView.loadAd(request())
            banner = adView
        }
    }

    fun setBannerVisible(visible: Boolean) {
        bannerWanted = visible
        if (!BuildConfig.ADS_ENABLED) return
        bannerContainer.visibility = if (visible && banner != null) View.VISIBLE else View.GONE
    }

    // ---------- פרסומת מעבר ----------
    private fun loadInterstitial() {
        if (destroyed) return
        InterstitialAd.load(
            activity, BuildConfig.ADMOB_INTERSTITIAL_ID, request(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    interstitialRetries = 0
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null
                    handler.postDelayed({ loadInterstitial() }, retryDelay(interstitialRetries++))
                }
            }
        )
    }

    fun showInterstitial(requestId: String) {
        val ad = interstitial
        if (!BuildConfig.ADS_ENABLED || ad == null) {
            // No ad ready: let the game continue right away
            onRewardResult(requestId, true)
            if (BuildConfig.ADS_ENABLED) loadInterstitial()
            return
        }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                onRewardResult(requestId, true)
                loadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                onRewardResult(requestId, true)
                loadInterstitial()
            }
        }
        ad.show(activity)
    }

    // ---------- פרסומת מתגמלת ----------
    private fun loadRewarded() {
        if (destroyed) return
        if (BuildConfig.REWARDED_IS_INTERSTITIAL) {
            RewardedInterstitialAd.load(
                activity, BuildConfig.ADMOB_REWARDED_ID, request(),
                object : RewardedInterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedInterstitialAd) {
                        rewardedInterstitial = ad
                        onRewardedLoaded()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedInterstitial = null
                        onRewardedFailed()
                    }
                }
            )
        } else {
            RewardedAd.load(
                activity, BuildConfig.ADMOB_REWARDED_ID, request(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewarded = ad
                        onRewardedLoaded()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewarded = null
                        onRewardedFailed()
                    }
                }
            )
        }
    }

    private fun onRewardedLoaded() {
        rewardedRetries = 0
        isRewardedReady = true
    }

    private fun onRewardedFailed() {
        isRewardedReady = false
        handler.postDelayed({ loadRewarded() }, retryDelay(rewardedRetries++))
    }

    fun showRewarded(requestId: String) {
        if (!BuildConfig.ADS_ENABLED) {
            // בלי פרסומות: השחקן מקבל את הפרס מיד
            onRewardResult(requestId, true)
            return
        }
        val interstitialAd = rewardedInterstitial
        val rewardedAd = rewarded
        if (interstitialAd == null && rewardedAd == null) {
            onRewardResult(requestId, false)
            loadRewarded()
            return
        }

        var earned = false
        val callback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                clearRewarded()
                onRewardResult(requestId, earned)
                loadRewarded()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                clearRewarded()
                onRewardResult(requestId, false)
                loadRewarded()
            }
        }

        if (interstitialAd != null) {
            interstitialAd.fullScreenContentCallback = callback
            interstitialAd.show(activity) { earned = true }
        } else if (rewardedAd != null) {
            rewardedAd.fullScreenContentCallback = callback
            rewardedAd.show(activity) { earned = true }
        }
    }

    private fun clearRewarded() {
        rewarded = null
        rewardedInterstitial = null
        isRewardedReady = false
    }

    // ---------- הסכמה ----------
    fun showPrivacyOptions() {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    // ---------- מחזור חיים ----------
    fun pause() = banner?.pause()

    fun resume() = banner?.resume()

    fun destroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        banner?.destroy()
        banner = null
    }
}
