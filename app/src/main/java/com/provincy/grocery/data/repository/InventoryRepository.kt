package com.provincy.grocery.data.repository

import androidx.room.withTransaction
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.ItemAlias
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.ItemMatcher
import com.provincy.grocery.domain.inventory.StockEngine
import com.provincy.grocery.domain.inventory.StockStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class InventoryRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
) {
    private val catalog = db.catalogDao()
    private val stock = db.stockDao()

    val categories = catalog.observeCategories()
    val transactions = stock.observeTransactions(500)
    fun transactionsFor(itemId: Long) = stock.observeTransactionsFor(itemId)
    fun batchesFor(itemId: Long) = stock.observeBatches(itemId)
    fun observeActiveBatches() = stock.observeActiveBatches()

    /** Every active item with its derived totals, status and batch flags. */
    /**
     * Every screen reads this one shared, cached calculation instead of rebuilding it: it is computed once per
     * database change, off the main thread, and the latest result is replayed at once when a screen opens.
     */
    private val sharedStock: kotlinx.coroutines.flow.SharedFlow<List<ItemStock>> by lazy {
        computeStock().flowOn(kotlinx.coroutines.Dispatchers.Default)
            .shareIn(scope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(60_000), replay = 1)
    }

    fun observeStock(): Flow<List<ItemStock>> = sharedStock

    private fun computeStock(): Flow<List<ItemStock>> = combine(
        catalog.observeItems(), catalog.observeCategories(), stock.observeAllTransactions(),
        stock.observeActiveBatches(), settings.settings
    ) { items, cats, txs, batches, s ->
        val today = Dates.today()
        val catById = cats.associateBy { it.id }
        val txByItem = txs.groupBy { it.itemId }
        val byItem = batches.groupBy { it.itemId }
        items.map {
            val history = txByItem[it.id].orEmpty()
            StockEngine.summarize(
                it, catById[it.categoryId], StockEngine.learnLevels(history), byItem[it.id].orEmpty(),
                today, s.daysBeforeExpiry, s.oldPurchaseMonths, hasHistory = history.isNotEmpty(),
                manualMark = StockEngine.currentMark(history)
            )
        }
    }

    fun observeItem(id: Long): Flow<ItemStock?> = observeStock().map { list -> list.firstOrNull { it.item.id == id } }

    suspend fun items(): List<GroceryItem> = catalog.items()
    suspend fun item(id: Long) = catalog.item(id)
    suspend fun aliasMap(): Map<String, Long> = catalog.aliases().associate { it.alias to it.itemId }
    suspend fun learnAlias(text: String, itemId: Long) {
        val key = text.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (key.isNotEmpty()) catalog.upsertAlias(ItemAlias(key, itemId))
    }

    suspend fun categoryIdByName(name: String): Long? =
        categories.first().firstOrNull { it.name.equals(name, true) }?.id

    suspend fun createItem(
        name: String, categoryId: Long, family: UnitFamily, displayUnit: QtyUnit, packageSizeMilli: Long? = null
    ): Long = db.withTransaction { createItemInTx(name, categoryId, family, displayUnit, packageSizeMilli) }

    internal suspend fun createItemInTx(
        name: String, categoryId: Long, family: UnitFamily, displayUnit: QtyUnit, packageSizeMilli: Long?
    ): Long = catalog.insertItem(
        GroceryItem(name = name.trim(), categoryId = categoryId, family = family, displayUnit = displayUnit.name, packageSizeMilli = packageSizeMilli)
    )

    suspend fun updateItem(item: GroceryItem) = catalog.updateItem(item)

    /**
     * The user says what the current quantity means (Limited, Sufficient or Plenty). Stored as a zero-quantity
     * audit transaction; [StockEngine.learnLevels] uses it as a sample, so levels keep adapting.
     */
    suspend fun markStatus(itemId: Long, status: StockStatus) = db.withTransaction {
        require(status != StockStatus.OUT) { "Out of stock follows from the quantity" }
        val item = catalog.item(itemId) ?: error("Item not found")
        if (StockEngine.total(stock.activeBatches(itemId)) <= 0) return@withTransaction
        stock.insertTx(StockTransaction(itemId = itemId, type = TxType.STATUS_MARK, deltaMilli = 0, family = item.family, reason = status.name))
    }

    data class BulkEntry(val name: String, val categoryId: Long, val unit: QtyUnit, val qtyMilli: Long?)
    data class BulkResult(val created: Int, val addedToExisting: Int)

    /**
     * Adds several items in one transaction (all or nothing). A name that already exists in the pantry (same product,
     * same kind of measurement) gets the quantity added to that item instead of a duplicate. No expiry is set;
     * that is done per item afterwards.
     */
    suspend fun addItemsBulk(entries: List<BulkEntry>): BulkResult = db.withTransaction {
        var created = 0
        var merged = 0
        for (e in entries) {
            val same = findSameProduct(e.name, e.unit.family).firstOrNull()
            val id = same?.id ?: createItemInTx(e.name, e.categoryId, e.unit.family, e.unit, null)
            if (same != null) merged++ else created++
            e.qtyMilli?.takeIf { it > 0 }?.let {
                addStock(id, it, Dates.today(), null, null, if (same != null) StockSource.MANUAL else StockSource.OPENING,
                    if (same != null) TxType.MANUAL_ADDITION else TxType.OPENING_STOCK, if (same != null) "Added" else "Opening stock")
            }
        }
        BulkResult(created, merged)
    }

    /**
     * Makes sure each (name, kind of measurement) has a pantry item. A name that matches an existing item
     * (in any measurement) is left alone; an unknown name becomes a new item with zero stock, in the category
     * the dictionary suggests (else "Other"). No stock or history is created.
     */
    suspend fun ensurePantryItems(wanted: List<Pair<String, UnitFamily>>) = db.withTransaction {
        val items = catalog.items().toMutableList()
        val aliases = catalog.aliases().associate { it.alias to it.itemId }
        val cats = categories.first()
        for ((rawName, family) in wanted) {
            val name = rawName.trim()
            if (name.isEmpty() || ItemMatcher.candidates(name, items, aliases).isNotEmpty()) continue
            val catName = com.provincy.grocery.domain.inventory.CommonItems.find(name)?.category
            val cat = cats.firstOrNull { it.name == catName } ?: cats.firstOrNull { it.name.equals("Other", true) } ?: cats.firstOrNull() ?: continue
            val unit = when (family) { UnitFamily.MASS -> QtyUnit.KG; UnitFamily.VOLUME -> QtyUnit.L; UnitFamily.COUNT -> QtyUnit.PIECE }
            val id = createItemInTx(name, cat.id, family, unit, null)
            catalog.item(id)?.let { items += it }
        }
    }

    /** Sets, changes or clears the expiry date of one batch. Quantities and history are untouched. */
    suspend fun setBatchExpiry(batchId: Long, expiry: Long?) {
        val b = stock.batch(batchId) ?: return
        stock.updateBatch(b.copy(expiryDate = expiry))
    }

    /** Active items that are the same product as [name] (ignoring case, order and plurals) in the same unit family. */
    suspend fun findSameProduct(name: String, family: UnitFamily, excludeId: Long? = null): List<GroceryItem> =
        catalog.items().filter { it.id != excludeId && it.family == family && ItemMatcher.sameProduct(it.name, name) }

    /**
     * Merges [fromId] into [intoId] in one transaction: batches, history, cooking records, shopping records and aliases all
     * move to the surviving item, the old name becomes an alias, and the old item is archived. Stock is neither created nor lost.
     */
    suspend fun mergeItems(fromId: Long, intoId: Long) = db.withTransaction {
        require(fromId != intoId) { "Choose a different item" }
        val from = catalog.item(fromId) ?: error("Item not found")
        val into = catalog.item(intoId) ?: error("Item not found")
        require(from.family == into.family) { "Items must be measured the same way (weight, volume or count)" }
        catalog.moveBatches(fromId, intoId)
        catalog.moveTransactions(fromId, intoId)
        catalog.moveCookingIngredients(fromId, intoId)
        catalog.moveAllocations(fromId, intoId)
        catalog.moveShoppingItems(fromId, intoId)
        catalog.moveListItems(fromId, intoId)
        catalog.moveAliases(fromId, intoId)
        learnAlias(from.name, intoId)
        catalog.updateItem(from.copy(archived = true))
    }

    /** Archives an item. Items that still hold stock cannot be archived, so quantities are never lost silently. */
    suspend fun archiveItem(itemId: Long): Boolean = db.withTransaction {
        val item = catalog.item(itemId) ?: return@withTransaction false
        if (StockEngine.total(stock.activeBatches(itemId)) > 0) return@withTransaction false
        catalog.updateItem(item.copy(archived = true)); true
    }

    /** Adds a new batch and its audit transaction. Always creates a batch; never overwrites existing stock. */
    suspend fun addStock(
        itemId: Long, qtyMilli: Long, purchaseDate: Long = Dates.today(), expiry: Long? = null,
        priceCents: Long? = null, source: StockSource = StockSource.MANUAL,
        type: TxType = TxType.MANUAL_ADDITION, reason: String? = null, shoppingRecordId: Long? = null
    ): Long = db.withTransaction { addStockInTx(itemId, qtyMilli, purchaseDate, expiry, priceCents, source, type, reason, shoppingRecordId) }

    internal suspend fun addStockInTx(
        itemId: Long, qtyMilli: Long, purchaseDate: Long, expiry: Long?, priceCents: Long?,
        source: StockSource, type: TxType, reason: String?, shoppingRecordId: Long?
    ): Long {
        require(qtyMilli > 0) { "Quantity must be greater than zero" }
        val item = catalog.item(itemId) ?: error("Item not found")
        val batchId = stock.insertBatch(
            StockBatch(
                itemId = itemId, purchaseDate = purchaseDate, originalMilli = qtyMilli, remainingMilli = qtyMilli,
                expiryDate = expiry, priceCents = priceCents, source = source, shoppingRecordId = shoppingRecordId
            )
        )
        stock.insertTx(
            StockTransaction(
                itemId = itemId, batchId = batchId, type = type, deltaMilli = qtyMilli, family = item.family,
                shoppingRecordId = shoppingRecordId, reason = reason
            )
        )
        return batchId
    }

    /**
     * Sets the item's total to [targetMilli]. Increases create a correction batch; decreases take stock
     * from batches in FEFO/FIFO order. Both are recorded as transactions so history stays auditable.
     */
    suspend fun adjustTotalTo(itemId: Long, targetMilli: Long, reason: String?) = db.withTransaction {
        require(targetMilli >= 0) { "Quantity cannot be negative" }
        val item = catalog.item(itemId) ?: error("Item not found")
        val batches = stock.activeBatches(itemId)
        val current = StockEngine.total(batches)
        when {
            targetMilli > current -> addStockInTx(
                itemId, targetMilli - current, Dates.today(), null, null,
                StockSource.CORRECTION, TxType.MANUAL_CORRECTION, reason ?: "Stock correction", null
            )
            targetMilli < current -> {
                val plan = StockEngine.allocate(batches, current - targetMilli, Dates.today(), allowExpired = true)
                for (p in plan.parts) {
                    val b = stock.batch(p.batchId) ?: continue
                    stock.updateBatch(b.copy(remainingMilli = b.remainingMilli - p.milli))
                    stock.insertTx(
                        StockTransaction(itemId = itemId, batchId = b.id, type = TxType.MANUAL_CORRECTION, deltaMilli = -p.milli, family = item.family, reason = reason ?: "Stock correction")
                    )
                }
            }
            else -> Unit
        }
    }

    /** Records wastage (for example, spoiled stock) against one batch. Cannot exceed the batch's remaining quantity. */
    suspend fun writeOff(batchId: Long, qtyMilli: Long, reason: String?) = db.withTransaction {
        val b = stock.batch(batchId) ?: error("Batch not found")
        require(qtyMilli > 0 && qtyMilli <= b.remainingMilli) { "Quantity exceeds what is left in this batch" }
        val item = catalog.item(b.itemId) ?: error("Item not found")
        stock.updateBatch(b.copy(remainingMilli = b.remainingMilli - qtyMilli))
        stock.insertTx(
            StockTransaction(itemId = b.itemId, batchId = b.id, type = TxType.WASTAGE, deltaMilli = -qtyMilli, family = item.family, reason = reason ?: "Wastage")
        )
    }
}
