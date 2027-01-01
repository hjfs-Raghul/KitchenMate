package com.provincy.grocery.domain.inventory

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.TxType
import java.time.LocalDate

/** Kitchen-friendly stock status. An item with no known status simply has none (null). */
enum class StockStatus(val label: String) {
    PLENTY("Plenty"), SUFFICIENT("Sufficient"), LIMITED("Limited"), OUT("Out of stock")
}

/** What the app has learned about "low" and "high" amounts for one item. Either may still be unknown. */
data class StockLevels(val low: Long?, val high: Long?)

enum class ExpiryState { NONE, OK, SOON, EXPIRED }

data class BatchInfo(val batch: StockBatch, val expiry: ExpiryState, val old: Boolean)

data class ItemStock(
    val item: GroceryItem,
    val category: GroceryCategory?,
    val totalMilli: Long,
    val lowMilli: Long?,
    val highMilli: Long?,
    val status: StockStatus?,
    val batches: List<BatchInfo>,
    val nearestExpiry: Long?,
    val hasExpired: Boolean,
    val expiringSoon: Boolean,
    val hasOld: Boolean
)

data class AllocationPart(val batchId: Long, val milli: Long, val expired: Boolean)

data class Allocation(
    val parts: List<AllocationPart>,
    val shortageMilli: Long,
    /** Remaining quantity sitting in expired batches that were skipped (not allowed to be used). */
    val blockedExpiredMilli: Long
) {
    val allocatedMilli: Long get() = parts.sumOf { it.milli }
    val usesExpired: Boolean get() = parts.any { it.expired }
}

/**
 * Single home for stock maths. Pure functions, no Android or database dependencies,
 * so every rule is unit-testable and no screen re-implements it.
 */
object StockEngine {

    fun total(batches: List<StockBatch>): Long = batches.sumOf { it.remainingMilli.coerceAtLeast(0) }

    /**
     * Status from the quantity and the learned levels. Null when nothing is known yet.
     * "Out of stock" only applies to items that have held stock before.
     */
    fun status(totalMilli: Long, levels: StockLevels?, hasHistory: Boolean = true): StockStatus? {
        if (totalMilli <= 0) return if (hasHistory) StockStatus.OUT else null
        val low = levels?.low
        val high = levels?.high
        if (low == null && high == null) return null
        if (low != null && totalMilli <= low) return StockStatus.LIMITED
        if (high != null) {
            val bound = (low ?: 0L) + (high - (low ?: 0L)) * 2 / 3
            if (totalMilli >= bound) return StockStatus.PLENTY
        }
        return StockStatus.SUFFICIENT
    }

    private const val SAMPLES = 3

