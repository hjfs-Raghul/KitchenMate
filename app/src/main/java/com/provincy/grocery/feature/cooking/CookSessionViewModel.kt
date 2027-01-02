package com.provincy.grocery.feature.cooking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.data.local.ShoppingListItem
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.domain.cooking.CookingDraft
import com.provincy.grocery.domain.cooking.CookingPlanner
import com.provincy.grocery.domain.cooking.DraftLine
import com.provincy.grocery.domain.cooking.LinePreview
import com.provincy.grocery.domain.inventory.ItemMatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class AmountMode { NONE, RECIPE, AVAILABLE }

/** One editable ingredient row. For a recipe the amount starts at the recipe quantity for the chosen servings. */
class UiLine(
    val key: Long, itemId: Long?, name: String, val family: UnitFamily, unit: QtyUnit,
    /** Recipe quantity for the recipe's base servings (milli). Shown only as a hint. */
    val recipeBaseMilli: Long?,
    /** What the recipe calls it, used to remember the user's choice of pantry item. */
    val sourceName: String = name,
    /** Typed in by hand as an item outside the pantry: nothing is deducted and no stock is needed. */
    val untracked: Boolean = false
) {
    var itemId by mutableStateOf(itemId)
    var name by mutableStateOf(name)
    var amount by mutableStateOf("")
    /** True once the user typed an amount, so a servings change no longer overwrites it. */
    var touched = false
    var skipped by mutableStateOf(false)
    var unit by mutableStateOf(unit)
    var confirmedExpired by mutableStateOf(false)
    /** Same-product duplicates in the pantry whose stock is pooled with the main item. */
    var alsoItemIds by mutableStateOf<List<Long>>(emptyList())
    /** Pantry items the user may pick from when the match is not certain. */
    var choices by mutableStateOf<List<GroceryItem>>(emptyList())
    var onShoppingList by mutableStateOf(false)
    /** The recipe's own quantity when it cannot be converted to the pantry item's unit (for example "4 pcs" against kg). */
    var recipeNote by mutableStateOf<String?>(null)
    /** Which quick choice the amount currently equals. Typing or tapping a quantity clears it. */
    var mode by mutableStateOf(AmountMode.NONE)
    fun typeAmount(v: String) { amount = v; touched = true; mode = AmountMode.NONE }
    fun requested(): Long? = Qty.parse(amount, unit)
}

class CookSessionViewModel(private val c: AppContainer, private val recipeId: Long) : ViewModel() {
    var recipe by mutableStateOf<Recipe?>(null); private set
    var title by mutableStateOf("")
    var servings by mutableIntStateOf(2); private set
    var reviewing by mutableStateOf(false)
    var ready by mutableStateOf(false); private set
    var saveAsRecipe by mutableStateOf(recipeId == 0L)
    val lines = mutableStateListOf<UiLine>()
    private var nextKey = 1L
    private var allItems: List<GroceryItem> = emptyList()

    val stock = c.inventory.observeStock().asState(viewModelScope, emptyList())
    /** Active batches by item. The screen must collect this so every availability read below stays live. */
    val batches = c.inventory.observeActiveBatches().map { l -> l.groupBy { it.itemId } }.asState(viewModelScope, emptyMap())

