package com.provincy.grocery

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.data.repository.CookingRepository
import com.provincy.grocery.data.repository.ExpiredNotConfirmedException
import com.provincy.grocery.data.repository.InsufficientStockException
import com.provincy.grocery.data.repository.InventoryRepository
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.PurchaseRow
import com.provincy.grocery.data.repository.SettingsRepository
import com.provincy.grocery.data.repository.ShoppingRepository
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.domain.cooking.CookingDraft
import com.provincy.grocery.domain.cooking.DraftLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a device or emulator against an in-memory Room database: ./gradlew connectedDebugAndroidTest */
@RunWith(AndroidJUnit4::class)
class InventoryDatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var inventory: InventoryRepository
    private lateinit var cooking: CookingRepository
    private lateinit var shopping: ShoppingRepository
    private var categoryId = 0L
    private val kg = { v: Double -> Qty.toMilli(v, QtyUnit.KG) }

    @Before fun setUp() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        inventory = InventoryRepository(db, SettingsRepository(ctx))
        cooking = CookingRepository(db)
        shopping = ShoppingRepository(db, inventory)
        categoryId = db.catalogDao().insertCategory(GroceryCategory(name = "Grains"))
    }

    @After fun tearDown() = db.close()

    private suspend fun newItem(name: String) = inventory.createItem(name, categoryId, UnitFamily.MASS, QtyUnit.KG)
    private fun draft(vararg lines: DraftLine, accept: Boolean = false) = CookingDraft("Test dish", null, 2, lines.toList(), accept)
    private fun line(key: Long, itemId: Long, milli: Long, confirmed: Boolean = false) = DraftLine(key, itemId, "Item$itemId", UnitFamily.MASS, milli, confirmed)
    private suspend fun remaining(itemId: Long) = db.stockDao().activeBatches(itemId).sumOf { it.remainingMilli }

    @Test fun cookingDeductsAcrossBatchesAndKeepsExactAllocation() = runBlocking {
        val rice = newItem("Rice")
        val today = Dates.today()
        val b1 = inventory.addStock(rice, kg(1.0), today - 20, null)
        val b2 = inventory.addStock(rice, kg(2.0), today - 5, null)
        val sessionId = cooking.save(draft(line(1, rice, kg(1.5))))
        assertEquals(kg(1.5), remaining(rice))
        val ing = db.cookingDao().ingredients(sessionId).single()
        val parts = db.cookingDao().allocations(ing.id).associate { it.batchId to it.milli }
        assertEquals(mapOf(b1 to kg(1.0), b2 to kg(0.5)), parts) // oldest batch first, exact split kept
    }

    @Test fun expiredBatchIsNotConsumedWithoutConfirmationAndNothingIsSaved() = runBlocking {
        val milk = newItem("Milk")
        val today = Dates.today()
        inventory.addStock(milk, kg(1.0), today - 10, today - 2) // expired
        try { cooking.save(draft(line(1, milk, kg(0.5)))); fail("expected ExpiredNotConfirmedException") }
        catch (e: ExpiredNotConfirmedException) { }
        assertEquals(kg(1.0), remaining(milk))
        assertTrue(db.cookingDao().observeSessions().first().isEmpty())
    }

    @Test fun failedSaveRollsBackEarlierLinesToo() = runBlocking {
        val rice = newItem("Rice"); val dal = newItem("Dal")
        inventory.addStock(rice, kg(2.0)); inventory.addStock(dal, kg(0.1))
        try { cooking.save(draft(line(1, rice, kg(1.0)), line(2, dal, kg(5.0)))); fail("expected InsufficientStockException") }
        catch (e: InsufficientStockException) { }
        assertEquals(kg(2.0), remaining(rice)) // first line was not left half-deducted
        assertEquals(kg(0.1), remaining(dal))
        assertTrue(db.cookingDao().observeSessions().first().isEmpty())
    }

    @Test fun acceptedShortageDeductsOnlyWhatExistsAndNeverGoesNegative() = runBlocking {
        val dal = newItem("Dal")
        inventory.addStock(dal, kg(0.3))
        val sid = cooking.save(draft(line(1, dal, kg(1.0)), accept = true))
        assertEquals(0L, remaining(dal))
        val ing = db.cookingDao().ingredients(sid).single()
        assertEquals(kg(0.3), ing.usedMilli); assertEquals(kg(0.7), ing.shortageMilli)
        assertTrue(db.stockDao().observeBatches(dal).first().all { it.remainingMilli >= 0 })
    }

    @Test fun undoRestoresStockExactlyOnce() = runBlocking {
        val rice = newItem("Rice")
        inventory.addStock(rice, kg(2.0))
        val sid = cooking.save(draft(line(1, rice, kg(1.2))))
        assertEquals(kg(0.8), remaining(rice))
        assertTrue(cooking.undo(sid))
        assertEquals(kg(2.0), remaining(rice))
        assertFalse(cooking.undo(sid)) // second undo is refused: no double restoration
        assertEquals(kg(2.0), remaining(rice))
        val types = db.stockDao().observeTransactionsFor(rice).first().map { it.type }
        assertTrue(TxType.COOKING in types && TxType.COOKING_CORRECTION in types) // history kept, never edited
    }

    @Test fun purchaseCreatesSeparateBatchesAndHistory() = runBlocking {
        val rice = newItem("Rice")
        inventory.addStock(rice, kg(1.0), purchaseDate = Dates.today() - 30)
        val row = PurchaseRow(key = 1, itemId = rice, name = "Rice", family = UnitFamily.MASS, unit = QtyUnit.KG, qtyMilli = kg(2.0), priceCents = 12000)
        shopping.confirmPurchase(PurchaseDraft("Corner Shop", Dates.today(), StockSource.MANUAL, listOf(row)))
        val batches = db.stockDao().observeBatches(rice).first()
        assertEquals(2, batches.size) // old batch preserved, new batch added
        assertEquals(kg(3.0), remaining(rice))
        assertEquals(1, shopping.records.first().size)
    }

    @Test fun adjustingDownTakesFromBatchesInOrderAndLogsIt() = runBlocking {
        val rice = newItem("Rice")
        inventory.addStock(rice, kg(1.0), purchaseDate = Dates.today() - 9)
        inventory.addStock(rice, kg(1.0), purchaseDate = Dates.today() - 1)
        inventory.adjustTotalTo(rice, kg(0.5), "Spilled")
        assertEquals(kg(0.5), remaining(rice))
        assertTrue(db.stockDao().observeTransactionsFor(rice).first().any { it.type == TxType.MANUAL_CORRECTION })
    }
}
