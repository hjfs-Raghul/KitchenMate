package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockSource

/** Small builders so tests read clearly. Quantities are in milli base units (1 g = 1000). */
object T {
    const val G = 1000L
    const val KG = 1_000_000L

    fun item(id: Long, name: String, family: UnitFamily = UnitFamily.MASS, unit: String = "KG") =
        GroceryItem(id = id, name = name, categoryId = 1, family = family, displayUnit = unit)

    fun batch(
        id: Long, itemId: Long, remaining: Long, purchase: Long = 0, expiry: Long? = null, original: Long = remaining
    ) = StockBatch(
        id = id, itemId = itemId, purchaseDate = purchase, originalMilli = original, remainingMilli = remaining,
        expiryDate = expiry, source = StockSource.MANUAL
    )
}
