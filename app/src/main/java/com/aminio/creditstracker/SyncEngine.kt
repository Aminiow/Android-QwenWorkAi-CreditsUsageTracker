package com.aminio.creditstracker

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Drives a single "load the usage page in a WebView and read it" cycle.
 *
 * The page is a JS SPA behind risk-control, so it can be slow or momentarily blank even while the
 * session is valid. A previous bug treated any failed read as "logged out", which falsely showed
 * "Sign in required". This version distinguishes the two cases:
 *  - a real login page (URL is /signin|/login|/oauth, or the page shows login buttons and no
 *    credits shell) -> [SyncResult.NotLoggedIn];
 *  - a page that is still there but not rendered yet -> retried a few times, then reported as a
 *    transient [SyncResult.Failed] so the caller keeps the last good data and does NOT log the
 *    user out.
 */
class SyncEngine(context: Context) {

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private val injectDelay = 3500L
    private val retryDelay = 3000L
    private val maxRetries = 4

    fun sync(url: String, container: ViewGroup?, timeoutMs: Long = 60_000L, onDone: (SyncResult) -> Unit) {
        main.post { run(url, container, timeoutMs, onDone) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun run(url: String, container: ViewGroup?, timeoutMs: Long, onDone: (SyncResult) -> Unit) {
        val store = Db.get(app)
        val prefs = Prefs(app)
        val finished = AtomicBoolean(false)
        var tries = 0
        var wv: WebView? = null
        var timeoutRunnable: Runnable? = null
        var pending: Runnable? = null

        fun clearPending() {
            timeoutRunnable?.let { main.removeCallbacks(it) }
            pending?.let { main.removeCallbacks(it) }
        }

        fun finish(result: SyncResult) {
            if (!finished.compareAndSet(false, true)) return
            clearPending()
            val view = wv
            if (view != null) {
                main.post {
                    try { view.loadUrl("about:blank") } catch (_: Exception) {}
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                }
            }
            onDone(result)
        }

        fun reInject() {
            pending = Runnable { wv?.evaluateJavascript(Scraper.JS, null) }
            main.postDelayed(pending!!, retryDelay)
        }

        // Decide whether a "not ready" page is actually a login screen or just slow rendering.
        fun classify() {
            val view = wv ?: return
            view.evaluateJavascript(CLASSIFY_JS) { value ->
                val isLogin = value?.contains("login") == true
                if (isLogin) {
                    finish(SyncResult.NotLoggedIn)
                } else if (tries < maxRetries) {
                    tries++
                    reInject()
                } else {
                    finish(SyncResult.Failed(app.getString(R.string.fetch_timeout)))
                }
            }
        }

        val bridge = object {
            @JavascriptInterface
            fun onCredits(json: String) {
                main.post {
                    val snap = CreditsParser.parse(json)
                    if (snap != null) {
                        // Guard against a flaky empty read: if this pass couldn't determine a
                        // positive balance but we already have a good one, keep the last good value
                        // instead of clobbering it with 0.
                        val prev = AppState.lastSnapshot.value ?: store.latestSnapshot()
                        val safe = if (snap.available <= 0.0 && prev != null && prev.available > 0.0)
                            snap.copy(available = prev.available) else snap
                        val added = store.saveSnapshot(safe)
                        prefs.lastSync = safe.ts
                        prefs.isLoggedIn = true
                        AppState.lastSnapshot.postValue(safe)
                        finish(SyncResult.Success(safe, added))
                    } else {
                        tries++
                        classify()
                    }
                }
            }
        }

        val view = WebView(app)
        wv = view
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            userAgentString = Browser.UA
        }
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(view, true)

        view.addJavascriptInterface(bridge, "QWBridge")
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageFinished(view: WebView?, url: String?) {
                pending = Runnable { view?.evaluateJavascript(Scraper.JS, null) }
                main.postDelayed(pending!!, injectDelay)
            }
        }
        // Forward the scraper's console.log lines to logcat (tag QWScraper) for diagnosis.
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(cm: android.webkit.ConsoleMessage): Boolean {
                val m = cm.message() ?: ""
                if (m.contains("[QW]")) Log.i("QWScraper", m)
                return true
            }
        }

        container?.let {
            it.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        timeoutRunnable = Runnable { finish(SyncResult.Failed(app.getString(R.string.fetch_timeout))) }
        main.postDelayed(timeoutRunnable!!, timeoutMs)

        AppState.setSync(SyncStatus.Running)
        view.loadUrl(url)
    }

    companion object {
        /** Returns "login" only when the page is clearly an authentication screen. */
        private const val CLASSIFY_JS =
            "(function(){try{var h=(location.href||'').toLowerCase();var t=document.body?document.body.innerText:'';" +
                "var shell=/Credit history|My credits|Available|Buy credits/i.test(t);" +
                "var loginBtn=/Sign in|Log in|Continue with Google|Sign up/i.test(t);" +
                "var url=/\\/signin|\\/login|\\/oauth|\\/auth/i.test(h);" +
                "return (url || (loginBtn && !shell))?'login':'wait';}catch(e){return 'wait'}})()"
    }
}
