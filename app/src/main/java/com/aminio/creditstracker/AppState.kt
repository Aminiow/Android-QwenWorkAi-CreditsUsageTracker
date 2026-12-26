package com.aminio.creditstracker

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/** Singleton SQLite handle so the whole app shares one database connection helper. */
object Db {
    @Volatile
    private var instance: CreditsStore? = null

    fun get(context: Context): CreditsStore =
        instance ?: synchronized(this) {
            instance ?: CreditsStore(context.applicationContext).also { instance = it }
        }
}

/** Outcome of a single scrape attempt. */
sealed class SyncResult {
    data class Success(val snapshot: CreditSnapshot, val newTransactions: Int) : SyncResult()
    object NotLoggedIn : SyncResult()
    data class Failed(val message: String) : SyncResult()
}

/**
 * Process-wide UI state, observed by the fragments. Kept as a simple object (rather than a full
 * ViewModel graph) to stay understandable: it only holds current sync status + last snapshot.
 */
object AppState {
    val syncStatus = MutableLiveData<SyncStatus>(SyncStatus.Idle)
    val lastSnapshot = MutableLiveData<CreditSnapshot?>(null)
    val lastResultMessage = MutableLiveData<String?>(null)

    fun setSync(s: SyncStatus) = syncStatus.postValue(s)
}

enum class SyncStatus { Idle, Running, Success, Failed, NeedLogin }
