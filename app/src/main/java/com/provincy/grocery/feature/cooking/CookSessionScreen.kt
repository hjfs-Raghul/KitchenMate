package com.provincy.grocery.feature.cooking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.ChipRow
import com.provincy.grocery.core.ui.DropdownField
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.QuickQuantityRow
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.data.repository.ExpiredNotConfirmedException
import com.provincy.grocery.data.repository.InsufficientStockException
import com.provincy.grocery.domain.cooking.LinePreview
import kotlinx.coroutines.launch

/** recipeId = 0 means a custom dish with manually entered ingredients. */
@Composable
fun CookSessionScreen(container: AppContainer, recipeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val vm = rememberVm { CookSessionViewModel(container, recipeId) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val stock by vm.stock.collectAsStateWithLifecycle()
    // Collected so every availability check made from vm.batches.value is current (it was stuck at zero before).
    val liveBatches by vm.batches.collectAsStateWithLifecycle()
    var addDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    BackHandler(enabled = vm.reviewing) { vm.reviewing = false }

    fun save(accept: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            try { onSaved(vm.save(accept)) }
            catch (e: ExpiredNotConfirmedException) { snack.showSnackbar(e.message ?: "Confirm the expired ingredient first") }
            catch (e: InsufficientStockException) { snack.showSnackbar(e.message ?: "Not enough stock") }
            catch (e: Exception) { snack.showSnackbar("Could not save. Nothing was changed.") }
            finally { saving = false }
        }
    }

    KmScaffold(
        title = stringResource(if (vm.reviewing) R.string.review_cooking else if (recipeId == 0L) R.string.custom_dish else R.string.start_cooking),
        onBack = { if (vm.reviewing) vm.reviewing = false else onBack() }, snackbar = snack
    ) { pad ->
        if (!vm.ready) return@KmScaffold
        if (vm.reviewing) ReviewStep(vm, pad, saving, onSave = ::save)
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                if (recipeId == 0L) {
                    OutlinedTextField(vm.title, { vm.title = it }, label = { Text(stringResource(R.string.dish_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.servings), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.changeServings(vm.servings - 1) }) { Text("−") }
                    Text(vm.servings.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                    OutlinedButton(onClick = { vm.changeServings(vm.servings + 1) }) { Text("+") }
                }
                Text(stringResource(R.string.choose_quantities_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                SectionTitle(stringResource(R.string.ingredients))
            }
            items(vm.lines, key = { it.key }) { line -> LineEditor(vm, line); Hairline() }
            item {
                OutlinedButton(onClick = { addDialog = true }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.add_ingredient)) }
                Button(enabled = vm.canReview(), onClick = { vm.reviewing = true }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp)) { Text(stringResource(R.string.review_cooking)) }
            }
        }
    }

    if (addDialog) AddIngredientDialog(
        pantry = stock.map { it.item }, onDismiss = { addDialog = false },
        onPantry = { vm.addPantryItem(it); addDialog = false },
        onUntracked = { n, f -> vm.addUntracked(n, f); addDialog = false }
    )
}

