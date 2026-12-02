package com.sapirproductions.virusinvasion

import android.net.Uri
import android.webkit.JavascriptInterface
import org.json.JSONObject

/**
 * The bridge the game calls (window.AndroidBridge, wrapped as window.SapirNative in index.html).
 * Every method takes one String so the JS side can call them uniformly.
 * Results go back to the page through window.__nativeCb(id, result).
 */
class AppBridge(private val activity: MainActivity) {

    @JavascriptInterface
    fun showInterstitial(id: String) {
        activity.runOnUiThread { activity.ads.showInterstitial(id) }
    }

    @JavascriptInterface
    fun showRewarded(id: String) {
        activity.runOnUiThread { activity.ads.showRewarded(id) }
    }

    @JavascriptInterface
    fun setBannerVisible(visible: String) {
        activity.runOnUiThread { activity.ads.setBannerVisible(visible == "true") }
    }

    @JavascriptInterface
    fun isPrivacyOptionsRequired(): Boolean = activity.ads.isPrivacyOptionsRequired

    @JavascriptInterface
    fun showPrivacyOptions(@Suppress("UNUSED_PARAMETER") unused: String) {
        activity.runOnUiThread { activity.ads.showPrivacyOptions() }
    }

    @JavascriptInterface
    fun buy(payload: String) {
        val json = runCatching { JSONObject(payload) }.getOrNull() ?: return
        val sku = json.optString("sku")
        val id = json.optString("id")
        activity.runOnUiThread { activity.billing.buy(sku, id) }
    }

    @JavascriptInterface
    fun restore(id: String) {
        activity.runOnUiThread { activity.billing.restore(id) }
    }

    @JavascriptInterface
    fun openUrl(url: String) {
        if (!url.startsWith("https://")) return
        activity.runOnUiThread { activity.openExternal(Uri.parse(url)) }
    }

    @JavascriptInterface
    fun storageSet(@Suppress("UNUSED_PARAMETER") unused: String) {
        // Android keeps localStorage reliably; nothing to mirror.
    }
}
