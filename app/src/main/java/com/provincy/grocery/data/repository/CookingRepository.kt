package com.provincy.grocery.data.repository

import androidx.room.withTransaction
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.CookingAllocation
import com.provincy.grocery.data.local.CookingIngredient
import com.provincy.grocery.data.local.CookingSession
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.domain.cooking.CookingDraft
import com.provincy.grocery.domain.inventory.StockEngine

class ExpiredNotConfirmedException(val itemName: String) : Exception("$itemName is only available from expired stock. Confirm to use it.")
class InsufficientStockException(val itemName: String, val shortageMilli: Long) : Exception("Not enough $itemName in stock.")

class CookingRepository(private val db: AppDatabase) {
    private val cooking = db.cookingDao()
    private val stock = db.stockDao()
    private val catalog = db.catalogDao()

    val sessions = cooking.observeSessions()
    val allIngredients = cooking.observeAllIngredients()
    fun session(id: Long) = cooking.observeSession(id)
    fun ingredients(id: Long) = cooking.observeIngredients(id)

    /**
     * Saves the session and deducts stock in one database transaction. If anything fails
     * (expired stock not confirmed, shortage not accepted, any DB error) the transaction rolls back
     * and no stock is touched. Batches are re-read inside the transaction so the plan is always current.
     */
    suspend fun save(d: CookingDraft): Long = db.withTransaction {
        val today = Dates.today()
        val sessionId = cooking.insertSession(CookingSession(recipeId = d.recipeId, title = d.title.ifBlank { "Custom dish" }, servings = d.servings))
        for (line in d.lines) {
            if (line.skipped) {
                // Kept in the record so history can show what was left out, but no stock is touched.
                cooking.insertIngredient(CookingIngredient(sessionId = sessionId, itemId = line.itemId, name = line.name, family = line.family, requestedMilli = 0, usedMilli = 0))
                continue
            }
            if (line.requestedMilli <= 0) continue
            val itemId = line.itemId
            if (itemId == null) {
                cooking.insertIngredient(CookingIngredient(sessionId = sessionId, itemId = null, name = line.name, family = line.family, requestedMilli = line.requestedMilli, usedMilli = line.requestedMilli))
                continue
            }
            // Stock of same-product duplicates is pooled; every batch keeps its own item for the audit trail.
            val batches = (listOf(itemId) + line.alsoItemIds).distinct().flatMap { stock.activeBatches(it) }
            val clean = StockEngine.allocate(batches, line.requestedMilli, today, allowExpired = false)
            val plan = if (clean.shortageMilli > 0 && clean.blockedExpiredMilli > 0) {
                if (!line.confirmedExpired) throw ExpiredNotConfirmedException(line.name)
                StockEngine.allocate(batches, line.requestedMilli, today, allowExpired = true)
            } else clean
            if (plan.shortageMilli > 0 && !d.acceptShortage) throw InsufficientStockException(line.name, plan.shortageMilli)

            val ingId = cooking.insertIngredient(
                CookingIngredient(
                    sessionId = sessionId, itemId = itemId, name = line.name, family = line.family,
                    requestedMilli = line.requestedMilli, usedMilli = plan.allocatedMilli, shortageMilli = plan.shortageMilli
                )
            )
            for (p in plan.parts) {
                val b = stock.batch(p.batchId) ?: error("Batch missing")
                check(b.remainingMilli >= p.milli) { "Batch changed during save" }
                stock.updateBatch(b.copy(remainingMilli = b.remainingMilli - p.milli))
                stock.insertTx(
                    StockTransaction(
                        itemId = b.itemId, batchId = b.id, type = TxType.COOKING, deltaMilli = -p.milli,
                        family = line.family, cookingSessionId = sessionId, reason = d.title.ifBlank { "Cooking" }
                    )
                )
                cooking.insertAllocation(CookingAllocation(ingredientId = ingId, batchId = b.id, itemId = b.itemId, milli = p.milli))
            }
        }
        sessionId
    }

