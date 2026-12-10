package com.provincy.grocery.domain.cooking

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.domain.inventory.StockEngine

/** One ingredient line while the user prepares a cooking session. */
data class DraftLine(
    val key: Long,
    val itemId: Long?,
    val name: String,
    val family: UnitFamily,
    val requestedMilli: Long,
    val confirmedExpired: Boolean = false,
    /** Not used this time (missing or out of stock). Recorded as skipped; nothing is deducted. */
    val skipped: Boolean = false,
    /** Other pantry items that are the same product (for example "Chicken" and "Chickens"); their stock is used too. */
    val alsoItemIds: List<Long> = emptyList()
)

data class CookingDraft(
    val title: String,
    val recipeId: Long?,
    val servings: Int,
    val lines: List<DraftLine>,
    /** The user agreed to record the session while deducting only what is actually in stock. */
    val acceptShortage: Boolean
)

/** What would happen to one line if the session were saved right now. */
data class LinePreview(
    val line: DraftLine,
    val availableMilli: Long,          // usable (non-expired) stock
    val expiredMilli: Long,            // stock held in expired batches
    val deductMilli: Long,             // what will actually be taken
    val shortageMilli: Long,
    val needsExpiredConfirmation: Boolean,
    val untracked: Boolean             // not linked to a pantry item, so nothing is deducted
) {
    val blocked: Boolean get() = needsExpiredConfirmation || shortageMilli > 0
}

object CookingPlanner {
    fun preview(line: DraftLine, batches: List<StockBatch>, today: Long): LinePreview {
        if (line.itemId == null) {
            return LinePreview(line, 0, 0, 0, 0, needsExpiredConfirmation = false, untracked = true)
        }
        val clean = StockEngine.allocate(batches, line.requestedMilli, today, allowExpired = false)
        val expiredTotal = clean.blockedExpiredMilli
        val available = StockEngine.total(batches) - expiredTotal
        val needsExpired = clean.shortageMilli > 0 && expiredTotal > 0 && !line.confirmedExpired
        val effective = if (clean.shortageMilli > 0 && expiredTotal > 0 && line.confirmedExpired)
            StockEngine.allocate(batches, line.requestedMilli, today, allowExpired = true) else clean
        return LinePreview(
            line = line,
            availableMilli = available,
            expiredMilli = expiredTotal,
            deductMilli = if (needsExpired) clean.allocatedMilli else effective.allocatedMilli,
            shortageMilli = if (needsExpired) 0 else effective.shortageMilli,
            needsExpiredConfirmation = needsExpired,
            untracked = false
        )
    }
}