    init {
        viewModelScope.launch {
            allItems = c.inventory.items()
            val aliases = c.inventory.aliasMap()
            if (recipeId != 0L) {
                val r = c.recipes.recipeOnce(recipeId)
                recipe = r
                if (r != null) {
                    title = r.name; servings = r.servings
                    c.recipes.ingredientsOnce(recipeId).forEach { ing ->
                        val all = ItemMatcher.candidates(ing.name, allItems, aliases)
                            .mapNotNull { cd -> allItems.firstOrNull { it.id == cd.itemId }?.let { cd to it } }
                        // Prefer pantry items measured the same way as the recipe. If the only match is measured differently
                        // (recipe says 4 pcs of Green Chilly, the pantry holds it in kg), still use it: the amount is typed in
                        // the pantry's unit, because a count cannot be converted to a weight.
                        val sameWay = all.filter { it.second.family == ing.family }
                        val cands = sameWay.ifEmpty { all.filter { it.second.family == all.firstOrNull()?.second?.family } }
                        val crossFamily = sameWay.isEmpty() && cands.isNotEmpty()
                        val fam = if (crossFamily) cands.first().second.family else ing.family
                        val line = UiLine(
                            nextKey++, null, ing.name, fam, defaultUnit(fam), if (crossFamily) null else ing.amountMilli
                        )
                        if (crossFamily) line.recipeNote = Qty.format(ing.amountMilli, ing.family)
                        if (cands.isNotEmpty()) {
                            val (best, item) = cands.first()
                            bind(line, item)
                            // Others are fine to ignore only when they are the same product (pooled); otherwise let the user choose.
                            val others = cands.drop(1).map { it.second }
                            val different = others.filter { !ItemMatcher.sameProduct(it.name, item.name) }
                            if (best.score < ItemMatcher.CONFIDENT || different.isNotEmpty()) line.choices = (listOf(item) + different).distinctBy { it.id }
                        }
                        lines += line
                    }
                    // Pre-fill from the recipe; leave out what cannot be used (not in pantry, or only expired stock).
                    val byItem = c.inventory.observeActiveBatches().first().groupBy { it.itemId }
                    val today = Dates.today()
                    lines.forEach { l ->
                        hint(l)?.let { l.amount = Qty.plain(Qty.toUnit(it, l.unit)); l.mode = AmountMode.RECIPE }
                        l.skipped = fresh(l, byItem, today) <= 0L
                    }
                }
            }
            ready = true
        }
    }

    /** Links the line to a pantry item and pools same-product duplicates of it. */
    private fun bind(line: UiLine, item: GroceryItem) {
        line.itemId = item.id
        line.name = item.name
        line.unit = QtyUnit.valueOf(item.displayUnit)
        line.alsoItemIds = allItems.filter { it.id != item.id && it.family == item.family && ItemMatcher.sameProduct(it.name, item.name) }.map { it.id }
        line.confirmedExpired = false
        if (!line.touched) hint(line)?.let { line.amount = Qty.plain(Qty.toUnit(it, line.unit)); line.mode = AmountMode.RECIPE }
    }

    /** The user chose a different pantry item for this ingredient; remember the choice for next time. */
    fun choose(line: UiLine, item: GroceryItem) {
        bind(line, item)
        line.skipped = fresh(line) <= 0L
        viewModelScope.launch { c.inventory.learnAlias(line.sourceName, item.id) }
    }

    /** Changes servings and refreshes every recipe-filled amount the user has not edited by hand. */
    fun changeServings(n: Int) {
        servings = n.coerceIn(1, 99)
        lines.filter { !it.touched }.forEach { l -> hint(l)?.let { l.amount = Qty.plain(Qty.toUnit(it, l.unit)); l.mode = AmountMode.RECIPE } }
    }

    fun hint(line: UiLine): Long? = line.recipeBaseMilli?.let { Qty.scale(it, recipe?.servings ?: 1, servings) }

    fun addPantryItem(item: GroceryItem) {
        val l = UiLine(nextKey++, item.id, item.name, item.family, QtyUnit.valueOf(item.displayUnit), null)
        bind(l, item)
        lines += l
    }

    fun addUntracked(name: String, family: UnitFamily) {
        lines += UiLine(nextKey++, null, name.trim(), family, defaultUnit(family), null, untracked = true)
    }

    fun remove(line: UiLine) { lines.remove(line) }

    private fun defaultUnit(f: UnitFamily) = when (f) { UnitFamily.MASS -> QtyUnit.G; UnitFamily.VOLUME -> QtyUnit.ML; UnitFamily.COUNT -> QtyUnit.PIECE }

    private fun poolOf(line: UiLine, byItem: Map<Long, List<StockBatch>> = batches.value): List<StockBatch> {
        val id = line.itemId ?: return emptyList()
        return (listOf(id) + line.alsoItemIds).distinct().flatMap { byItem[it].orEmpty() }
    }

    private fun fresh(line: UiLine, byItem: Map<Long, List<StockBatch>> = batches.value, today: Long = Dates.today()): Long =
        poolOf(line, byItem).filter { it.expiryDate == null || it.expiryDate >= today }.sumOf { it.remainingMilli }