    private fun avg(list: List<Long>): Long? = list.takeLast(SAMPLES).takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }

    /**
     * Learns low and high levels from one item's transaction history (any order).
     *  - A refill (purchase or manual addition on an item that already had history) gives a low sample
     *    (the amount left just before refilling, if any) and a high sample (the total after refilling).
     *  - A manual status mark gives a sample at the quantity on hand at that moment.
     * Each level is the average of its last three samples.
     */
    fun learnLevels(transactions: List<StockTransaction>): StockLevels {
        val lows = mutableListOf<Long>()
        val highs = mutableListOf<Long>()
        var balance = 0L
        var seen = false
        // Samples added by the previous mark. A new mark straight after it (no quantity change in between)
        // is a correction of the same opinion, so the earlier samples are withdrawn first.
        var lastMarkLows = 0
        var lastMarkHighs = 0
        for (t in transactions.sortedWith(compareBy({ it.id }))) {
            val before = balance
            val after = balance + t.deltaMilli
            if (t.type != TxType.STATUS_MARK) { lastMarkLows = 0; lastMarkHighs = 0 }
            when {
                t.type == TxType.STATUS_MARK -> if (before > 0) {
                    repeat(lastMarkLows) { lows.removeLastOrNull() }
                    repeat(lastMarkHighs) { highs.removeLastOrNull() }
                    val l0 = lows.size; val h0 = highs.size
                    when (t.reason) {
                        "LIMITED" -> lows += before
                        "PLENTY" -> highs += before
                        "SUFFICIENT" -> {
                            val lo = avg(lows); val hi = avg(highs)
                            if (lo != null && lo >= before) lows += before / 2
                            if (hi != null && hi <= before) highs += before * 2
                            if (lo == null && hi == null) lows += before / 2
                        }
                    }
                    lastMarkLows = lows.size - l0; lastMarkHighs = highs.size - h0
                }
                (t.type == TxType.PURCHASE || t.type == TxType.MANUAL_ADDITION) && t.deltaMilli > 0 && seen -> {
                    if (before > 0) lows += before
                    highs += after
                }
            }
            balance = after
            seen = true
        }
        val lo = avg(lows)
        val hi = avg(highs)
        return if (lo != null && hi != null && lo >= hi) StockLevels(null, hi) else StockLevels(lo, hi)
    }

    /**
     * The status the user chose by hand, while it still describes the stock: true when the most recent
     * transaction is a status mark, so no quantity has changed since. Any later purchase, cooking or
     * correction hands the decision back to the learned levels.
     */
    fun currentMark(transactions: List<StockTransaction>): StockStatus? {
        val last = transactions.maxByOrNull { it.id } ?: return null
        if (last.type != TxType.STATUS_MARK) return null
        return StockStatus.entries.firstOrNull { it.name == last.reason && it != StockStatus.OUT }
    }

    fun expiryState(expiryDay: Long?, today: Long, soonDays: Int): ExpiryState = when {
        expiryDay == null -> ExpiryState.NONE
        expiryDay < today -> ExpiryState.EXPIRED
        expiryDay - today <= soonDays -> ExpiryState.SOON
        else -> ExpiryState.OK
    }

    /** Age is independent of expiry: an old batch is not expired. */
    fun isOld(purchaseDay: Long, today: Long, months: Int): Boolean {
        if (months <= 0) return false
        val limit = LocalDate.ofEpochDay(today).minusMonths(months.toLong()).toEpochDay()
        return purchaseDay <= limit
    }

    /**
     * Consumption order: batches with an expiry date first (earliest expiry first = FEFO),
     * then batches without expiry by purchase date (oldest first = FIFO).
     */
    fun consumptionOrder(batches: List<StockBatch>): List<StockBatch> =
        batches.filter { it.remainingMilli > 0 }.sortedWith(
            compareBy<StockBatch>({ it.expiryDate == null }, { it.expiryDate ?: Long.MAX_VALUE }, { it.purchaseDate }, { it.id })
        )

    /**
     * Plans how to take [requestedMilli] out of [batches]. Never allocates more than what
     * is available in a batch. Expired batches are skipped unless [allowExpired] is true,
     * and whatever could not be covered is reported as shortage.
     */
    fun allocate(batches: List<StockBatch>, requestedMilli: Long, today: Long, allowExpired: Boolean): Allocation {
        if (requestedMilli <= 0) return Allocation(emptyList(), 0, 0)
        val ordered = consumptionOrder(batches)
        val isExpired = { b: StockBatch -> b.expiryDate != null && b.expiryDate < today }
        val blocked = if (allowExpired) 0L else ordered.filter(isExpired).sumOf { it.remainingMilli }
        var left = requestedMilli
        val parts = mutableListOf<AllocationPart>()
        for (b in ordered) {
            if (left <= 0) break
            val expired = isExpired(b)
            if (expired && !allowExpired) continue
            val take = minOf(left, b.remainingMilli)
            if (take > 0) {
                parts += AllocationPart(b.id, take, expired)
                left -= take
            }
        }
        return Allocation(parts, left.coerceAtLeast(0), blocked)
    }

    fun summarize(
        item: GroceryItem,
        category: GroceryCategory?,
        levels: StockLevels?,
        batches: List<StockBatch>,
        today: Long,
        soonDays: Int,
        oldMonths: Int,
        hasHistory: Boolean = true,
        manualMark: StockStatus? = null
    ): ItemStock {
        val total = total(batches)
        val infos = batches.filter { it.remainingMilli > 0 }
            .sortedWith(compareBy({ it.expiryDate == null }, { it.expiryDate ?: Long.MAX_VALUE }, { it.purchaseDate }))
            .map { BatchInfo(it, expiryState(it.expiryDate, today, soonDays), isOld(it.purchaseDate, today, oldMonths)) }
        return ItemStock(
            item = item,
            category = category,
            totalMilli = total,
            lowMilli = levels?.low,
            highMilli = levels?.high,
            status = if (manualMark != null && total > 0) manualMark else status(total, levels, hasHistory),
            batches = infos,
            nearestExpiry = infos.mapNotNull { it.batch.expiryDate }.minOrNull(),
            hasExpired = infos.any { it.expiry == ExpiryState.EXPIRED },
            expiringSoon = infos.any { it.expiry == ExpiryState.SOON },
            hasOld = infos.any { it.old }
        )
    }
}
