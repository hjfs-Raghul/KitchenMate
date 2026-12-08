package com.provincy.grocery.domain.shopping

import com.provincy.grocery.core.common.Money
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.domain.inventory.CommonItems
import com.provincy.grocery.domain.inventory.ItemMatcher
import java.time.LocalDate

data class ParsedRow(
    val rawText: String,
    val name: String,
    val qtyMilli: Long,
    val unit: QtyUnit,
    val family: UnitFamily,
    val priceCents: Long?,
    val matchedItemId: Long?,
    /** True when the name was not matched or the quantity/unit had to be guessed. The UI highlights these rows. */
    val uncertain: Boolean
)

data class ParsedReceipt(val shopName: String?, val dateEpochDay: Long?, val rows: List<ParsedRow>)

/**
 * Offline parser for printed English receipts. It is intentionally conservative:
 * anything it cannot match confidently is flagged for the user to review.
 * Handwritten and non-Latin (for example Tamil) receipts are not supported.
 */
object ReceiptParser {
    private val skipWords = listOf(
        "total", "subtotal", "sub total", "gst", "cgst", "sgst", "igst", "vat", "tax", "cash", "change", "thank", "thanks", "visit again",
        "invoice", "bill no", "bill", "receipt", "phone", "ph", "tel", "mob", "mobile", "address", "customer", "savings", "discount",
        "round off", "roundoff", "balance", "tendered", "card", "upi", "paid", "amount", "mrp", "qty", "items", "description", "gstin", "cashier", "date", "time"
    )
    private val skipRegex = Regex("\\b(?:" + skipWords.joinToString("|") { Regex.escape(it) } + ")\\b", RegexOption.IGNORE_CASE)
    private fun isNoise(line: String) = skipRegex.containsMatchIn(line)
    private val priceAtEnd = Regex("""(\d{1,6}[.,]\d{2})\s*[A-Za-z]?\s*$""")
    private val qtyUnit = Regex("""(\d+(?:[.,]\d+)?)\s*(kgs?|kilo|gms?|grams?|g|ml|ltrs?|litres?|liters?|l|pcs?|pieces?|nos|packets?|pkts?|packs?)\b""", RegexOption.IGNORE_CASE)
    private val leadingQty = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*[xX*]\s*""")
    private val dateNumeric = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")
    private val dateIso = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val dateMonthName = Regex("""\b(\d{1,2})[ \-]([A-Za-z]{3})[a-z]*[ \-,]*(\d{2,4})\b""")
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    fun parse(text: String, pantry: List<GroceryItem>, aliases: Map<String, Long> = emptyMap(), today: LocalDate = LocalDate.now()): ParsedReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val shop = lines.take(4).firstOrNull { l -> l.count { it.isLetter() } >= 4 && l.none { it.isDigit() } && !isNoise(l) }
        val date = lines.firstNotNullOfOrNull { parseDate(it, today) }
        val rows = lines.mapNotNull { parseLine(it, pantry, aliases) }
        return ParsedReceipt(shop, date, rows)
    }

    fun parseDate(line: String, today: LocalDate = LocalDate.now()): Long? {
        fun build(d: Int, m: Int, y: Int): Long? {
            val year = if (y < 100) 2000 + y else y
            return runCatching { LocalDate.of(year, m, d) }.getOrNull()?.takeIf { !it.isAfter(today.plusDays(1)) && it.year >= 2000 }?.toEpochDay()
        }
        dateIso.find(line)?.let { m -> build(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { return it } }
        dateNumeric.find(line)?.let { m -> build(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it } }
        dateMonthName.find(line)?.let { m ->
            val mi = months.indexOf(m.groupValues[2].lowercase()) + 1
            if (mi > 0) build(m.groupValues[1].toInt(), mi, m.groupValues[3].toInt())?.let { return it }
        }
        return null
    }

    fun parseLine(line: String, pantry: List<GroceryItem>, aliases: Map<String, Long>): ParsedRow? {
        if (isNoise(line)) return null
        if (line.count { it.isLetter() } < 3) return null

        var rest = line
        val price = priceAtEnd.find(rest)?.let { Money.parse(it.groupValues[1]) }
        if (price != null) rest = rest.replace(priceAtEnd, "").trim()

        var qtyMilli: Long? = null
        var unit: QtyUnit? = null
        qtyUnit.find(rest)?.let { m ->
            val u = QtyUnit.parse(m.groupValues[2])
            if (u != null) {
                qtyMilli = Qty.parse(m.groupValues[1], u); unit = u
                rest = rest.replace(m.value, " ")
            }
        }
        if (qtyMilli == null) {
            leadingQty.find(rest)?.let { m ->
                qtyMilli = Qty.parse(m.groupValues[1], QtyUnit.PIECE); unit = QtyUnit.PIECE
                rest = rest.removeRange(m.range)
            }
        }
        val name = rest.replace(Regex("""[^A-Za-z ]"""), " ").replace(Regex("\\s+"), " ").trim()
        if (name.length < 3) return null
        // Lines with neither a price nor a quantity are most likely headings or noise.
        if (price == null && qtyMilli == null) return null

        val matched = ItemMatcher.match(name, pantry, aliases)
        val common = CommonItems.find(name)
        val matchedItem = matched?.let { id -> pantry.firstOrNull { it.id == id } }
        val family = matchedItem?.family ?: common?.family ?: unit?.family ?: UnitFamily.COUNT
        val finalUnit = unit?.takeIf { it.family == family } ?: QtyUnit.baseUnit(family).let { if (family == UnitFamily.MASS) QtyUnit.KG else if (family == UnitFamily.VOLUME) QtyUnit.L else it }
        val quantityGuessed = qtyMilli == null || unit?.family != family
        val finalQty = if (quantityGuessed) Qty.toMilli(1.0, if (family == UnitFamily.COUNT) QtyUnit.PIECE else finalUnit) else qtyMilli!!
        val canonical = common?.name ?: matchedItem?.name ?: name.split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
        return ParsedRow(
            rawText = line, name = matchedItem?.name ?: canonical, qtyMilli = finalQty, unit = finalUnit, family = family,
            priceCents = price, matchedItemId = matched, uncertain = (matched == null && common == null) || quantityGuessed
        )
    }
}
