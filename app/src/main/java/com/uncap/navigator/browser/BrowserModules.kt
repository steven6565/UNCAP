package com.uncap.navigator.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID

data class DevicePreset(
    val id: String,
    val label: String,
    val widthDp: Int,
    val heightDp: Int,
    val dpr: Float,
    val isDesktop: Boolean,
    val testUa: String?
)

object DevicePresets {
    val all = listOf(
        DevicePreset("android_mobile", "Android Mobile", 412, 915, 2.6f, false, null),
        DevicePreset("android_tablet", "Android Tablet", 800, 1280, 2.0f, false, null),
        DevicePreset("windows_desktop", "Windows Desktop", 1366, 768, 1.0f, true, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 UNCAP/1.1"),
        DevicePreset("macos_desktop", "macOS Desktop", 1440, 900, 2.0f, true, "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 UNCAP/1.1"),
        DevicePreset("linux_desktop", "Linux Desktop", 1280, 800, 1.0f, true, "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 UNCAP/1.1"),
        DevicePreset("iphone", "iPhone Viewport", 390, 844, 3.0f, false, "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1 UNCAP/1.1")
    )

    fun byId(id: String): DevicePreset = all.firstOrNull { it.id == id } ?: all.first()
}

data class BrowserTabSession(
    val tabNumber: Int,
    val id: String = UUID.randomUUID().toString().take(8),
    val profileKey: String = "uncap_p_${UUID.randomUUID().toString().take(6)}",
    val title: String = "New Tab",
    val url: String = "https://example.com",
    val presetId: String = "android_mobile",
    val status: String = "INITIALIZING",
    val statusReason: String = "",
    val progress: Int = 0,
    val remainingSeconds: Int = 0,
    val initialTimerSeconds: Int = 10,
    val stepCount: Int = 0,
    val paused: Boolean = false
)

data class BrowserEngineInfo(
    val pkg: String = "Checking…",
    val version: String = "—",
    val multiProfileSupported: Boolean = false
)

object BrowserProfileManager {
    fun inspectEngine(context: Context): BrowserEngineInfo {
        val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()
        val multi = runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
        return BrowserEngineInfo(
            pkg = pkg?.packageName ?: "Android WebView",
            version = pkg?.versionName ?: "Unavailable",
            multiProfileSupported = multi
        )
    }

    @SuppressLint("RequiresFeature")
    fun applyProfile(webView: WebView, profileKey: String): Boolean {
        return runCatching {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return@runCatching false
            WebViewCompat.setProfile(webView, profileKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36))
            true
        }.getOrDefault(false)
    }

    @SuppressLint("RequiresFeature")
    fun clearProfile(profileKey: String) {
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getProfile(profileKey)?.let { profile ->
                    profile.webStorage.deleteAllData()
                    profile.cookieManager.removeAllCookies { profile.cookieManager.flush() }
                }
                return
            }
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
        }
    }
}
