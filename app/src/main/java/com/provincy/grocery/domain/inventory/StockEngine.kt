package com.provincy.grocery.domain.inventory

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockThreshold
import java.time.LocalDate

enum class StockStatus(val label: String) {
    HIGH("High"), MEDIUM("Medium"), LOW("Low"), OUT("Out of stock")
}

enum class ExpiryState { NONE, OK, SOON, EXPIRED }

data class BatchInfo(val batch: StockBatch, val expiry: ExpiryState, val old: Boolean)

data class ItemStock(
    val item: GroceryItem,
    val category: GroceryCategory?,
    val totalMilli: Long,
    val lowMilli: Long,
    val mediumMilli: Long,
    val status: StockStatus,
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

    fun status(totalMilli: Long, lowMilli: Long, mediumMilli: Long): StockStatus = when {
        totalMilli <= 0 -> StockStatus.OUT
        totalMilli <= lowMilli -> StockStatus.LOW
        totalMilli <= mediumMilli -> StockStatus.MEDIUM
        else -> StockStatus.HIGH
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
        threshold: StockThreshold?,
        batches: List<StockBatch>,
        today: Long,
        soonDays: Int,
        oldMonths: Int
    ): ItemStock {
        val low = threshold?.lowMilli ?: 0L
        val medium = threshold?.mediumMilli ?: 0L
        val total = total(batches)
        val infos = batches.filter { it.remainingMilli > 0 }
            .sortedWith(compareBy({ it.expiryDate == null }, { it.expiryDate ?: Long.MAX_VALUE }, { it.purchaseDate }))
            .map { BatchInfo(it, expiryState(it.expiryDate, today, soonDays), isOld(it.purchaseDate, today, oldMonths)) }
        return ItemStock(
            item = item,
            category = category,
            totalMilli = total,
            lowMilli = low,
            mediumMilli = medium,
            status = status(total, low, medium),
            batches = infos,
            nearestExpiry = infos.mapNotNull { it.batch.expiryDate }.minOrNull(),
            hasExpired = infos.any { it.expiry == ExpiryState.EXPIRED },
            expiringSoon = infos.any { it.expiry == ExpiryState.SOON },
            hasOld = infos.any { it.old }
        )
    }

    /** Sensible starting thresholds for a new item; users refine them as they learn their usage. */
    fun defaultThreshold(family: UnitFamily, packageSizeMilli: Long?): Pair<Long, Long> {
        if (packageSizeMilli != null && packageSizeMilli > 0) return packageSizeMilli / 2 to packageSizeMilli
        return when (family) {
            UnitFamily.MASS -> 250_000L to 1_000_000L
            UnitFamily.VOLUME -> 250_000L to 1_000_000L
            UnitFamily.COUNT -> 1_000L to 3_000L
        }
    }
}
