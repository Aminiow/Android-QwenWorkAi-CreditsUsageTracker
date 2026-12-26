package com.aminio.creditstracker

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Best-effort background refresh.
 *
 * It drives the same [SyncEngine] used in the foreground, but with a detached WebView (no visible
 * container). A detached WebView can be limited by Android and by the site's risk-control, so this
 * is intentionally opportunistic: the reliable paths are refresh-on-open, pull-to-refresh and the
 * manual Refresh button. On success it simply persists to the shared database.
 */
class SyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val url = applicationContext.getString(R.string.usage_url)
        val latch = CountDownLatch(1)
        var outcome: SyncResult? = null

        SyncEngine(applicationContext).sync(url, container = null, timeoutMs = 40_000L) { result ->
            outcome = result
            latch.countDown()
        }

        val completed = latch.await(45, TimeUnit.SECONDS)
        return when (val r = outcome) {
            is SyncResult.Success -> Result.success()
            // Logged out: retrying won't help until the user signs in again.
            SyncResult.NotLoggedIn -> Result.success()
            else -> if (completed && r is SyncResult.Failed && runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
