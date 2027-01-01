package com.provincy.grocery.feature.shopping

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.ChipRow
import com.provincy.grocery.core.ui.EmptyState
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.StatusLabel
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.ShoppingListItem
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.PurchaseRow
import com.provincy.grocery.data.repository.SuggestedItem
import com.provincy.grocery.domain.inventory.ItemMatcher
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ShoppingViewModel(private val c: AppContainer) : ViewModel() {
    val list = c.shopping.list.asState(viewModelScope, emptyList())
    val stock = c.inventory.observeStock().asState(viewModelScope, emptyList())
    val suggestions = combine(c.inventory.observeStock(), c.shopping.list) { s, l -> c.shopping.suggestions(s, l) }
        .asState(viewModelScope, emptyList())

    fun addSuggestion(s: SuggestedItem) = viewModelScope.launch {
        c.shopping.add(ShoppingListItem(itemId = s.stock.item.id, name = s.stock.item.name, family = s.stock.item.family, qtyMilli = s.suggestedMilli))
    }

    fun addManual(name: String, itemId: Long?, family: UnitFamily, qtyMilli: Long) = viewModelScope.launch {
        c.shopping.add(ShoppingListItem(itemId = itemId, name = name.trim(), family = family, qtyMilli = qtyMilli))
    }

    fun setQty(i: ShoppingListItem, qtyMilli: Long) = viewModelScope.launch { c.shopping.update(i.copy(qtyMilli = qtyMilli)) }
    fun remove(i: ShoppingListItem) = viewModelScope.launch { c.shopping.remove(i.id) }

    /** Builds a purchase draft pre-filled with the list; rows that were not bought can be removed in the review. */
    fun startPurchase() {
        val items = stock.value.associateBy { it.item.id }
        val rows = list.value.mapIndexed { n, li ->
            val unit = li.itemId?.let { items[it]?.item?.displayUnit }?.let { QtyUnit.valueOf(it) } ?: defaultUnit(li.family)
            PurchaseRow(key = n + 1L, listItemId = li.id, itemId = li.itemId, name = li.name, family = li.family, unit = unit, qtyMilli = li.qtyMilli)
        }
        c.pendingPurchase.value = PurchaseDraft("", Dates.today(), StockSource.MANUAL, rows)
    }
}

fun defaultUnit(f: UnitFamily) = when (f) { UnitFamily.MASS -> QtyUnit.KG; UnitFamily.VOLUME -> QtyUnit.L; UnitFamily.COUNT -> QtyUnit.PIECE }

@Composable
fun ShoppingScreen(container: AppContainer, onReview: () -> Unit, onScan: () -> Unit, onHistory: () -> Unit) {
    val vm = rememberVm { ShoppingViewModel(container) }
    val list by vm.list.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val stock by vm.stock.collectAsStateWithLifecycle()
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ShoppingListItem?>(null) }

    KmScaffold(
        title = stringResource(R.string.tab_shopping),
        actions = { TextButton(onClick = onHistory) { Text(stringResource(R.string.history)) } },
        floating = { FloatingActionButton(onClick = { addDialog = true }) { Icon(Icons.Filled.Add, stringResource(R.string.add_to_list)) } }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
            item(key = "actions") {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onScan, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.scan_receipt)) }
                    OutlinedButton(onClick = { vm.startPurchase(); onReview() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.enter_purchase)) }
                }
            }
            item(key = "receipt") {
                ReceiptList(list, onClick = { editing = it })
            }
            if (suggestions.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.suggested)) }
                // Grouped by category, so you can add what you really need this time (not every vegetable, every week).
                val groups = suggestions.groupBy { it.stock.category?.name ?: "" }.toSortedMap()
                groups.forEach { (category, group) ->
                    item(key = "c$category") {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(category.ifBlank { stringResource(R.string.other_category) }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (group.size > 1) TextButton(onClick = { group.forEach { vm.addSuggestion(it) } }) { Text(stringResource(R.string.add_all_n, group.size)) }
                        }
                        Hairline()
                    }
                    items(group, key = { "s" + it.stock.item.id }) { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.stock.item.name, style = MaterialTheme.typography.bodyLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusLabel(s.stock.status)
                                    Text(stringResource(R.string.have_n, Qty.format(s.stock.totalMilli, s.stock.item.family)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = { vm.addSuggestion(s) }) { Text(stringResource(R.string.add)) }
                        }
                        Hairline()
                    }
                }
            }
            if (list.isEmpty() && suggestions.isEmpty() && stock.isEmpty()) item {
                EmptyState(stringResource(R.string.shopping_empty_title), stringResource(R.string.shopping_empty_body))
            }
        }
    }

    if (addDialog) AddListItemDialog(stock.map { it.item }, onDismiss = { addDialog = false }) { n, id, f, q ->
        vm.addManual(n, id, f, q); addDialog = false
    }
    editing?.let { li ->
        EditQtyDialog(li, onDismiss = { editing = null }, onRemove = { vm.remove(li); editing = null }) { q -> vm.setQty(li, q); editing = null }
    }
}

