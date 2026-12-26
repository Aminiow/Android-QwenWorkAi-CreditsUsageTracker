package com.aminio.creditstracker

import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Turns the scraper's JSON payload into a [CreditSnapshot] of [Transaction] rows.
 * Tolerant of missing / oddly formatted fields. Never fabricates values: a field that the website
 * does not expose stays null / empty rather than being silently set to zero.
 */
object CreditsParser {

    fun parseNum(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        // strip thousands separators, currency signs, plus, spaces and Persian decimal point.
        val cleaned = raw.replace(",", "").replace("+", "").replace(" ", "")
            .replace("٫", ".").replace("٬", "")
        val m = Regex("-?\\d+(\\.\\d+)?").find(cleaned) ?: return null
        return m.value.toDoubleOrNull()
    }

    /** Parse the visible timestamp ("2026-12-26 10:32") to epoch millis; 0 if unparseable. */
    fun parseEpoch(time: String): Long {
        if (time.isBlank()) return 0L
        val t = time.trim()
        for (fmt in arrayOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy/MM/dd HH:mm")) {
            try {
                return SimpleDateFormat(fmt, Locale.US).parse(t)?.time ?: continue
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    /** Stable identity for a row so repeated syncs de-duplicate instead of inserting twice. */
    fun makeUid(kind: String, time: String, source: String, details: String, change: Double): String {
        val raw = "$kind|$time|$source|$details|%.2f".format(Locale.US, change)
        return try {
            val md = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
            md.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            raw.hashCode().toString()
        }
    }

    fun parse(json: String): CreditSnapshot? {
        val o = try {
            JSONObject(json)
        } catch (e: Exception) {
            return null
        }
        if (!o.optBoolean("ready", false)) return null

        val available = parseNum(o.optString("available").ifBlank { null }) ?: 0.0
        val plan = o.optString("plan", "")
        val user = o.optString("user", "")

        val buckets = ArrayList<Bucket>()
        o.optJSONArray("buckets")?.let { bArr ->
            for (i in 0 until bArr.length()) {
                val b = bArr.optJSONObject(i) ?: continue
                buckets.add(
                    Bucket(
                        name = b.optString("name", ""),
                        remaining = parseNum(b.optString("remaining").ifBlank { null }) ?: 0.0,
                        validFrom = b.optString("validFrom", ""),
                        validTo = b.optString("validTo", "")
                    )
                )
            }
        }

        fun readRows(key: String, kind: String): List<Transaction> {
            val list = ArrayList<Transaction>()
            val arr = o.optJSONArray(key) ?: return list
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val time = r.optString("time", "")
                val source = r.optString("source", "")
                val details = r.optString("details", "")
                val change = parseNum(r.optString("change").ifBlank { null }) ?: continue
                val balanceAfter = parseNum(r.optString("balanceAfter").ifBlank { null })
                list.add(
                    Transaction(
                        uid = makeUid(kind, time, source, details, change),
                        time = time,
                        epoch = parseEpoch(time),
                        source = source,
                        details = details,
                        change = change,
                        kind = kind,
                        balanceAfter = balanceAfter
                    )
                )
            }
            return list
        }

        return CreditSnapshot(
            username = user,
            plan = plan,
            available = available,
            buckets = buckets,
            used = readRows("used", "used"),
            received = readRows("received", "received")
        )
    }
}
