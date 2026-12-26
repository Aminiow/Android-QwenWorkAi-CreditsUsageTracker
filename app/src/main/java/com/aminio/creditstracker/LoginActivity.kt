package com.aminio.creditstracker

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.aminio.creditstracker.databinding.ActivityLoginBinding

/**
 * Shows the real QwenWork website so the user authenticates through the official flow.
 *
 * To make Google sign-in behave like a normal browser (native "Choose an account" list from the
 * device's Play accounts, not a blocked "app may not be secure" page):
 *  - a real Chrome user-agent is set ([Browser.UA]);
 *  - popups are supported (Google Identity Services opens the account dialog in a new window) via
 *    [WebChromeClient.onCreateWindow], hosted in this activity;
 *  - third-party cookies are allowed so the OAuth redirect can set the session.
 *
 * Cookies are stored app-wide by Android's WebView, so once login finishes here the sync engine
 * (a different WebView) reuses the same session automatically. Nothing sensitive is read or logged.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var b: ActivityLoginBinding
    private val main = Handler(Looper.getMainLooper())
    private var finished = false
    private val popups = ArrayList<WebView>()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(b.root)
        InsetHelper.apply(this, b.toolbar, b.doneBtn)
        b.toolbar.setNavigationOnClickListener { finish() }
        b.toolbar.setNavigationIcon(R.drawable.ic_logout)

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(b.webView, true)

        configure(b.webView)
        b.webView.webViewClient = makeClient(b.webView)
        b.webView.webChromeClient = PopupChromeClient()
        b.doneBtn.setOnClickListener { complete() }
        b.webView.loadUrl(getString(R.string.usage_url))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(wv: WebView) {
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            userAgentString = Browser.UA
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
    }

    private fun makeClient(self: WebView): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = false
        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
            b.progress.visibility = View.VISIBLE
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            b.progress.visibility = View.GONE
            main.postDelayed({ probe(self) }, 2000)
        }
    }

    /** Ask the page whether the credits view is present; if so, login is done. */
    private fun probe(wv: WebView) {
        if (finished) return
        wv.evaluateJavascript(
            "(function(){try{return /Credit history|My credits/i.test(document.body.innerText)?'yes':'no'}catch(e){return 'no'}})()"
        ) { value -> if (value?.contains("yes") == true && !finished) complete() }
    }

    private fun complete() {
        if (finished) return
        finished = true
        setResult(Activity.RESULT_OK)
        finish()
    }

    /** Host Google's popup account chooser inside this activity so the OAuth redirect can finish. */
    inner class PopupChromeClient : WebChromeClient() {
        override fun onCreateWindow(
            view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message
        ): Boolean {
            val popup = WebView(this@LoginActivity)
            configure(popup)
            popup.webViewClient = makeClient(popup)
            popup.webChromeClient = this
            b.loginRoot.addView(
                popup,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            popup.bringToFront()
            popups.add(popup)
            (resultMsg.obj as WebView.WebViewTransport).webView = popup
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            popups.remove(window)
            b.loginRoot.removeView(window)
            runCatching { window.destroy() }
            // After the popup finishes auth, refresh the main page so it can detect the session.
            if (!finished) b.webView.loadUrl(getString(R.string.usage_url))
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val top = popups.lastOrNull()
        when {
            top != null -> { popups.remove(top); b.loginRoot.removeView(top); runCatching { top.destroy() } }
            b.webView.canGoBack() -> b.webView.goBack()
            else -> finish()
        }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        popups.forEach { runCatching { it.destroy() } }
        popups.clear()
        super.onDestroy()
    }
}
