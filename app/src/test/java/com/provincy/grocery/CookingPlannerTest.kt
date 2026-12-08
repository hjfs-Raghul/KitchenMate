package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.domain.cooking.CookingPlanner
import com.provincy.grocery.domain.cooking.DraftLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookingPlannerTest {
    private val today = 100L
    private fun line(request: Long, confirmed: Boolean = false, itemId: Long? = 1) =
        DraftLine(1, itemId, "Rice", UnitFamily.MASS, request, confirmed)

    @Test fun sufficientFreshStockDeductsExactlyWhatWasChosen() {
        val p = CookingPlanner.preview(line(500), listOf(T.batch(1, 1, 1000)), today)
        assertEquals(500L, p.deductMilli)
        assertEquals(0L, p.shortageMilli)
        assertFalse(p.blocked)
    }

    @Test fun shortageIsReportedAndNeverDeductedBeyondStock() {
        val p = CookingPlanner.preview(line(1500), listOf(T.batch(1, 1, 1000)), today)
        assertEquals(1000L, p.deductMilli)
        assertEquals(500L, p.shortageMilli)
        assertTrue(p.blocked) // the user must make an explicit choice
    }

    @Test fun expiredStockNeedsConfirmationWhenFreshIsNotEnough() {
        val batches = listOf(T.batch(1, 1, 1000), T.batch(2, 1, 500, expiry = 90))
        val p = CookingPlanner.preview(line(1200), batches, today)
        assertTrue(p.needsExpiredConfirmation)
        assertEquals(500L, p.expiredMilli)
        assertEquals(1000L, p.deductMilli) // only fresh stock until confirmed
    }

    @Test fun confirmedExpiredStockIsUsed() {
        val batches = listOf(T.batch(1, 1, 1000), T.batch(2, 1, 500, expiry = 90))
        val p = CookingPlanner.preview(line(1200, confirmed = true), batches, today)
        assertFalse(p.needsExpiredConfirmation)
        assertEquals(1200L, p.deductMilli)
        assertEquals(0L, p.shortageMilli)
    }

    @Test fun freshStockAloneNeverTouchesExpired() {
        val batches = listOf(T.batch(1, 1, 1000), T.batch(2, 1, 500, expiry = 90))
        val p = CookingPlanner.preview(line(800), batches, today)
        assertFalse(p.needsExpiredConfirmation)
        assertEquals(800L, p.deductMilli)
    }

    @Test fun onlyExpiredStockStillRequiresConfirmation() {
        val p = CookingPlanner.preview(line(300), listOf(T.batch(1, 1, 500, expiry = 90)), today)
        assertTrue(p.needsExpiredConfirmation)
        assertEquals(0L, p.deductMilli)
    }

    @Test fun ingredientsOutsideThePantryAreNotDeducted() {
        val p = CookingPlanner.preview(line(300, itemId = null), emptyList(), today)
        assertTrue(p.untracked)
        assertEquals(0L, p.deductMilli)
        assertFalse(p.blocked)
    }
}
