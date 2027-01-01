package com.provincy.grocery.core.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class UnitFamily(val label: String) {
    MASS("Weight"), VOLUME("Volume"), COUNT("Count")
}

/**
 * Display/entry units. Internally every quantity is a Long in "milli base units":
 * 1 g = 1000, 1 kg = 1_000_000, 1 ml = 1000, 1 L = 1_000_000, 1 piece = 1000.
 * Integer arithmetic avoids floating-point drift in stock calculations.
 */
enum class QtyUnit(val label: String, val family: UnitFamily, val milliPerUnit: Long) {
    G("g", UnitFamily.MASS, 1_000),
    KG("kg", UnitFamily.MASS, 1_000_000),
    ML("ml", UnitFamily.VOLUME, 1_000),
    L("L", UnitFamily.VOLUME, 1_000_000),
    PIECE("pcs", UnitFamily.COUNT, 1_000),
    PACK("pack", UnitFamily.COUNT, 1_000),
    /** A cooking measure for powders and masalas: one pinch is 2.5 g. Offered only while cooking, never for stock. */
    PINCH("pinch", UnitFamily.MASS, 2_500);

    companion object {
        /** Units offered for stock, purchases and display (no pinch). */
        fun of(family: UnitFamily): List<QtyUnit> = entries.filter { it.family == family && it != PINCH }
        /** Units offered while cooking: the stock units plus pinch for weights. */
        fun forCooking(family: UnitFamily): List<QtyUnit> = if (family == UnitFamily.MASS) of(family) + PINCH else of(family)
        fun baseUnit(family: UnitFamily): QtyUnit = when (family) {
            UnitFamily.MASS -> G
            UnitFamily.VOLUME -> ML
            UnitFamily.COUNT -> PIECE
        }

        fun parse(text: String): QtyUnit? = when (text.trim().lowercase().trimEnd('.', 's')) {
            "g", "gm", "gram", "grm" -> G
            "kg", "kgs", "kilo", "kilogram" -> KG
            "ml", "millilitre", "milliliter" -> ML
            "l", "lt", "ltr", "litre", "liter" -> L
            "pc", "pcs", "piece", "no", "nos", "unit", "x" -> PIECE
            "pack", "packet", "pkt" -> PACK
            else -> null
        }
    }
}

object Qty {
    const val SCALE = 1000L

    fun toMilli(amount: BigDecimal, unit: QtyUnit): Long =
        amount.multiply(BigDecimal(unit.milliPerUnit)).setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun toMilli(amount: Double, unit: QtyUnit): Long = toMilli(BigDecimal(amount.toString()), unit)

    /** Parses user text such as "1.5" or "2,5"; returns null for invalid or negative input. */
    fun parse(text: String, unit: QtyUnit): Long? {
        val v = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        if (v.signum() < 0) return null
        return runCatching { toMilli(v, unit) }.getOrNull()
    }

    fun toUnit(milli: Long, unit: QtyUnit): BigDecimal =
        BigDecimal(milli).divide(BigDecimal(unit.milliPerUnit), 3, RoundingMode.HALF_UP)

    fun plain(value: BigDecimal): String =
        if (value.signum() == 0) "0" else value.stripTrailingZeros().toPlainString()

    /** Friendly text for a stored quantity, e.g. "750 g", "1.5 kg", "3 pcs". */
    fun format(milli: Long, family: UnitFamily, preferred: QtyUnit? = null): String {
        val negative = milli < 0
        val abs = kotlin.math.abs(milli)
        val unit = when (family) {
            UnitFamily.MASS -> if (abs >= 1_000_000L) QtyUnit.KG else QtyUnit.G
            UnitFamily.VOLUME -> if (abs >= 1_000_000L) QtyUnit.L else QtyUnit.ML
            UnitFamily.COUNT -> if (preferred == QtyUnit.PACK) QtyUnit.PACK else QtyUnit.PIECE
        }
        val text = plain(toUnit(abs, unit).setScale(2, RoundingMode.HALF_UP))
        return (if (negative) "-" else "") + "$text ${unit.label}"
    }

    /** Practical one-tap quantities for the cooking and stock pickers. */
    fun quickChoices(family: UnitFamily): List<Pair<String, Long>> = when (family) {
        UnitFamily.MASS -> listOf(
            "50 g" to toMilli(50.0, QtyUnit.G), "100 g" to toMilli(100.0, QtyUnit.G),
            "250 g" to toMilli(250.0, QtyUnit.G), "500 g" to toMilli(500.0, QtyUnit.G),
            "750 g" to toMilli(750.0, QtyUnit.G), "1 kg" to toMilli(1.0, QtyUnit.KG)
        )
        UnitFamily.VOLUME -> listOf(
            "50 ml" to toMilli(50.0, QtyUnit.ML), "100 ml" to toMilli(100.0, QtyUnit.ML),
            "250 ml" to toMilli(250.0, QtyUnit.ML), "500 ml" to toMilli(500.0, QtyUnit.ML),
            "1 L" to toMilli(1.0, QtyUnit.L)
        )
        UnitFamily.COUNT -> listOf(
            "½ pc" to toMilli(0.5, QtyUnit.PIECE), "1 pc" to toMilli(1.0, QtyUnit.PIECE),
            "2 pcs" to toMilli(2.0, QtyUnit.PIECE), "3 pcs" to toMilli(3.0, QtyUnit.PIECE),
            "5 pcs" to toMilli(5.0, QtyUnit.PIECE)
        )
    }

    /** Scale a recipe quantity from [fromServings] to [toServings] using integer math. */
    fun scale(milli: Long, fromServings: Int, toServings: Int): Long {
        if (fromServings <= 0) return milli
        return BigDecimal(milli).multiply(BigDecimal(toServings))
            .divide(BigDecimal(fromServings), 0, RoundingMode.HALF_UP).toLong()
    }
}

object Money {
    fun format(cents: Long?): String {
        if (cents == null) return "–"
        return NumberFormat.getCurrencyInstance().format(BigDecimal(cents).movePointLeft(2))
    }

    fun parse(text: String): Long? {
        val v = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        if (v.signum() < 0) return null
        return v.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun plain(cents: Long?): String =
        cents?.let { plain(BigDecimal(it).movePointLeft(2).setScale(2)) } ?: ""

    private fun plain(v: BigDecimal) = v.toPlainString()
}

object Dates {
    private val display = DateTimeFormatter.ofPattern("d MMM yyyy")

    fun today(): Long = LocalDate.now().toEpochDay()
    fun format(epochDay: Long?): String = epochDay?.let { LocalDate.ofEpochDay(it).format(display) } ?: "–"
    fun formatMillis(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(display)
    fun formatTime(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))
    fun startOfTodayMillis(): Long =
        LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
}

fun String.csvList(): List<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }
fun List<String>.toCsv(): String = joinToString(",")
