package com.aminio.creditstracker

/**
 * Shared WebView configuration constants.
 *
 * Using a normal Chrome user-agent (instead of the default WebView UA, which contains the "wv"
 * token) is what lets Google's "Sign in with Google" flow present the real account chooser rather
 * than refusing the WebView ("this browser or app may not be secure") or falling back to a plain
 * form. The same UA is used for login and for the sync scrape so the session stays consistent.
 */
object Browser {
    const val UA =
        "Mozilla/5.0 (Linux; Android 14; SM-G991B Build/UP1A.231005.014) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
