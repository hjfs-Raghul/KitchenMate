package com.provincy.grocery.feature.shopping

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Money
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.DateField
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.PurchaseRow
import com.provincy.grocery.domain.inventory.CommonItems
import kotlinx.coroutines.launch

private class ReviewRow(r: PurchaseRow) {
    val key = r.key
    val listItemId = r.listItemId
    val rawText = r.rawText
    var itemId by mutableStateOf(r.itemId)
    var name by mutableStateOf(r.name)
    var family by mutableStateOf(r.family)
    var unit by mutableStateOf(r.unit)
    var amount by mutableStateOf(if (r.qtyMilli > 0) Qty.plain(Qty.toUnit(r.qtyMilli, r.unit)) else "")
    var price by mutableStateOf(Money.plain(r.priceCents))
    var expiry by mutableStateOf(r.expiryDate)
    var categoryId by mutableStateOf(r.categoryId)
    /** Highlighted until the user touches the row. */
    var needsCheck by mutableStateOf(r.uncertain)
}

/** Review of manual or receipt rows. Nothing touches stock until the user confirms here. */
@Composable
fun PurchaseReviewScreen(container: AppContainer, onBack: () -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val stock by container.inventory.observeStock().collectAsStateWithLifecycle(emptyList())
    val cats by container.inventory.categories.collectAsStateWithLifecycle(emptyList())
    val pantry = stock.map { it.item }
    val draft = remember { container.pendingPurchase.value ?: PurchaseDraft("", Dates.today(), StockSource.MANUAL, emptyList()) }

    var shop by remember { mutableStateOf(draft.shopName) }
    var date by remember { mutableStateOf<Long?>(draft.purchaseDate) }
    val rows = remember { mutableStateListOf<ReviewRow>().also { l -> l += draft.rows.map { ReviewRow(it) }; if (l.isEmpty()) l += ReviewRow(blankRow(1)) } }
    var nextKey by remember { mutableStateOf(draft.rows.maxOfOrNull { it.key }?.plus(1) ?: 2L) }
    var pickFor by remember { mutableStateOf<ReviewRow?>(null) }
    var saving by remember { mutableStateOf(false) }
    val colors = LocalStatusColors.current
    val isReceipt = draft.source == StockSource.RECEIPT
    val valid = rows.isNotEmpty() && rows.all { it.name.isNotBlank() && (Qty.parse(it.amount, it.unit) ?: 0L) > 0 }

    KmScaffold(title = stringResource(R.string.review_purchase), onBack = onBack, snackbar = snack) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                if (isReceipt) Text(stringResource(R.string.ocr_review_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(shop, { shop = it }, label = { Text(stringResource(R.string.shop_name_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                DateField(stringResource(R.string.purchase_date), date, { date = it ?: date })
                Hairline()
            }
            items(rows, key = { it.key }) { row ->
                Column(
                    Modifier.fillMaxWidth()
                        .then(if (row.needsCheck) Modifier.background(MaterialTheme.colorScheme.tertiaryContainer) else Modifier)
                        .padding(vertical = 10.dp, horizontal = if (row.needsCheck) 8.dp else 0.dp)
                ) {
                    if (row.needsCheck) Text(stringResource(R.string.please_check_row), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            row.name, { row.name = it; row.needsCheck = false }, label = { Text(stringResource(R.string.item_name)) },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { rows.remove(row) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove)) }
                    }
                    if (row.rawText.isNotBlank()) Text(stringResource(R.string.receipt_line, row.rawText), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val matched = pantry.firstOrNull { it.id == row.itemId }
                        Text(
                            if (matched != null) stringResource(R.string.matched_to, matched.name) else stringResource(R.string.will_create_new),
                            style = MaterialTheme.typography.bodySmall, color = if (matched != null) colors.high else colors.soon, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { pickFor = row }) { Text(stringResource(R.string.change_match)) }
                    }
                    AmountField(stringResource(R.string.quantity), row.amount, { row.amount = it; row.needsCheck = false }, row.family, row.unit) { row.unit = it; row.needsCheck = false }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            row.price, { row.price = it }, label = { Text(stringResource(R.string.price_optional)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
                        )
                        if (row.itemId == null) CategoryDropdown(cats, row.categoryId ?: CommonItems.find(row.name)?.category?.let { n -> cats.firstOrNull { it.name == n }?.id }) { row.categoryId = it }
                    }
                    DateField(stringResource(R.string.expiry_optional), row.expiry, { row.expiry = it }, clearable = true)
                }
                Hairline()
            }
            item {
                OutlinedButton(onClick = { rows += ReviewRow(blankRow(nextKey++)) }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.add_row)) }
                Text(
                    stringResource(R.string.purchase_creates_batches), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp)
                )
                Button(
                    enabled = valid && !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            try {
                                val out = rows.map { r ->
                                    PurchaseRow(
                                        key = r.key, listItemId = r.listItemId, itemId = r.itemId, name = r.name.trim(), family = r.family, unit = r.unit,
                                        qtyMilli = Qty.parse(r.amount, r.unit) ?: 0L, priceCents = Money.parse(r.price), expiryDate = r.expiry,
                                        categoryId = r.categoryId ?: CommonItems.find(r.name)?.category?.let { n -> cats.firstOrNull { it.name == n }?.id },
                                        rawText = r.rawText
                                    )
                                }
                                container.shopping.confirmPurchase(PurchaseDraft(shop, date ?: Dates.today(), draft.source, out))
                                container.pendingPurchase.value = null
                                onDone()
                            } catch (e: Exception) {
                                snack.showSnackbar(e.message ?: "Could not save the purchase. Nothing was changed.")
                            } finally { saving = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)
                ) { Text(stringResource(R.string.confirm_add_to_pantry)) }
            }
        }
    }

    pickFor?.let { row ->
        PantryPickDialog(pantry, onDismiss = { pickFor = null }) { picked ->
            if (picked == null) { row.itemId = null }
            else {
                row.itemId = picked.id; row.name = picked.name; row.family = picked.family; row.unit = QtyUnit.valueOf(picked.displayUnit)
            }
            row.needsCheck = false
            pickFor = null
        }
    }
}

private fun blankRow(key: Long) = PurchaseRow(key = key, name = "", family = UnitFamily.MASS, unit = QtyUnit.KG, qtyMilli = 0)

@Composable
private fun CategoryDropdown(cats: List<com.provincy.grocery.data.local.GroceryCategory>, selectedId: Long?, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(cats.firstOrNull { it.id == selectedId }?.name ?: stringResource(R.string.category)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            cats.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { onSelect(c.id); open = false }) }
        }
    }
}

@Composable
private fun PantryPickDialog(pantry: List<GroceryItem>, onDismiss: () -> Unit, onPick: (GroceryItem?) -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = pantry.filter { q.isBlank() || it.name.contains(q.trim(), true) }.take(30)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.match_pantry_item)) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.search)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Column(Modifier.padding(top = 8.dp)) { list.take(8).forEach { TextButton(onClick = { onPick(it) }) { Text(it.name) } } }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.create_new_item)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