@Composable
private fun LineEditor(vm: CookSessionViewModel, line: UiLine) {
    val colors = LocalStatusColors.current
    val hint = vm.hint(line)
    val unavailable = vm.unavailable(line)
    val usable = vm.usableFor(line)
    val expiredOnly = !unavailable && !line.untracked && vm.availableFor(line) == 0L
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.name, style = MaterialTheme.typography.titleSmall)
                when {
                    unavailable -> {
                        Text(
                            stringResource(if (line.itemId == null) R.string.not_in_pantry_red else R.string.out_of_stock_red),
                            style = MaterialTheme.typography.bodySmall, color = colors.out
                        )
                        hint?.let { Text(stringResource(R.string.recipe_amount, Qty.format(it, line.family)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    line.skipped && line.recipeNote != null -> Text(stringResource(R.string.recipe_needs_note, line.recipeNote!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    line.skipped -> Text(stringResource(R.string.skipped_section), style = MaterialTheme.typography.bodySmall, color = colors.soon)
                    else -> {
                        val info = buildList {
                            hint?.let { add(stringResource(R.string.recipe_amount, Qty.format(it, line.family))) }
                            if (!line.untracked) add(stringResource(R.string.in_stock, Qty.format(usable, line.family)))
                        }.joinToString(" · ")
                        line.recipeNote?.let { Text(stringResource(R.string.recipe_needs_note, it), style = MaterialTheme.typography.bodySmall, color = colors.soon) }
                        if (line.untracked) Text(stringResource(R.string.untracked_note), style = MaterialTheme.typography.bodySmall, color = colors.soon)
                        if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (expiredOnly) Text(stringResource(R.string.uses_expired_note), style = MaterialTheme.typography.bodySmall, color = colors.expired)
                    }
                }
            }
            when {
                unavailable -> Unit
                line.skipped -> TextButton(onClick = { vm.include(line) }) { Text(stringResource(R.string.include)) }
                else -> TextButton(onClick = { line.skipped = true }) { Text(stringResource(R.string.skip)) }
            }
            IconButton(onClick = { vm.remove(line) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove)) }
        }
        if (line.choices.size > 1) {
            val current = line.choices.firstOrNull { it.id == line.itemId }?.name ?: line.name
            DropdownField(stringResource(R.string.using_item), current, line.choices.map { it.name }, Modifier.padding(top = 4.dp)) { picked ->
                line.choices.firstOrNull { it.name == picked }?.let { vm.choose(line, it) }
            }
        }
        if (unavailable) {
            if (line.onShoppingList) Text(stringResource(R.string.on_shopping_list), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            else OutlinedButton(onClick = { vm.addToShoppingList(line) }, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.add_to_shopping_list)) }
        } else if (!line.skipped) {
            AmountField(stringResource(R.string.amount_used), line.amount, { line.typeAmount(it) }, line.family, line.unit, cooking = true) { u ->
                Qty.parse(line.amount, line.unit)?.let { line.amount = Qty.plain(Qty.toUnit(it, u)) }
                line.unit = u
            }
            if (vm.short(line)) {
                val need = line.requested() ?: 0L
                Text(stringResource(R.string.only_x_in_stock, Qty.format(usable, line.family), Qty.format(need, line.family)), style = MaterialTheme.typography.bodySmall, color = colors.out, modifier = Modifier.padding(top = 4.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                if (hint != null) FilterChip(selected = line.mode == AmountMode.RECIPE, onClick = { vm.useRecipe(line) }, label = { Text(stringResource(R.string.use_recipe_chip)) })
                if (line.family == com.provincy.grocery.core.common.UnitFamily.MASS) FilterChip(selected = false, onClick = { vm.usePinch(line) }, label = { Text(stringResource(R.string.a_pinch)) })
                if (!line.untracked && usable > 0L) FilterChip(selected = line.mode == AmountMode.AVAILABLE, onClick = { vm.useAvailable(line) }, label = { Text(stringResource(R.string.use_available_chip)) })
            }
            QuickQuantityRow(line.family) { m -> line.typeAmount(Qty.plain(Qty.toUnit(m, line.unit))) }
        }
    }
}

@Composable
private fun ReviewStep(vm: CookSessionViewModel, pad: PaddingValues, saving: Boolean, onSave: (Boolean) -> Unit) {
    val colors = LocalStatusColors.current
    // Reading vm.batches here makes the preview refresh if stock changes underneath.
    val allBatches by vm.batches.collectAsStateWithLifecycle()
    val previews: List<LinePreview> = remember(allBatches, vm.lines.map { it.confirmedExpired }, vm.lines.map { it.amount }) { vm.previews() }
    val pendingExpired = previews.filter { it.needsExpiredConfirmation }
    val shortages = previews.filter { it.shortageMilli > 0 }

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            Text(vm.title.ifBlank { stringResource(R.string.custom_dish) } + " · " + stringResource(R.string.n_servings, vm.servings), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.will_be_deducted), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        items(previews, key = { it.line.key }) { p ->
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Row {
                    Text(p.line.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        if (p.untracked) Qty.format(p.line.requestedMilli, p.line.family) else Qty.format(p.deductMilli, p.line.family),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                when {
                    p.untracked -> Text(stringResource(R.string.not_tracked_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    p.needsExpiredConfirmation -> {
                        Text(stringResource(R.string.only_expired_available, Qty.format(p.expiredMilli, p.line.family)), style = MaterialTheme.typography.bodySmall, color = colors.expired)
                        val line = vm.lines.first { it.key == p.line.key }
                        OutlinedButton(onClick = { line.confirmedExpired = true }) { Text(stringResource(R.string.use_expired_anyway)) }
                    }
                    p.shortageMilli > 0 -> Text(stringResource(R.string.short_by, Qty.format(p.shortageMilli, p.line.family), Qty.format(p.line.requestedMilli, p.line.family)), style = MaterialTheme.typography.bodySmall, color = colors.out)
                    p.line.confirmedExpired -> Text(stringResource(R.string.uses_expired_confirmed), style = MaterialTheme.typography.bodySmall, color = colors.expired)
                }
            }
            Hairline()
        }
        val skippedLines = vm.lines.filter { !vm.active(it) }
        if (skippedLines.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.skipped_section))
            Text(skippedLines.joinToString { it.name }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.skipped_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        if (vm.recipe == null && vm.title.isNotBlank()) item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Checkbox(checked = vm.saveAsRecipe, onCheckedChange = { vm.saveAsRecipe = it })
                Text(stringResource(R.string.save_as_recipe), style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            if (pendingExpired.isNotEmpty()) {
                Text(stringResource(R.string.resolve_expired_first), style = MaterialTheme.typography.bodyMedium, color = colors.expired, modifier = Modifier.padding(top = 12.dp))
            }
            if (shortages.isNotEmpty() && pendingExpired.isEmpty()) {
                Text(stringResource(R.string.shortage_explainer), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shortages.isEmpty()) {
                    Button(enabled = pendingExpired.isEmpty() && !saving, onClick = { onSave(false) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.confirm_and_save)) }
                } else {
                    Button(enabled = pendingExpired.isEmpty() && !saving, onClick = { onSave(true) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.record_with_available)) }
                    OutlinedButton(onClick = { vm.reviewing = false }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.go_back_edit)) }
                }
            }
        }
    }
}

@Composable
private fun AddIngredientDialog(
    pantry: List<com.provincy.grocery.data.local.GroceryItem>, onDismiss: () -> Unit,
    onPantry: (com.provincy.grocery.data.local.GroceryItem) -> Unit, onUntracked: (String, UnitFamily) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var family by remember { mutableStateOf(UnitFamily.MASS) }
    val matches = if (text.isBlank()) pantry.take(6) else pantry.filter { it.name.contains(text.trim(), true) }.take(6)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.add_ingredient)) },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.ingredient)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                matches.forEach { m -> TextButton(onClick = { onPantry(m) }) { Text(m.name) } }
                if (text.isNotBlank()) {
                    Text(stringResource(R.string.not_in_pantry_add), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    ChipRow(UnitFamily.entries.toList(), family, { it.label }) { family = it }
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onUntracked(text, family) }) { Text(stringResource(R.string.add_untracked)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