    /** Stock in expired batches (still physically there, but not used unless the user agrees). */
    fun expiredOf(line: UiLine): Long {
        val today = Dates.today()
        return poolOf(line).filter { it.expiryDate != null && it.expiryDate < today }.sumOf { it.remainingMilli }
    }

    /** Pooled stock the line may use right now: fresh stock, plus expired stock once the user agreed to use it. */
    fun usableFor(line: UiLine): Long = fresh(line) + if (line.confirmedExpired) expiredOf(line) else 0L

    /** Null for lines typed in by hand (not tracked). */
    fun availableFor(line: UiLine): Long? = if (line.untracked) null else if (line.itemId == null) 0L else fresh(line)

    /** Nothing at all to cook with: not in the pantry, or the pantry has none left (fresh or expired). */
    fun unavailable(line: UiLine): Boolean = !line.untracked && (line.itemId == null || fresh(line) + expiredOf(line) <= 0L)

    /** Included lines that actually take part in this session. */
    fun active(line: UiLine): Boolean = !line.skipped && !unavailable(line)

    /** Not enough usable stock for the requested amount. */
    fun short(line: UiLine): Boolean = active(line) && !line.untracked && (line.requested() ?: 0L) > usableFor(line)

    /** "Use available" chip: the amount becomes whatever can be used now. */
    fun useAvailable(line: UiLine) {
        line.amount = Qty.plain(Qty.toUnit(usableFor(line), line.unit)); line.touched = true; line.mode = AmountMode.AVAILABLE
    }

    /** "A pinch" chip: one pinch (2.5 g) of a powder or masala. Tap again to add another pinch. */
    fun usePinch(line: UiLine) {
        val pinches = if (line.unit == QtyUnit.PINCH) (line.amount.replace(',', '.').toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) + java.math.BigDecimal.ONE else java.math.BigDecimal.ONE
        line.unit = QtyUnit.PINCH
        line.typeAmount(Qty.plain(pinches))
    }

    /** "Use recipe" chip: back to the recipe quantity for the chosen servings. */
    fun useRecipe(line: UiLine) {
        hint(line)?.let { line.amount = Qty.plain(Qty.toUnit(it, line.unit)) }; line.touched = false; line.mode = AmountMode.RECIPE
    }

    /** Including an expired-only line means agreeing to use expired stock. */
    fun include(line: UiLine) {
        line.skipped = false
        if (fresh(line) <= 0L && expiredOf(line) > 0L) line.confirmedExpired = true
    }

    fun addToShoppingList(line: UiLine) {
        if (line.onShoppingList) return
        line.onShoppingList = true
        val qty = hint(line) ?: line.requested() ?: 0L
        viewModelScope.launch {
            c.shopping.add(ShoppingListItem(itemId = line.itemId, name = line.name, family = line.family, qtyMilli = qty))
        }
    }

    fun canReview(): Boolean {
        val act = lines.filter { active(it) }
        return act.isNotEmpty() && act.all { (it.requested() ?: 0L) > 0 && !short(it) }
    }

    private fun draft(accept: Boolean) = CookingDraft(
        title = title.trim(), recipeId = recipe?.id, servings = servings,
        lines = lines.map {
            val on = active(it)
            DraftLine(it.key, it.itemId, it.name, it.family, if (on) it.requested() ?: 0L else 0L, it.confirmedExpired, !on, it.alsoItemIds)
        },
        acceptShortage = accept
    )

    fun previews(): List<LinePreview> {
        val today = Dates.today()
        val byItem = batches.value
        return draft(false).lines.filter { !it.skipped }.map { d ->
            val pooled = (listOfNotNull(d.itemId) + d.alsoItemIds).distinct().flatMap { byItem[it].orEmpty() }
            CookingPlanner.preview(d, pooled, today)
        }
    }

    /** Saves the session; when ticked, also keeps the dish as a recipe so it can be cooked again. */
    suspend fun save(acceptShortage: Boolean): Long {
        val id = c.cooking.save(draft(acceptShortage))
        if (saveAsRecipe && recipeId == 0L && title.isNotBlank()) {
            val ings = lines.filter { active(it) && (it.requested() ?: 0L) > 0 }.map { RecipeIngredient(recipeId = 0, name = it.name, family = it.family, amountMilli = it.requested() ?: 0L) }
            runCatching { c.recipes.saveFromCooking(title, servings, ings) }
        }
        return id
    }
}
