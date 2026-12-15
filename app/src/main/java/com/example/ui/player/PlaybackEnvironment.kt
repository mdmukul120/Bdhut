package com.example.ui.player

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import java.util.Collections
import java.util.WeakHashMap

internal object PlaybackEnvironment {
    private val destroyedWebViews: MutableSet<WebView> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    @Volatile
    private var cachedIsEmulator: Boolean? = null

    fun isLikelyEmulator(): Boolean {
        cachedIsEmulator?.let { return it }
        val result = runCatching {
            isEmulatorFingerprint(
                fingerprint = Build.FINGERPRINT.orEmpty(),
                model = Build.MODEL.orEmpty(),
                manufacturer = Build.MANUFACTURER.orEmpty(),
                brand = Build.BRAND.orEmpty(),
                device = Build.DEVICE.orEmpty(),
                product = Build.PRODUCT.orEmpty(),
                hardware = Build.HARDWARE.orEmpty()
            )
        }.getOrDefault(false)
        cachedIsEmulator = result
        return result
    }

    internal fun isEmulatorFingerprint(
        fingerprint: String,
        model: String,
        manufacturer: String,
        brand: String,
        device: String,
        product: String,
        hardware: String
    ): Boolean {
        val fp = fingerprint.lowercase()
        val mdl = model.lowercase()
        val mfg = manufacturer.lowercase()
        val brd = brand.lowercase()
        val dev = device.lowercase()
        val prd = product.lowercase()
        val hw = hardware.lowercase()

        return fp.startsWith("generic") ||
            fp.startsWith("unknown") ||
            fp.contains("emulator") ||
            fp.contains("sdk_gphone") ||
            fp.contains("test-keys") && (hw.contains("ranchu") || hw.contains("goldfish")) ||
            mdl.contains("google_sdk") ||
            mdl.contains("emulator") ||
            mdl.contains("android sdk built for") ||
            mfg.contains("genymotion") ||
            (brd.startsWith("generic") && dev.startsWith("generic")) ||
            prd == "google_sdk" ||
            prd.contains("sdk_gphone") ||
            prd.contains("emulator") ||
            prd.contains("vbox86") ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cuttlefish") ||
            hw.contains("vsoc")
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configureSafeWebView(
        webView: WebView,
        userAgent: String,
        mediaPlaybackRequiresUserGesture: Boolean,
        forceSoftwareLayerOnEmulator: Boolean = false
    ) {
        val emulator = isLikelyEmulator()
        if (forceSoftwareLayerOnEmulator && emulator) {
            webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                // Waive renderer priority when hidden so Android/Chromium gracefully manages lifecycle
                // instead of forcefully terminating/crashing with code -1 during transitions.
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
            }
        }
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, true)
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            this.mediaPlaybackRequiresUserGesture = mediaPlaybackRequiresUserGesture
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = if (emulator) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            userAgentString = userAgent
        }
    }

    fun safeDestroyWebView(
        webView: WebView?,
        jsInterfaceName: String? = null
    ) {
        if (webView == null) return
        if (!destroyedWebViews.add(webView)) return
        runCatching {
            webView.stopLoading()
            if (!jsInterfaceName.isNullOrBlank()) {
                webView.removeJavascriptInterface(jsInterfaceName)
            }
            webView.onPause()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.removeAllViews()
            webView.destroy()
        }
    }

    /**
     * Prevents Chromium WebView EME probes (`navigator.requestMediaKeySystemAccess`) from
     * triggering native DrmHalHidl / CryptoHalHidl errors on devices without DRM HAL factories.
     */
    const val EME_GUARD_JS: String = """
        (function() {
          try {
            if (typeof navigator !== 'undefined' && navigator.requestMediaKeySystemAccess) {
              navigator.requestMediaKeySystemAccess = function() {
                return Promise.reject(new DOMException('KeySystem unsupported', 'NotSupportedError'));
              };
            }
            if (typeof navigator !== 'undefined' && navigator.mediaCapabilities && navigator.mediaCapabilities.decodingInfo) {
              var origDecodingInfo = navigator.mediaCapabilities.decodingInfo.bind(navigator.mediaCapabilities);
              navigator.mediaCapabilities.decodingInfo = function(cfg) {
                if (cfg && cfg.keySystemConfiguration) {
                  return Promise.resolve({ supported: false, smooth: false, powerEfficient: false });
                }
                return origDecodingInfo(cfg);
              };
            }
          } catch (e) {}
        })();
    """
}
