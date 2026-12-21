package com.uncap.navigator.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.http.SslError
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns persistent WebView instances keyed by stable tabId.
 * Switching tabs or navigating across app screens toggles View.VISIBLE / View.GONE
 * WITHOUT destroying WebViews or calling loadUrl() / reload().
 */
class PersistentTabManager {
    private val pool = ConcurrentHashMap<String, WebView>()

    fun has(tabId: String): Boolean = pool.containsKey(tabId)
    fun get(tabId: String): WebView? = pool[tabId]
    fun count(): Int = pool.size

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(
        context: Context,
        tab: BrowserTabSession,
        onProgress: (String, Int) -> Unit,
        onTitle: (String, String) -> Unit,
        onUrl: (String, String) -> Unit,
        onSslError: (String, String) -> Unit
    ): WebView {
        pool[tab.id]?.let { return it }

        val preset = DevicePresets.byId(tab.presetId)
        val wv = WebView(context.applicationContext).apply {
            setBackgroundColor(AndroidColor.parseColor("#030712"))
            BrowserProfileManager.applyProfile(this, tab.profileKey)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = preset.isDesktop
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            if (preset.testUa != null) settings.userAgentString = preset.testUa

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onProgress(tab.id, newProgress)
                }
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) onTitle(tab.id, title)
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) onUrl(tab.id, url)
                }
                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    handler?.cancel()
                    onSslError(tab.id, "SSL certificate rejected (${error?.primaryError ?: "error"})")
                }
            }

            // Initial load happens EXACTLY ONCE when the WebView is first created!
            loadUrl(tab.url)
        }
        pool[tab.id] = wv
        return wv
    }

    fun showOnly(activeTabId: String?) {
        pool.forEach { (id, view) ->
            view.visibility = if (id == activeTabId) View.VISIBLE else View.GONE
        }
    }

    fun destroyTab(tabId: String) {
        pool.remove(tabId)?.apply {
            stopLoading()
            (parent as? android.view.ViewGroup)?.removeView(this)
            destroy()
        }
    }

    fun destroyAll() {
        val keys = pool.keys.toList()
        keys.forEach { destroyTab(it) }
    }

    fun allViews(): Collection<WebView> = pool.values
}