    /**
     * Undoes a cooking session by restoring exactly what each batch gave, through compensating
     * transactions (history is never edited). A reversed session cannot be reversed again,
     * which prevents double restoration.
     */
    suspend fun undo(sessionId: Long): Boolean = db.withTransaction {
        val s = cooking.session(sessionId) ?: return@withTransaction false
        if (s.reversed) return@withTransaction false
        for (ing in cooking.ingredients(sessionId)) {
            for (a in cooking.allocations(ing.id)) {
                val b = stock.batch(a.batchId) ?: continue
                stock.updateBatch(b.copy(remainingMilli = (b.remainingMilli + a.milli).coerceAtMost(b.originalMilli)))
                stock.insertTx(
                    StockTransaction(
                        itemId = a.itemId, batchId = b.id, type = TxType.COOKING_CORRECTION, deltaMilli = a.milli,
                        family = ing.family, cookingSessionId = sessionId, reason = "Undo: ${s.title}"
                    )
                )
            }
        }
        cooking.updateSession(s.copy(reversed = true, reversedAt = System.currentTimeMillis()))
        true
    }

    /**
     * Deletes a cooking record. Ingredients that were still taken from stock are always returned to the pantry
     * first (through the same compensating transactions as Undo), so deleting never loses stock.
     */
    suspend fun delete(sessionId: Long) = db.withTransaction {
        cooking.session(sessionId) ?: return@withTransaction
        undo(sessionId)
        cooking.deleteSession(sessionId)
    }

    /**
     * Edits a saved session. [usedMilli] maps ingredient id to the corrected quantity actually used.
     * Smaller amounts give stock back to the batches it came from (latest allocation first); larger amounts take
     * more using FEFO/FIFO. Every change is a normal audited transaction, and Undo still restores exactly what is
     * allocated. Not allowed for undone sessions. Throws [InsufficientStockException] if more is needed than is in stock.
     */
    suspend fun update(sessionId: Long, title: String, servings: Int, note: String, usedMilli: Map<Long, Long>) = db.withTransaction {
        val s = cooking.session(sessionId) ?: error("Cooking record not found")
        check(!s.reversed) { "An undone session cannot be edited" }
        val today = Dates.today()
        val newTitle = title.trim().ifBlank { s.title }
        for (ing in cooking.ingredients(sessionId)) {
            val target = usedMilli[ing.id] ?: continue
            require(target >= 0) { "${ing.name}: quantity cannot be negative" }
            val delta = target - ing.usedMilli
            if (delta == 0L) continue
            val itemId = ing.itemId
            if (itemId != null) {
                if (delta < 0) {
                    var give = -delta
                    for (a in cooking.allocations(ing.id).sortedByDescending { it.id }) {
                        if (give <= 0) break
                        val part = minOf(give, a.milli)
                        val b = stock.batch(a.batchId) ?: continue
                        stock.updateBatch(b.copy(remainingMilli = (b.remainingMilli + part).coerceAtMost(b.originalMilli)))
                        stock.insertTx(StockTransaction(itemId = itemId, batchId = b.id, type = TxType.COOKING_CORRECTION, deltaMilli = part, family = ing.family, cookingSessionId = sessionId, reason = "Edited: $newTitle"))
                        if (part == a.milli) cooking.deleteAllocation(a.id) else cooking.updateAllocation(a.copy(milli = a.milli - part))
                        give -= part
                    }
                } else {
                    val plan = StockEngine.allocate(stock.activeBatches(itemId), delta, today, allowExpired = false)
                    if (plan.shortageMilli > 0) throw InsufficientStockException(ing.name, plan.shortageMilli)
                    for (p in plan.parts) {
                        val b = stock.batch(p.batchId) ?: error("Batch missing")
                        stock.updateBatch(b.copy(remainingMilli = b.remainingMilli - p.milli))
                        stock.insertTx(StockTransaction(itemId = itemId, batchId = b.id, type = TxType.COOKING, deltaMilli = -p.milli, family = ing.family, cookingSessionId = sessionId, reason = "Edited: $newTitle"))
                        cooking.insertAllocation(CookingAllocation(ingredientId = ing.id, batchId = b.id, itemId = itemId, milli = p.milli))
                    }
                }
            }
            cooking.updateIngredient(ing.copy(usedMilli = target, requestedMilli = target + ing.shortageMilli))
        }
        cooking.updateSession(s.copy(title = newTitle, servings = servings.coerceAtLeast(1), note = note.trim()))
    }
}
