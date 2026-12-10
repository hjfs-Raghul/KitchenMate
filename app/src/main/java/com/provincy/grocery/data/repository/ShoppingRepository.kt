package com.provincy.grocery.data.repository

import androidx.room.withTransaction
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.ShoppingItem
import com.provincy.grocery.data.local.ShoppingListItem
import com.provincy.grocery.data.local.ShoppingRecord
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.StockStatus
import kotlinx.coroutines.flow.first

/** One reviewed row of a purchase (typed in or taken from a receipt). */
data class PurchaseRow(
    val key: Long,
    val listItemId: Long? = null,
    val itemId: Long? = null,           // null = create a new pantry item from this row
    val name: String,
    val family: UnitFamily,
    val unit: QtyUnit,
    val qtyMilli: Long,
    val priceCents: Long? = null,
    val expiryDate: Long? = null,
    val categoryId: Long? = null,
    val uncertain: Boolean = false,
    val rawText: String = ""
)

data class PurchaseDraft(
    val shopName: String,
    val purchaseDate: Long,
    val source: StockSource,
    val rows: List<PurchaseRow>
)

data class SuggestedItem(val stock: ItemStock, val suggestedMilli: Long)

class ShoppingRepository(private val db: AppDatabase, private val inventory: InventoryRepository) {
    private val dao = db.shoppingDao()
    private val catalog = db.catalogDao()

    val list = dao.observeList()
    val records = dao.observeRecords()
    val shoppingItems = dao.observeShoppingItems()

    suspend fun add(item: ShoppingListItem) = dao.insertListItem(item)
    suspend fun update(item: ShoppingListItem) = dao.updateListItem(item)
    suspend fun remove(id: Long) = dao.deleteListItem(id)

    /** Suggestions: items that are out of stock or limited and not already on the list. */
    fun suggestions(stock: List<ItemStock>, onList: List<ShoppingListItem>): List<SuggestedItem> {
        val listed = onList.mapNotNull { it.itemId }.toSet()
        return stock.filter { it.item.id !in listed && (it.status == StockStatus.OUT || it.status == StockStatus.LIMITED) }
            .sortedBy { if (it.status == StockStatus.OUT) 0 else 1 }
            .map { s ->
                // Aim for the learned "high" level; with no history yet, suggest one standard pack (1 kg, 1 L or 1 piece).
                val fallback = if (s.item.family == UnitFamily.COUNT) 1_000L else 1_000_000L
                val pack = s.item.packageSizeMilli ?: fallback
                val target = maxOf(s.highMilli ?: 0L, pack, (s.lowMilli ?: 0L) * 2)
                SuggestedItem(s, (target - s.totalMilli).coerceAtLeast(pack))
            }
    }

    /**
     * Confirms a purchase: writes the shopping record, one stock batch per row, and the audit
     * transaction for each. All of it happens in one database transaction.
     */
    suspend fun confirmPurchase(d: PurchaseDraft): Long = db.withTransaction {
        require(d.rows.isNotEmpty()) { "Add at least one item" }
        val total = d.rows.mapNotNull { it.priceCents }.takeIf { it.isNotEmpty() }?.sum()
        val recordId = dao.insertRecord(ShoppingRecord(shopName = d.shopName.trim(), purchaseDate = d.purchaseDate, totalCents = total, source = d.source))
        val fallbackCategory = catalogFirstCategory()
        for (row in d.rows) {
            require(row.qtyMilli > 0) { "${row.name}: quantity must be greater than zero" }
            val itemId = row.itemId ?: inventory.createItemInTx(
                row.name, row.categoryId ?: fallbackCategory, row.family, row.unit, null
            )
            val batchId = inventory.addStockInTx(
                itemId, row.qtyMilli, d.purchaseDate, row.expiryDate, row.priceCents,
                if (d.source == StockSource.RECEIPT) StockSource.RECEIPT else StockSource.PURCHASE,
                TxType.PURCHASE, "Purchase" + d.shopName.takeIf { it.isNotBlank() }?.let { " – $it" }.orEmpty(), recordId
            )
            dao.insertShoppingItem(
                ShoppingItem(recordId = recordId, itemId = itemId, name = row.name, family = row.family, qtyMilli = row.qtyMilli, priceCents = row.priceCents, expiryDate = row.expiryDate, batchId = batchId)
            )
            row.listItemId?.let { dao.deleteListItem(it) }
            // Whatever way the purchase was entered (list, receipt, manual), a bought item leaves the shopping list.
            dao.deleteListItemsForItem(itemId)
            if (row.rawText.isNotBlank() && row.itemId != null) inventory.learnAlias(row.rawText, row.itemId)
        }
        recordId
    }

    private suspend fun catalogFirstCategory(): Long = inventory.categories.first().first().id
}
