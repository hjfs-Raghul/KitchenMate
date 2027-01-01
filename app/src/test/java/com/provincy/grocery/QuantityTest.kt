package com.provincy.grocery

import com.provincy.grocery.core.common.Money
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuantityTest {
    @Test fun parsesDecimalsAndCommas() {
        assertEquals(1_500_000L, Qty.parse("1.5", QtyUnit.KG))
        assertEquals(2_500_000L, Qty.parse("2,5", QtyUnit.KG))
        assertEquals(250_000L, Qty.parse("250", QtyUnit.G))
    }

    @Test fun rejectsInvalidAndNegativeInput() {
        assertNull(Qty.parse("abc", QtyUnit.G))
        assertNull(Qty.parse("", QtyUnit.G))
        assertNull(Qty.parse("-5", QtyUnit.G))
    }

    @Test fun sameAmountInDifferentUnitsIsIdentical() {
        assertEquals(Qty.parse("1", QtyUnit.KG), Qty.parse("1000", QtyUnit.G))
        assertEquals(Qty.parse("1", QtyUnit.L), Qty.parse("1000", QtyUnit.ML))
    }

    @Test fun additionIsExactWhereFloatingPointWouldDrift() {
        // 0.1 + 0.2 != 0.3 in binary floating point; integer milli units must not drift.
        val sum = Qty.parse("0.1", QtyUnit.KG)!! + Qty.parse("0.2", QtyUnit.KG)!!
        assertEquals(Qty.parse("0.3", QtyUnit.KG), sum)
    }

    @Test fun formatsFriendlyUnits() {
        assertEquals("750 g", Qty.format(Qty.parse("750", QtyUnit.G)!!, UnitFamily.MASS))
        assertEquals("1.5 kg", Qty.format(1_500_000L, UnitFamily.MASS))
        assertEquals("1 kg", Qty.format(1_000_000L, UnitFamily.MASS))
        assertEquals("250 ml", Qty.format(250_000L, UnitFamily.VOLUME))
        assertEquals("2 L", Qty.format(2_000_000L, UnitFamily.VOLUME))
        assertEquals("3 pcs", Qty.format(3_000L, UnitFamily.COUNT))
        assertEquals("0 g", Qty.format(0L, UnitFamily.MASS))
    }

    @Test fun scalesRecipeQuantitiesBetweenServings() {
        assertEquals(750_000L, Qty.scale(500_000L, 4, 6))
        assertEquals(250_000L, Qty.scale(500_000L, 4, 2))
        assertEquals(500_000L, Qty.scale(500_000L, 0, 6)) // invalid base servings leaves it unchanged
    }

    @Test fun quickChoicesCoverPracticalAmounts() {
        val mass = Qty.quickChoices(UnitFamily.MASS).map { it.first }
        assertTrue("250 g" in mass && "500 g" in mass && "750 g" in mass && "1 kg" in mass)
        assertTrue(Qty.quickChoices(UnitFamily.COUNT).any { it.second == 500L }) // half a piece
    }

    @Test fun parsesUnitWords() {
        assertEquals(QtyUnit.KG, QtyUnit.parse("kgs"))
        assertEquals(QtyUnit.G, QtyUnit.parse("gm"))
        assertEquals(QtyUnit.L, QtyUnit.parse("ltr"))
        assertEquals(QtyUnit.PIECE, QtyUnit.parse("pcs"))
        assertNull(QtyUnit.parse("banana"))
    }

    @Test fun moneyUsesWholeCents() {
        assertEquals(1250L, Money.parse("12.5"))
        assertEquals(45000L, Money.parse("450.00"))
        assertNull(Money.parse("-1"))
        assertEquals("12.50", Money.plain(1250L))
    }

    @Test fun pinchIsTwoAndAHalfGramsAndOnlyOfferedWhileCooking() {
        assertEquals(2_500L, Qty.parse("1", QtyUnit.PINCH))
        assertEquals(5_000L, Qty.parse("2", QtyUnit.PINCH))
        assertEquals("1", Qty.plain(Qty.toUnit(2_500L, QtyUnit.PINCH)))
        assertEquals(false, QtyUnit.PINCH in QtyUnit.of(UnitFamily.MASS))
        assertEquals(true, QtyUnit.PINCH in QtyUnit.forCooking(UnitFamily.MASS))
        assertEquals(false, QtyUnit.PINCH in QtyUnit.forCooking(UnitFamily.VOLUME))
        assertEquals("2.5 g", Qty.format(2_500L, UnitFamily.MASS))
        // existing units are unchanged by the new representation
        assertEquals(1_500_000L, Qty.parse("1.5", QtyUnit.KG))
        assertEquals(250_000L, Qty.parse("250", QtyUnit.G))
    }
}
