package com.aminio.creditstracker

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * SQLite persistence for v2.
 *
 * Two logical stores live here:
 *  - `snapshots` / `buckets`: one row per successful read of the usage page. Used for the
 *    balance-over-time trend and to remember account/plan/available at each sync.
 *  - `transactions`: a single, de-duplicated ledger of every credit event ever captured. Rows are
 *    keyed by a stable `uid` (a hash of the visible row contents) so repeated syncs never create
 *    duplicates. This drives the Dashboard totals, Statistics charts and the History screen.
 *
 * `balance_after` is stored as NULL when the website does not expose a running balance, so the
 * app never confuses "unavailable" with "zero".
 */
class CreditsStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE snapshots(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                username TEXT,
                plan TEXT,
                available REAL)"""
        )
        db.execSQL(
            """CREATE TABLE buckets(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                snapshot_id INTEGER NOT NULL,
                name TEXT, remaining REAL, valid_from TEXT, valid_to TEXT)"""
        )
        db.execSQL(
            """CREATE TABLE transactions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uid TEXT NOT NULL UNIQUE,
                time TEXT, epoch INTEGER, source TEXT, details TEXT,
                change REAL, kind TEXT, balance_after REAL, first_seen INTEGER)"""
        )
        db.execSQL("CREATE INDEX idx_buckets_snap ON buckets(snapshot_id)")
        db.execSQL("CREATE INDEX idx_tx_kind ON transactions(kind)")
        db.execSQL("CREATE INDEX idx_tx_epoch ON transactions(epoch)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 had a per-snapshot `history` table that is no longer used; drop it cleanly.
        if (oldVersion < 2) {
            db.execSQL("DROP TABLE IF EXISTS history")
        }
    }

    /**
     * Persist one capture. Inserts a snapshot + its buckets, and upserts every transaction into
     * the global ledger (ignoring rows whose uid already exists).
     * @return number of NEW transactions actually added by this sync.
     */
    fun saveSnapshot(s: CreditSnapshot): Int {
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            val sv = ContentValues().apply {
                put("ts", s.ts)
                put("username", s.username)
                put("plan", s.plan)
                put("available", s.available)
            }
            val snapId = db.insert("snapshots", null, sv)
            for (b in s.buckets) {
                val bv = ContentValues().apply {
                    put("snapshot_id", snapId)
                    put("name", b.name)
                    put("remaining", b.remaining)
                    put("valid_from", b.validFrom)
                    put("valid_to", b.validTo)
                }
                db.insert("buckets", null, bv)
            }
            val now = System.currentTimeMillis()
            for (t in s.used + s.received) {
                val tv = ContentValues().apply {
                    put("uid", t.uid)
                    put("time", t.time)
                    put("epoch", t.epoch)
                    put("source", t.source)
                    put("details", t.details)
                    put("change", t.change)
                    put("kind", t.kind)
                    if (t.balanceAfter == null) putNull("balance_after") else put("balance_after", t.balanceAfter)
                    put("first_seen", now)
                }
                // insertWithOnConflict + IGNORE keeps the original first_seen on repeat syncs.
                val r = db.insertWithOnConflict("transactions", null, tv, SQLiteDatabase.CONFLICT_IGNORE)
                if (r != -1L) added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return added
    }

    // ---- Snapshot / trend reads -------------------------------------------------------------

    data class SnapshotHeader(val id: Long, val ts: Long, val available: Double)

    /** Balance readings oldest→newest, for the trend line. */
    fun balanceSeries(limit: Int = 120): List<Double> {
        val out = ArrayList<Double>()
        readableDatabase.rawQuery(
            "SELECT available FROM (SELECT id, ts, available FROM snapshots ORDER BY ts DESC LIMIT ?) ORDER BY ts ASC",
            arrayOf(limit.toString())
        ).use { c -> while (c.moveToNext()) out.add(c.getDouble(0)) }
        return out
    }

    fun latestSnapshot(): CreditSnapshot? {
        val db = readableDatabase
        var snap: CreditSnapshot? = null
        db.rawQuery("SELECT id, ts, username, plan, available FROM snapshots ORDER BY ts DESC LIMIT 1", null)
            .use { c ->
                if (c.moveToFirst()) {
                    snap = CreditSnapshot(c.getLong(0), c.getLong(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getDouble(4))
                }
            }
        val s = snap ?: return null
        val buckets = ArrayList<Bucket>()
        db.rawQuery("SELECT name, remaining, valid_from, valid_to FROM buckets WHERE snapshot_id=? ORDER BY id", arrayOf(s.id.toString()))
            .use { c ->
                while (c.moveToNext()) buckets.add(Bucket(c.getString(0) ?: "", c.getDouble(1), c.getString(2) ?: "", c.getString(3) ?: ""))
            }
        return s.copy(buckets = buckets)
    }

    // ---- Transaction ledger reads -----------------------------------------------------------

    private fun cursorToTx(c: android.database.Cursor) = Transaction(
        id = c.getLong(0),
        uid = c.getString(1) ?: "",
        time = c.getString(2) ?: "",
        epoch = c.getLong(3),
        source = c.getString(4) ?: "",
        details = c.getString(5) ?: "",
        change = c.getDouble(6),
        kind = c.getString(7) ?: "used",
        balanceAfter = if (c.isNull(8)) null else c.getDouble(8),
        firstSeen = c.getLong(9)
    )

    private val txColumns = "id, uid, time, epoch, source, details, change, kind, balance_after, first_seen"

    /**
     * Filtered transaction list.
     * @param kind null = all, "used", or "received".
     * @param query case-insensitive match against source/details/time.
     * @param fromEpoch / toEpoch inclusive epoch-millis bounds (0 = no bound).
     */
    fun transactions(kind: String?, query: String?, fromEpoch: Long, toEpoch: Long, limit: Int = 1000): List<Transaction> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (!kind.isNullOrBlank()) { where += "kind=?"; args += kind }
        if (!query.isNullOrBlank()) {
            where += "(source LIKE ? OR details LIKE ? OR time LIKE ?)"
            val like = "%$query%"
            args += like; args += like; args += like
        }
        if (fromEpoch > 0) { where += "epoch>=?"; args += fromEpoch.toString() }
        if (toEpoch > 0) { where += "epoch<=?"; args += toEpoch.toString() }
        val sql = "SELECT $txColumns FROM transactions" +
            (if (where.isEmpty()) "" else " WHERE " + where.joinToString(" AND ")) +
            " ORDER BY epoch DESC, id DESC LIMIT ?"
        args += limit.toString()
        val out = ArrayList<Transaction>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c -> while (c.moveToNext()) out.add(cursorToTx(c)) }
        return out
    }

    /** Most recent transactions regardless of filter, for the dashboard preview. */
    fun recentTransactions(limit: Int = 12): List<Transaction> = transactions(null, null, 0, 0, limit)

    fun totalReceived(): Double = sumByKind("received", positive = true)
    fun totalConsumed(): Double = sumByKind("used", positive = false)

    /**
     * Sum of "used" credits whose transaction time is at or after [sinceEpoch] (millis).
     * Rows with an unparseable time (epoch = 0) are excluded, so this only counts dated entries.
     */
    fun usedSince(sinceEpoch: Long): Double {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(ABS(change)),0) FROM transactions WHERE kind='used' AND epoch>=?",
            arrayOf(sinceEpoch.toString())
        ).use { c -> if (c.moveToFirst()) return c.getDouble(0) }
        return 0.0
    }

    private fun sumByKind(kind: String, positive: Boolean): Double {
        val expr = if (positive) "SUM(change)" else "SUM(ABS(change))"
        readableDatabase.rawQuery("SELECT COALESCE($expr,0) FROM transactions WHERE kind=?", arrayOf(kind))
            .use { c -> if (c.moveToFirst()) return c.getDouble(0) }
        return 0.0
    }

    /** Consumed credits grouped by local calendar day, most recent `days` first. */
    data class DayStat(val label: String, val value: Double)
    fun dailyConsumed(days: Int = 14): List<DayStat> {
        val out = ArrayList<DayStat>()
        readableDatabase.rawQuery(
            """SELECT strftime('%m-%d', epoch/1000, 'unixepoch', 'localtime') d, SUM(ABS(change))
               FROM transactions WHERE kind='used' AND epoch>0
               GROUP BY d ORDER BY d DESC LIMIT ?""",
            arrayOf(days.toString())
        ).use { c -> while (c.moveToNext()) out.add(DayStat(c.getString(0) ?: "", c.getDouble(1))) }
        return out.reversed()
    }

    fun monthlyConsumed(months: Int = 12): List<DayStat> {
        val out = ArrayList<DayStat>()
        readableDatabase.rawQuery(
            """SELECT strftime('%Y-%m', epoch/1000, 'unixepoch', 'localtime') m, SUM(ABS(change))
               FROM transactions WHERE kind='used' AND epoch>0
               GROUP BY m ORDER BY m DESC LIMIT ?""",
            arrayOf(months.toString())
        ).use { c -> while (c.moveToNext()) out.add(DayStat(c.getString(0) ?: "", c.getDouble(1))) }
        return out.reversed()
    }

    /** Received amount grouped by source, falling back to details when the site leaves source blank. */
    fun receivedBySource(): List<DayStat> {
        val out = ArrayList<DayStat>()
        readableDatabase.rawQuery(
            """SELECT CASE WHEN source<>'' THEN source ELSE details END s, SUM(change)
               FROM transactions WHERE kind='received' AND (source<>'' OR details<>'')
               GROUP BY s ORDER BY SUM(change) DESC""", null
        ).use { c -> while (c.moveToNext()) out.add(DayStat(c.getString(0) ?: "", c.getDouble(1))) }
        return out
    }

    /** Consumed amount grouped by source (e.g. "Desktop", "Desktop task"). */
    fun consumedBySource(): List<DayStat> {
        val out = ArrayList<DayStat>()
        readableDatabase.rawQuery(
            """SELECT source, SUM(ABS(change)) FROM transactions WHERE kind='used' AND source<>''
               GROUP BY source ORDER BY SUM(ABS(change)) DESC""", null
        ).use { c -> while (c.moveToNext()) out.add(DayStat(c.getString(0) ?: "", c.getDouble(1))) }
        return out
    }

    fun transactionCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transactions", null).use { c -> if (c.moveToFirst()) return c.getInt(0) }
        return 0
    }

    /** Wipe all captured data (settings/session cookies are handled separately). */
    fun clearAllData() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM snapshots")
            db.execSQL("DELETE FROM buckets")
            db.execSQL("DELETE FROM transactions")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DB_NAME = "credits.db"
        private const val DB_VERSION = 2
    }
}