@Composable
private fun AddListItemDialog(pantry: List<GroceryItem>, onDismiss: () -> Unit, onAdd: (String, Long?, UnitFamily, Long) -> Unit) {
    var name by remember { mutableStateOf("") }
    var family by remember { mutableStateOf(UnitFamily.MASS) }
    var unit by remember { mutableStateOf(QtyUnit.KG) }
    var amount by remember { mutableStateOf("1") }
    var picked by remember { mutableStateOf<GroceryItem?>(null) }
    val matches = if (name.isBlank() || picked != null) emptyList() else pantry.filter { it.name.contains(name.trim(), true) }.take(4)
    val fam = picked?.family ?: family
    val qty = Qty.parse(amount, unit)

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.add_to_list)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it; picked = null }, label = { Text(stringResource(R.string.item_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                matches.forEach { m ->
                    TextButton(onClick = { picked = m; name = m.name; unit = QtyUnit.valueOf(m.displayUnit) }) { Text(m.name) }
                }
                if (picked == null && name.isNotBlank()) {
                    ChipRow(UnitFamily.entries.toList(), family, { it.label }) { family = it; unit = defaultUnit(it) }
                }
                AmountField(stringResource(R.string.quantity), amount, { amount = it }, fam, unit) { unit = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && qty != null && qty > 0, onClick = {
                val id = picked?.id ?: ItemMatcher.match(name, pantry)
                val f = id?.let { i -> pantry.firstOrNull { it.id == i }?.family } ?: family
                onAdd(name, id, f, qty!!)
            }) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun EditQtyDialog(li: ShoppingListItem, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (Long) -> Unit) {
    var unit by remember { mutableStateOf(defaultUnit(li.family)) }
    var amount by remember { mutableStateOf(Qty.plain(Qty.toUnit(li.qtyMilli, unit))) }
    val qty = Qty.parse(amount, unit)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(li.name) },
        text = { AmountField(stringResource(R.string.quantity), amount, { amount = it }, li.family, unit) { u ->
            Qty.parse(amount, unit)?.let { amount = Qty.plain(Qty.toUnit(it, u)) }; unit = u
        } },
        confirmButton = { TextButton(enabled = qty != null && qty > 0, onClick = { onSave(qty!!) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) { Text(stringResource(R.string.remove_from_list)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

/** The list drawn like a till receipt: monospace, dashed rules, quantities at the right edge. */
@Composable
private fun ReceiptList(list: List<ShoppingListItem>, onClick: (ShoppingListItem) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val mono = FontFamily.Monospace
    Column(
        Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp)).padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.receipt_title), fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 3.sp, color = ink)
        Text(Dates.format(Dates.today()), fontFamily = mono, fontSize = 12.sp, color = faint, modifier = Modifier.padding(top = 2.dp))
        DashedRule()
        if (list.isEmpty()) {
            Text(stringResource(R.string.list_empty), fontFamily = mono, fontSize = 13.sp, color = faint, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
        } else list.forEach { li ->
            Row(Modifier.fillMaxWidth().clickable { onClick(li) }.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
                Text(li.name.uppercase(), fontFamily = mono, fontSize = 14.sp, color = ink, modifier = Modifier.weight(1f))
                Text(Qty.format(li.qtyMilli, li.family), fontFamily = mono, fontSize = 14.sp, color = ink, modifier = Modifier.padding(start = 12.dp))
            }
        }
        DashedRule()
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.receipt_items), fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ink, modifier = Modifier.weight(1f))
            Text(list.size.toString(), fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ink)
        }
        Text(stringResource(R.string.receipt_footer), fontFamily = mono, fontSize = 11.sp, color = faint, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun DashedRule() {
    val color = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(1.dp).padding(vertical = 0.dp).padding(top = 0.dp)) {
        drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
    Spacer(Modifier.height(10.dp))
}
