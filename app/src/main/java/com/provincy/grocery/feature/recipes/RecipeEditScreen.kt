package com.provincy.grocery.feature.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.DropdownField
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.feature.family.CuisineOptions
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.domain.inventory.ItemMatcher
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.data.local.RecipeIngredient
import kotlinx.coroutines.launch

private class IngRow(name: String = "", amount: String = "", unit: QtyUnit = QtyUnit.G, val optional: Boolean = false) {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
    var unit by mutableStateOf(unit)
    var suggesting by mutableStateOf(false)
}

/** Create (recipeId = 0) or edit a user recipe. */
@Composable
fun RecipeEditScreen(container: AppContainer, recipeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(recipeId == 0L) }
    var original by remember { mutableStateOf<Recipe?>(null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var cuisine by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var dietTags by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("4") }
    var prep by remember { mutableStateOf("") }
    var cook by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    val rows = remember { mutableStateListOf<IngRow>() }
    val pantry by container.inventory.observeStock().collectAsStateWithLifecycle(emptyList())
    val pantryItems = remember(pantry) { pantry.map { it.item } }

    LaunchedEffect(recipeId) {
        if (recipeId != 0L) {
            val r = container.recipes.recipeOnce(recipeId) ?: return@LaunchedEffect
            original = r
            name = r.name; description = r.description; cuisine = r.cuisine; tags = r.tags; dietTags = r.dietTags
            servings = r.servings.toString(); prep = r.prepMinutes?.toString() ?: ""; cook = r.cookMinutes?.toString() ?: ""; steps = r.instructions
            rows.clear()
            container.recipes.ingredientsOnce(recipeId).forEach { i ->
                val u = if (i.family == UnitFamily.COUNT) QtyUnit.PIECE else QtyUnit.baseUnit(i.family)
                rows += IngRow(i.name, Qty.plain(Qty.toUnit(i.amountMilli, u)), u, i.optional)
            }
            loaded = true
        } else if (rows.isEmpty()) rows += IngRow()
    }

    KmScaffold(title = stringResource(if (recipeId == 0L) R.string.new_recipe else R.string.edit_recipe), onBack = onBack) { pad ->
        if (!loaded) return@KmScaffold
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.recipe_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) }, modifier = Modifier.fillMaxWidth())
            val none = stringResource(R.string.cuisine_none)
            DropdownField(
                stringResource(R.string.cuisine), cuisine.ifBlank { none },
                listOf(none) + (CuisineOptions + cuisine).filter { it.isNotBlank() }.distinct()
            ) { cuisine = if (it == none) "" else it }
            OutlinedTextField(tags, { tags = it }, label = { Text(stringResource(R.string.tags_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(dietTags, { dietTags = it }, label = { Text(stringResource(R.string.diet_tags_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(servings, { servings = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.servings)) }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
                OutlinedTextField(prep, { prep = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.prep_min)) }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
                OutlinedTextField(cook, { cook = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.cook_min)) }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
            }
            SectionTitle(stringResource(R.string.ingredients))
            Text(stringResource(R.string.recipe_ingredients_hint, servings.ifBlank { "4" }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            rows.forEachIndexed { index, row ->
                val typed = row.name.trim()
                val matches = if (typed.isEmpty()) emptyList() else pantryItems.filter { it.name.contains(typed, true) && !it.name.equals(typed, true) }.take(6)
                val known = typed.isNotEmpty() && ItemMatcher.candidates(typed, pantryItems).isNotEmpty()
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.foundation.layout.Box(Modifier.weight(1.6f)) {
                            OutlinedTextField(
                                row.name, { row.name = it; row.suggesting = true }, label = { Text(stringResource(R.string.ingredient)) },
                                singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            // Pantry items matching what is typed. Tap one to use it; its unit is filled in.
                            androidx.compose.material3.DropdownMenu(
                                expanded = row.suggesting && matches.isNotEmpty(), onDismissRequest = { row.suggesting = false },
                                properties = androidx.compose.ui.window.PopupProperties(focusable = false)
                            ) {
                                matches.forEach { item ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(item.name) },
                                        onClick = {
                                            row.name = item.name
                                            runCatching { QtyUnit.valueOf(item.displayUnit) }.getOrNull()?.let { row.unit = it }
                                            row.suggesting = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(row.amount, { row.amount = it }, label = { Text(stringResource(R.string.amount)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        RecipeUnitPicker(row.unit) { row.unit = it }
                        IconButton(onClick = { rows.removeAt(index) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove)) }
                    }
                    if (typed.isNotEmpty() && !known) {
                        Text(stringResource(R.string.new_pantry_item_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            OutlinedButton(onClick = { rows += IngRow() }) { Text(stringResource(R.string.add_ingredient)) }
            SectionTitle(stringResource(R.string.method))
            OutlinedTextField(steps, { steps = it }, label = { Text(stringResource(R.string.method_hint)) }, minLines = 5, modifier = Modifier.fillMaxWidth())

            Button(
                enabled = name.isNotBlank() && rows.any { it.name.isNotBlank() && Qty.parse(it.amount, it.unit) != null },
                onClick = {
                    scope.launch {
                        val recipe = (original ?: Recipe(name = name)).copy(
                            name = name.trim(), description = description.trim(), cuisine = cuisine.trim(), tags = tags.trim(), dietTags = dietTags.trim(),
                            servings = servings.toIntOrNull()?.coerceAtLeast(1) ?: 4, instructions = steps.trim(),
                            prepMinutes = prep.toIntOrNull(), cookMinutes = cook.toIntOrNull()
                        )
                        val ings = rows.filter { it.name.isNotBlank() }.mapNotNull { r ->
                            Qty.parse(r.amount, r.unit)?.takeIf { it > 0 }?.let { RecipeIngredient(recipeId = 0, name = r.name.trim(), family = r.unit.family, amountMilli = it, optional = r.optional) }
                        }
                        // Ingredients not in the pantry become pantry items with zero stock, so recipes and stock line up.
                        container.inventory.ensurePantryItems(ings.map { it.name to it.family })
                        onSaved(container.recipes.save(recipe, ings))
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            ) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun RecipeUnitPicker(unit: QtyUnit, onSelect: (QtyUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        OutlinedButton(onClick = { open = true }) { Text(unit.label) }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(QtyUnit.G, QtyUnit.KG, QtyUnit.PINCH, QtyUnit.ML, QtyUnit.L, QtyUnit.PIECE).forEach { u ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(u.label) }, onClick = { onSelect(u); open = false })
            }
        }
    }
}
