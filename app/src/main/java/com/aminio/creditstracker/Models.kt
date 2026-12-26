package com.aminio.creditstracker

/** A single credit bucket, e.g. "Daily refresh" or "Welcome bonus". */
data class Bucket(
    val name: String,
    val remaining: Double,
    val validFrom: String,
    val validTo: String
)

/**
 * A credit transaction. [uid] is a stable identifier derived from the row contents so that
 * repeated syncs do not create duplicates. [balanceAfter] is null when the website does not
 * expose a running balance (unavailable is kept distinct from zero).
 */
data class Transaction(
    val id: Long = 0,
    val uid: String,
    val time: String,
    val epoch: Long,
    val source: String,
    val details: String,
    val change: Double,
    /** "used" or "received" */
    val kind: String,
    val balanceAfter: Double?,
    val firstSeen: Long = System.currentTimeMillis()
)

/** One captured reading of the QwenWork usage page. */
data class CreditSnapshot(
    val id: Long = 0,
    val ts: Long = System.currentTimeMillis(),
    val username: String,
    val plan: String,
    val available: Double,
    val buckets: List<Bucket> = emptyList(),
    val used: List<Transaction> = emptyList(),
    val received: List<Transaction> = emptyList()
) {
    val totalReceived: Double get() = received.sumOf { it.change }
    val totalConsumed: Double get() = used.sumOf { kotlin.math.abs(it.change) }
}
