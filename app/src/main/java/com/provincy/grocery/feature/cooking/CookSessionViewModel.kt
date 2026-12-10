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
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.domain.cooking.CookingDraft
import com.provincy.grocery.domain.cooking.CookingPlanner
import com.provincy.grocery.domain.cooking.DraftLine
import com.provincy.grocery.domain.cooking.LinePreview
import com.provincy.grocery.domain.inventory.ItemMatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One editable ingredient row. For a recipe the amount starts at the recipe quantity for the chosen servings. */
class UiLine(
    val key: Long, val itemId: Long?, val name: String, val family: UnitFamily, unit: QtyUnit,
    /** Recipe quantity for the recipe's base servings (milli). Shown only as a hint. */
    val recipeBaseMilli: Long?
) {
    var amount by mutableStateOf("")
    /** True once the user typed an amount, so a servings change no longer overwrites it. */
    var touched = false
    var skipped by mutableStateOf(false)
    var unit by mutableStateOf(unit)
    fun typeAmount(v: String) { amount = v; touched = true }
    var confirmedExpired by mutableStateOf(false)
    fun requested(): Long? = Qty.parse(amount, unit)
}

class CookSessionViewModel(private val c: AppContainer, private val recipeId: Long) : ViewModel() {
    var recipe by mutableStateOf<Recipe?>(null); private set
    var title by mutableStateOf("")
    var servings by mutableIntStateOf(2); private set
    var reviewing by mutableStateOf(false)
    var ready by mutableStateOf(false); private set
    val lines = mutableStateListOf<UiLine>()
    private var nextKey = 1L

    val stock = c.inventory.observeStock().asState(viewModelScope, emptyList())
    val batches = c.inventory.observeActiveBatches().map { l -> l.groupBy { it.itemId } }.asState(viewModelScope, emptyMap())

    init {
        viewModelScope.launch {
            val items = c.inventory.items()
            val aliases = c.inventory.aliasMap()
            if (recipeId != 0L) {
                val r = c.recipes.recipeOnce(recipeId)
                recipe = r
                if (r != null) {
                    title = r.name; servings = r.servings
                    c.recipes.ingredientsOnce(recipeId).forEach { ing ->
                        val id = ItemMatcher.match(ing.name, items, aliases)
                        val item = id?.let { i -> items.firstOrNull { it.id == i } }?.takeIf { it.family == ing.family }
                        val unit = item?.let { QtyUnit.valueOf(it.displayUnit) } ?: defaultUnit(ing.family)
                        lines += UiLine(nextKey++, item?.id, item?.name ?: ing.name, ing.family, unit, ing.amountMilli)
                    }
                    // Pre-fill from the recipe, and leave out what cannot be used: not in the pantry, or none left.
                    val byItem = c.inventory.observeActiveBatches().first().groupBy { it.itemId }
                    val today = Dates.today()
                    lines.forEach { l ->
                        hint(l)?.let { l.amount = Qty.plain(Qty.toUnit(it, l.unit)) }
                        val available = l.itemId?.let { id -> byItem[id].orEmpty().filter { b -> b.expiryDate == null || b.expiryDate >= today }.sumOf { b -> b.remainingMilli } }
                        l.skipped = available == null || available <= 0L
                    }
                }
            }
            ready = true
        }
    }

    /** Changes servings and refreshes every recipe-filled amount the user has not edited by hand. */
    fun changeServings(n: Int) {
        servings = n.coerceIn(1, 99)
        lines.filter { !it.touched }.forEach { l -> hint(l)?.let { l.amount = Qty.plain(Qty.toUnit(it, l.unit)) } }
    }

    fun hint(line: UiLine): Long? = line.recipeBaseMilli?.let { Qty.scale(it, recipe?.servings ?: 1, servings) }

    fun addPantryItem(item: GroceryItem) {
        lines += UiLine(nextKey++, item.id, item.name, item.family, QtyUnit.valueOf(item.displayUnit), null)
    }

    fun addUntracked(name: String, family: UnitFamily) {
        lines += UiLine(nextKey++, null, name.trim(), family, defaultUnit(family), null)
    }

    fun remove(line: UiLine) { lines.remove(line) }

    private fun defaultUnit(f: UnitFamily) = when (f) { UnitFamily.MASS -> QtyUnit.G; UnitFamily.VOLUME -> QtyUnit.ML; UnitFamily.COUNT -> QtyUnit.PIECE }

    fun canReview(): Boolean {
        val active = lines.filter { !it.skipped }
        return active.isNotEmpty() && active.all { (it.requested() ?: 0L) > 0 }
    }

    private fun draft(accept: Boolean) = CookingDraft(
        title = title.trim(), recipeId = recipe?.id, servings = servings,
        lines = lines.map { DraftLine(it.key, it.itemId, it.name, it.family, if (it.skipped) 0L else it.requested() ?: 0L, it.confirmedExpired, it.skipped) },
        acceptShortage = accept
    )

    fun previews(): List<LinePreview> {
        val today = Dates.today()
        val byItem = batches.value
        return draft(false).lines.filter { !it.skipped }.map { CookingPlanner.preview(it, byItem[it.itemId].orEmpty(), today) }
    }

    fun availableFor(line: UiLine): Long? {
        val id = line.itemId ?: return null
        val today = Dates.today()
        return batches.value[id].orEmpty().filter { b: StockBatch -> b.expiryDate == null || b.expiryDate >= today }.sumOf { it.remainingMilli }
    }

    suspend fun save(acceptShortage: Boolean): Long = c.cooking.save(draft(acceptShortage))
}
