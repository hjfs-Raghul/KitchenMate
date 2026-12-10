package com.provincy.grocery

import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.domain.inventory.CommonItems
import com.provincy.grocery.domain.inventory.ItemMatcher
import com.provincy.grocery.domain.shopping.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {
    private val now = LocalDate.of(2026, 12, 7)

    private val receipt = """
        FRESH MART
        Date: 12/11/2025
        Basmati Rice 5kg 450.00
        Toor Dal 1 kg 165.50
        Eggs 12 pcs 84.00
        Milk 2 x 56.00
        Total 755.50
        GST 5%
        Thank you
    """.trimIndent()

    @Test fun readsShopAndDate() {
        val r = ReceiptParser.parse(receipt, emptyList(), today = now)
        assertEquals("FRESH MART", r.shopName)
        assertEquals(LocalDate.of(2025, 11, 12).toEpochDay(), r.dateEpochDay)
    }

    @Test fun skipsTotalsTaxAndNoise() {
        val r = ReceiptParser.parse(receipt, emptyList(), today = now)
        assertEquals(4, r.rows.size)
        assertTrue(r.rows.none { it.name.contains("Total", true) || it.name.contains("GST", true) })
    }

    @Test fun parsesQuantityUnitAndPrice() {
        val rows = ReceiptParser.parse(receipt, emptyList(), today = now).rows
        val rice = rows.first { it.name == "Rice" }
        assertEquals(5_000_000L, rice.qtyMilli)
        assertEquals(QtyUnit.KG, rice.unit)
        assertEquals(45000L, rice.priceCents)
        assertFalse(rice.uncertain)

        val eggs = rows.first { it.name == "Eggs" }
        assertEquals(12_000L, eggs.qtyMilli)
        assertEquals(UnitFamily.COUNT, eggs.family)
        assertEquals(8400L, eggs.priceCents)
    }

    @Test fun flagsGuessedQuantitiesAsUncertain() {
        val milk = ReceiptParser.parse(receipt, emptyList(), today = now).rows.first { it.name == "Milk" }
        assertTrue(milk.uncertain)
    }

    @Test fun flagsUnknownItemsAsUncertain() {
        val row = ReceiptParser.parseLine("Zorblax Gizmo 2 pcs 40.00", emptyList(), emptyMap())
        assertNotNull(row)
        assertTrue(row!!.uncertain)
        assertNull(row.matchedItemId)
    }

    @Test fun matchesExistingPantryItems() {
        val pantry = listOf(T.item(7, "Rice"))
        val row = ReceiptParser.parseLine("Basmati Rice 5kg 450.00", pantry, emptyMap())!!
        assertEquals(7L, row.matchedItemId)
        assertEquals("Rice", row.name)
    }

    @Test fun learnedAliasesTakePartInMatching() {
        val pantry = listOf(T.item(9, "Special Flour Blend"))
        val row = ReceiptParser.parseLine("Zorblax Gizmo 2 pcs 40.00", pantry, mapOf("zorblax gizmo" to 9L))!!
        assertEquals(9L, row.matchedItemId)
    }

    @Test fun ignoresLinesWithoutAnyQuantityOrPrice() {
        assertNull(ReceiptParser.parseLine("Welcome to our store", emptyList(), emptyMap()))
        assertNull(ReceiptParser.parseLine("Grand Total 500.00", emptyList(), emptyMap()))
    }

    @Test fun dateFormats() {
        assertEquals(LocalDate.of(2025, 11, 12).toEpochDay(), ReceiptParser.parseDate("12/11/25", now))
        assertEquals(LocalDate.of(2025, 11, 12).toEpochDay(), ReceiptParser.parseDate("2025-11-12", now))
        assertEquals(LocalDate.of(2025, 11, 12).toEpochDay(), ReceiptParser.parseDate("12 Nov 2025", now))
        assertNull(ReceiptParser.parseDate("31/02/2025", now))
        assertNull(ReceiptParser.parseDate("12/11/2030", now)) // future dates are rejected
        assertNull(ReceiptParser.parseDate("no date here", now))
    }

    @Test fun dictionaryResolvesAliasesAndPlurals() {
        assertEquals("Rice", CommonItems.find("Basmati rice")?.name)
        assertEquals("Wheat flour", CommonItems.find("atta")?.name)
        assertEquals("Onion", CommonItems.find("Onions")?.name)
        assertNull(CommonItems.find("Zorblax"))
    }

    @Test fun matcherPrefersExactNameThenDictionary() {
        val items = listOf(T.item(1, "Rice"), T.item(2, "Toor dal"))
        assertEquals(1L, ItemMatcher.match("rice", items))
        assertEquals(2L, ItemMatcher.match("Tur Dal", items))
        assertNull(ItemMatcher.match("Saffron", items))
    }

    @Test fun partialMatchingHandlesPluralsAndExtraWords() {
        val items = listOf(T.item(1, "Chickens"), T.item(2, "Chicken breast"), T.item(3, "Coconut oil"), T.item(4, "Rice flour"))
        val ids = ItemMatcher.candidates("Chicken", items).map { it.itemId }
        assertEquals(1L, ids.first())          // plural of the same word is the best match
        assertEquals(true, 2L in ids)          // "chicken breast" is a weaker partial match
        assertEquals(true, ItemMatcher.sameProduct("Chicken", "chickens"))
        assertEquals(false, ItemMatcher.sameProduct("Chicken", "Chicken breast"))
        assertNull(ItemMatcher.match("Coconut", items))   // coconut is not coconut oil
        assertNull(ItemMatcher.match("Rice", items))      // rice is not rice flour
        assertEquals(2L, ItemMatcher.match("Boneless chicken breast", items))
    }
}
