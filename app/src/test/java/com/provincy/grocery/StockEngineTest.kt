package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.domain.inventory.ExpiryState
import com.provincy.grocery.domain.inventory.StockEngine
import com.provincy.grocery.domain.inventory.StockStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StockEngineTest {
    private val today = 100L

    @Test fun totalIsSumOfBatches() {
        val rice = listOf(T.batch(1, 1, 1 * T.KG), T.batch(2, 1, 2 * T.KG))
        assertEquals(3 * T.KG, StockEngine.total(rice))
    }

    @Test fun statusRespectsPerItemThresholds() {
        // Same quantity, different thresholds, different status: nothing is assumed to be universal.
        assertEquals(StockStatus.OUT, StockEngine.status(0, 250_000, 1_000_000))
        assertEquals(StockStatus.LOW, StockEngine.status(250_000, 250_000, 1_000_000))
        assertEquals(StockStatus.MEDIUM, StockEngine.status(800_000, 250_000, 1_000_000))
        assertEquals(StockStatus.HIGH, StockEngine.status(2_000_000, 250_000, 1_000_000))
        assertEquals(StockStatus.HIGH, StockEngine.status(800_000, 100_000, 500_000))
    }

    @Test fun expiryStates() {
        assertEquals(ExpiryState.NONE, StockEngine.expiryState(null, today, 3))
        assertEquals(ExpiryState.EXPIRED, StockEngine.expiryState(99, today, 3))
        assertEquals(ExpiryState.SOON, StockEngine.expiryState(100, today, 3))
        assertEquals(ExpiryState.SOON, StockEngine.expiryState(103, today, 3))
        assertEquals(ExpiryState.OK, StockEngine.expiryState(104, today, 3))
    }

    @Test fun oldPurchaseIsIndependentOfExpiry() {
        val now = LocalDate.of(2026, 12, 7).toEpochDay()
        val fourMonthsAgo = LocalDate.of(2026, 8, 1).toEpochDay()
        val lastWeek = LocalDate.of(2026, 11, 30).toEpochDay()
        assertTrue(StockEngine.isOld(fourMonthsAgo, now, 3))
        assertFalse(StockEngine.isOld(lastWeek, now, 3))
        // An old batch with no expiry date is old but not expired.
        assertEquals(ExpiryState.NONE, StockEngine.expiryState(null, now, 3))
        // A fresh purchase can still be expired, and is not old.
        assertEquals(ExpiryState.EXPIRED, StockEngine.expiryState(now - 1, now, 3))
        assertFalse(StockEngine.isOld(lastWeek, now, 3))
    }

    @Test fun oldThresholdIsConfigurable() {
        val now = LocalDate.of(2026, 12, 7).toEpochDay()
        val twoMonthsAgo = LocalDate.of(2026, 10, 1).toEpochDay()
        assertFalse(StockEngine.isOld(twoMonthsAgo, now, 3))
        assertTrue(StockEngine.isOld(twoMonthsAgo, now, 2))
    }

    @Test fun fefoThenFifo() {
        val batches = listOf(
            T.batch(1, 1, 1000, purchase = 10, expiry = null),
            T.batch(2, 1, 1000, purchase = 20, expiry = 130),
            T.batch(3, 1, 1000, purchase = 30, expiry = 120),
            T.batch(4, 1, 1000, purchase = 5, expiry = null)
        )
        // Earliest expiry first, then batches with no expiry by purchase date (oldest first).
        assertEquals(listOf(3L, 2L, 4L, 1L), StockEngine.consumptionOrder(batches).map { it.id })
    }

    @Test fun emptyBatchesAreNeverConsumed() {
        val batches = listOf(T.batch(1, 1, 0, original = 1000), T.batch(2, 1, 500))
        assertEquals(listOf(2L), StockEngine.consumptionOrder(batches).map { it.id })
    }

    @Test fun allocationSpansBatchesAndKeepsExactSplit() {
        val batches = listOf(T.batch(1, 1, 1000, purchase = 10), T.batch(2, 1, 2000, purchase = 20))
        val plan = StockEngine.allocate(batches, 1500, today, allowExpired = false)
        assertEquals(listOf(1L to 1000L, 2L to 500L), plan.parts.map { it.batchId to it.milli })
        assertEquals(0L, plan.shortageMilli)
        assertEquals(1500L, plan.allocatedMilli)
    }

    @Test fun neverAllocatesMoreThanAvailable() {
        val batches = listOf(T.batch(1, 1, 1000), T.batch(2, 1, 500))
        val plan = StockEngine.allocate(batches, 5000, today, allowExpired = false)
        assertEquals(1500L, plan.allocatedMilli)
        assertEquals(3500L, plan.shortageMilli)
        assertTrue(plan.parts.all { p -> p.milli <= batches.first { it.id == p.batchId }.remainingMilli })
    }

    @Test fun expiredStockIsSkippedUnlessAllowed() {
        val batches = listOf(
            T.batch(1, 1, 1000, purchase = 10, expiry = null),
            T.batch(2, 1, 1000, purchase = 20, expiry = 130),
            T.batch(3, 1, 500, purchase = 5, expiry = 90) // expired
        )
        val safe = StockEngine.allocate(batches, 1500, today, allowExpired = false)
        assertEquals(listOf(2L to 1000L, 1L to 500L), safe.parts.map { it.batchId to it.milli })
        assertFalse(safe.usesExpired)
        assertEquals(500L, safe.blockedExpiredMilli)

        val short = StockEngine.allocate(batches, 2200, today, allowExpired = false)
        assertEquals(200L, short.shortageMilli)
        assertEquals(500L, short.blockedExpiredMilli)

        val withExpired = StockEngine.allocate(batches, 2200, today, allowExpired = true)
        assertEquals(0L, withExpired.shortageMilli)
        assertTrue(withExpired.usesExpired)
        assertEquals(2200L, withExpired.allocatedMilli)
    }

    @Test fun zeroOrNegativeRequestAllocatesNothing() {
        val plan = StockEngine.allocate(listOf(T.batch(1, 1, 1000)), 0, today, allowExpired = false)
        assertTrue(plan.parts.isEmpty())
        assertEquals(0L, plan.shortageMilli)
    }

    @Test fun summaryFlagsExpiryAndAgeSeparately() {
        val now = LocalDate.of(2026, 12, 7).toEpochDay()
        val item = T.item(1, "Rice")
        val oldNoExpiry = T.batch(1, 1, 1 * T.KG, purchase = LocalDate.of(2026, 7, 1).toEpochDay())
        val summary = StockEngine.summarize(item, null, null, listOf(oldNoExpiry), now, 3, 3)
        assertTrue(summary.hasOld)
        assertFalse(summary.hasExpired)
        assertFalse(summary.expiringSoon)

        val freshExpired = T.batch(2, 1, 1 * T.KG, purchase = now - 2, expiry = now - 1)
        val s2 = StockEngine.summarize(item, null, null, listOf(freshExpired), now, 3, 3)
        assertTrue(s2.hasExpired)
        assertFalse(s2.hasOld)
    }

    @Test fun defaultThresholdsAreSensible() {
        assertEquals(500_000L to 1_000_000L, StockEngine.defaultThreshold(UnitFamily.MASS, 1_000_000L))
        assertEquals(250_000L to 1_000_000L, StockEngine.defaultThreshold(UnitFamily.MASS, null))
        assertEquals(1_000L to 3_000L, StockEngine.defaultThreshold(UnitFamily.COUNT, null))
    }
}
