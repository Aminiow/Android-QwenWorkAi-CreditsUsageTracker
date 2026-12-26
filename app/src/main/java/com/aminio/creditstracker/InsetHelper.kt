package com.aminio.creditstracker

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.View
import android.view.WindowInsets
import androidx.core.view.updatePadding

/**
 * Fixes Android 15/16 (SDK 35) forced edge-to-edge, where the toolbar is drawn under the status bar
 * (icons untappable) and the bottom bar under the nav bar.
 *
 * On this MIUI device both the WindowInsetsCompat listener and the `status_bar_height` resource
 * returned 0, so we read the platform rootWindowInsets directly (API 30+) after layout and pad the
 * top/bottom bars with the real values. Logs the measured insets (tag QWInset) for diagnosis.
 */
object InsetHelper {

    fun apply(activity: Activity, toolbar: View, bottom: View?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val decor = activity.window.decorView
        val tbTop = toolbar.paddingTop
        val bbBottom = bottom?.paddingBottom ?: 0
        decor.post {
            val insets: WindowInsets? = decor.rootWindowInsets
            val top = insets?.getInsets(WindowInsets.Type.statusBars())?.top ?: 0
            val nav = insets?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
            Log.i("QWInset", "statusTop=$top navBottom=$nav")
            if (top > 0) toolbar.updatePadding(top = tbTop + top)
            if (bottom != null && nav > 0) bottom.updatePadding(bottom = bbBottom + nav)
        }
    }
}
