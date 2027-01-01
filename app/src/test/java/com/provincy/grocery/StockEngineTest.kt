package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.domain.inventory.ExpiryState
import com.provincy.grocery.domain.inventory.StockEngine
import com.provincy.grocery.domain.inventory.StockLevels
import com.provincy.grocery.domain.inventory.StockStatus
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun statusUsesLearnedLevelsAndStaysEmptyWhenUnknown() {
        val lv = StockLevels(low = 250_000, high = 1_000_000)
        assertEquals(StockStatus.OUT, StockEngine.status(0, lv))
        assertEquals(StockStatus.LIMITED, StockEngine.status(250_000, lv))
        assertEquals(StockStatus.SUFFICIENT, StockEngine.status(600_000, lv))
        assertEquals(StockStatus.PLENTY, StockEngine.status(2_000_000, lv))
        // Nothing learned yet: no status at all, rather than a guess.
        assertNull(StockEngine.status(100_000, StockLevels(null, null)))
        assertNull(StockEngine.status(100_000, null))
        // Out of stock only applies to items that have held stock.
        assertNull(StockEngine.status(0, null, hasHistory = false))
        assertEquals(StockStatus.OUT, StockEngine.status(0, null, hasHistory = true))
    }

    private fun tx(id: Long, type: TxType, delta: Long, reason: String? = null) =
        StockTransaction(id = id, itemId = 1, type = type, deltaMilli = delta, family = UnitFamily.MASS, reason = reason)

    @Test fun sugarExampleLearnsFromTheFirstRefill() {
        // 100 g on hand, no status. Then a 1 kg refill: 100 g was "low", the 1100 g total is "high".
        val first = listOf(tx(1, TxType.OPENING_STOCK, 100 * T.G))
        assertEquals(StockLevels(null, null), StockEngine.learnLevels(first))
        val refilled = first + tx(2, TxType.PURCHASE, 1000 * T.G)
        assertEquals(StockLevels(100 * T.G, 1100 * T.G), StockEngine.learnLevels(refilled))
    }

    @Test fun levelsAreTheAverageOfTheLastThreeRefills() {
        val txs = listOf(
            tx(1, TxType.OPENING_STOCK, 100 * T.G),
            tx(2, TxType.PURCHASE, 900 * T.G),      // before 100, after 1000
            tx(3, TxType.COOKING, -800 * T.G),      // 200 left
            tx(4, TxType.PURCHASE, 800 * T.G),      // before 200, after 1000
            tx(5, TxType.COOKING, -700 * T.G),      // 300 left
            tx(6, TxType.MANUAL_ADDITION, 1200 * T.G), // before 300, after 1500
            tx(7, TxType.COOKING, -1100 * T.G),     // 400 left
            tx(8, TxType.PURCHASE, 600 * T.G)       // before 400, after 1000
        )
        val lv = StockEngine.learnLevels(txs)
        assertEquals((200 + 300 + 400) * T.G / 3, lv.low)     // first sample (100) has dropped out
        assertEquals((1000 + 1500 + 1000) * T.G / 3, lv.high)
    }

    @Test fun refillFromEmptyOnlyCountsTowardsHigh() {
        val txs = listOf(tx(1, TxType.PURCHASE, 500 * T.G), tx(2, TxType.COOKING, -500 * T.G), tx(3, TxType.PURCHASE, 700 * T.G))
        assertEquals(StockLevels(null, 700 * T.G), StockEngine.learnLevels(txs))
    }

    @Test fun manualStatusMarksFeedTheLevels() {
        val base = listOf(tx(1, TxType.OPENING_STOCK, 300 * T.G))
        assertEquals(StockLevels(300 * T.G, null), StockEngine.learnLevels(base + tx(2, TxType.STATUS_MARK, 0, "LIMITED")))
        assertEquals(StockLevels(null, 300 * T.G), StockEngine.learnLevels(base + tx(2, TxType.STATUS_MARK, 0, "PLENTY")))
    }

    @Test fun cookingAndCorrectionsAreNotRefills() {
        val txs = listOf(tx(1, TxType.OPENING_STOCK, 1000 * T.G), tx(2, TxType.COOKING, -400 * T.G), tx(3, TxType.COOKING_CORRECTION, 400 * T.G), tx(4, TxType.MANUAL_CORRECTION, 50 * T.G))
        assertEquals(StockLevels(null, null), StockEngine.learnLevels(txs))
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

    @Test fun latestManualMarkWinsAndCorrectsAnEarlierMistake() {
        // New item with 500 g, marked Sufficient by mistake, then corrected to Limited.
        val history = listOf(
            tx(1, TxType.OPENING_STOCK, 500_000),
            tx(2, TxType.STATUS_MARK, 0, "SUFFICIENT"),
            tx(3, TxType.STATUS_MARK, 0, "LIMITED")
        )
        assertEquals(StockStatus.LIMITED, StockEngine.currentMark(history))
        val levels = StockEngine.learnLevels(history)
        // The mistaken Sufficient sample is withdrawn: the only low sample is the Limited mark at 500 g.
        assertEquals(500_000L, levels.low)
        assertEquals(StockStatus.LIMITED, StockEngine.status(500_000, levels, true))
        // Once the quantity changes, the mark no longer overrides the learned levels.
        assertNull(StockEngine.currentMark(history + tx(4, TxType.COOKING, -100_000)))
        // And a mark back to Sufficient is honoured straight away too.
        val again = history + tx(4, TxType.STATUS_MARK, 0, "SUFFICIENT")
        assertEquals(StockStatus.SUFFICIENT, StockEngine.currentMark(again))
    }
}
