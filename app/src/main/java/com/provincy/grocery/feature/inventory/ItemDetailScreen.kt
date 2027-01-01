package com.provincy.grocery.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Money
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.core.ui.DateField
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.QuickQuantityRow
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.StatusBadgeMenu
import com.provincy.grocery.core.ui.Tag
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.domain.inventory.BatchInfo
import com.provincy.grocery.domain.inventory.ExpiryState
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.StockStatus
import kotlinx.coroutines.launch

class ItemDetailViewModel(private val c: AppContainer, private val itemId: Long) : ViewModel() {
    val item = c.inventory.observeItem(itemId).asState(viewModelScope, null)
    val history = c.inventory.transactionsFor(itemId).asState(viewModelScope, emptyList())

    fun setExpiry(batchId: Long, expiry: Long?) { viewModelScope.launch { c.inventory.setBatchExpiry(batchId, expiry) } }

    suspend fun addStock(qty: Long, purchase: Long, expiry: Long?, price: Long?) {
        c.inventory.addStock(itemId, qty, purchase, expiry, price, StockSource.MANUAL, TxType.MANUAL_ADDITION)
    }
    suspend fun adjust(target: Long, reason: String?) = c.inventory.adjustTotalTo(itemId, target, reason)
    suspend fun writeOff(batchId: Long, qty: Long, reason: String?) = c.inventory.writeOff(batchId, qty, reason)
    suspend fun markStatus(status: StockStatus) = c.inventory.markStatus(itemId, status)
    suspend fun archive(): Boolean = c.inventory.archiveItem(itemId)
    suspend fun mergeTargets() = c.inventory.items().filter { it.id != itemId }
    suspend fun mergeInto(targetId: Long) = c.inventory.mergeItems(itemId, targetId)
}

private sealed interface Dlg {
    data object Add : Dlg
    data object Adjust : Dlg
    data object Archive : Dlg
    data object Merge : Dlg
    data class WriteOff(val batch: StockBatch) : Dlg
}

@Composable
fun ItemDetailScreen(container: AppContainer, itemId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val vm = rememberVm { ItemDetailViewModel(container, itemId) }
    val stock by vm.item.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val s = stock

    KmScaffold(
        title = s?.item?.name ?: "", onBack = onBack, snackbar = snack,
        actions = { IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) } }
    ) { pad ->
        if (s == null) return@KmScaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item { Summary(s) { st -> if (st != s.status) scope.launch { vm.markStatus(st) } } }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { dlg = Dlg.Add }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.add_stock)) }
                    OutlinedButton(onClick = { dlg = Dlg.Adjust }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.adjust_stock)) }
                }
            }
            item { SectionTitle(stringResource(R.string.batches)) }
            if (s.batches.isEmpty()) item { Text(stringResource(R.string.no_batches), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(s.batches, key = { "b" + it.batch.id }) { b -> BatchRow(s, b, onWriteOff = { dlg = Dlg.WriteOff(b.batch) }, onExpiry = { vm.setExpiry(b.batch.id, it) }); Hairline() }
            item {
                SectionTitle(stringResource(R.string.stock_levels))
                Text(
                    if (s.lowMilli != null || s.highMilli != null) stringResource(
                        R.string.stock_levels_learned,
                        s.lowMilli?.let { Qty.format(it, s.item.family) } ?: "–", s.highMilli?.let { Qty.format(it, s.item.family) } ?: "–"
                    ) else stringResource(R.string.stock_levels_unknown),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                s.item.packageSizeMilli?.let {
                    Text(stringResource(R.string.pack_size_line, Qty.format(it, s.item.family)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                Text(stringResource(R.string.status_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            item { SectionTitle(stringResource(R.string.stock_history)) }
            // Status labels change no quantity, so they are not stock movements and are not listed here.
            val movements = history.filter { it.type != TxType.STATUS_MARK }
            if (movements.isEmpty()) item { Text(stringResource(R.string.no_history), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(movements.take(50), key = { "t" + it.id }) { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(t.type.label, style = MaterialTheme.typography.bodyMedium)
                        Text(Dates.formatTime(t.timestamp) + (t.reason?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text((if (t.deltaMilli > 0) "+" else "") + Qty.format(t.deltaMilli, t.family), style = MaterialTheme.typography.titleSmall)
                }
                Hairline()
            }
            item { TextButton(onClick = { dlg = Dlg.Merge }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.merge_into)) } }
            item { TextButton(onClick = { dlg = Dlg.Archive }, modifier = Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.remove_item)) } }
        }
    }

    when (val d = dlg) {
        Dlg.Add -> AddStockDialog(s!!, onDismiss = { dlg = null }) { q, p, e, pr ->
            scope.launch { vm.addStock(q, p, e, pr); dlg = null }
        }
        Dlg.Adjust -> AdjustDialog(s!!, onDismiss = { dlg = null }) { target, reason ->
            scope.launch { vm.adjust(target, reason); dlg = null }
        }
        Dlg.Archive -> ConfirmDialog(
            title = stringResource(R.string.remove_item), text = stringResource(R.string.remove_item_body),
            confirmLabel = stringResource(R.string.remove), onDismiss = { dlg = null },
            onConfirm = { scope.launch { if (vm.archive()) onBack() else { dlg = null; snack.showSnackbar("This item still has stock. Set it to zero first.") } } }
        )
        Dlg.Merge -> {
            var targets by remember { mutableStateOf<List<com.provincy.grocery.data.local.GroceryItem>?>(null) }
            androidx.compose.runtime.LaunchedEffect(Unit) { targets = vm.mergeTargets().filter { it.family == s!!.item.family } }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { dlg = null }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text(stringResource(R.string.merge_title, s!!.item.name)) },
                text = {
                    Column {
                        Text(stringResource(R.string.merge_body), style = MaterialTheme.typography.bodySmall)
                        val list = targets.orEmpty()
                        if (targets != null && list.isEmpty()) Text(stringResource(R.string.merge_none), modifier = Modifier.padding(top = 8.dp))
                        // Same-product duplicates first, since they are the likely target.
                        val sorted = list.sortedBy { if (com.provincy.grocery.domain.inventory.ItemMatcher.sameProduct(it.name, s!!.item.name)) 0 else 1 }
                        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 8.dp)) {
                            sorted.forEach { t ->
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { vm.mergeInto(t.id) }
                                            .onSuccess { dlg = null; onBack() }
                                            .onFailure { dlg = null; snack.showSnackbar(it.message ?: "Could not merge") }
                                    }
                                }) { Text(t.name) }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { dlg = null }) { Text(stringResource(R.string.cancel)) } }
            )
        }
        is Dlg.WriteOff -> WriteOffDialog(s!!, d.batch, onDismiss = { dlg = null }) { q, r ->
            scope.launch { runCatching { vm.writeOff(d.batch.id, q, r) }.onFailure { snack.showSnackbar(it.message ?: "Could not record wastage") }; dlg = null }
        }
        null -> Unit
    }
}

@Composable
private fun Summary(s: ItemStock, onMark: (StockStatus) -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(Qty.format(s.totalMilli, s.item.family), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusBadgeMenu(s.status, enabled = s.totalMilli > 0, onPick = onMark)
            Text(s.category?.name.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        s.nearestExpiry?.let {
            Text(stringResource(R.string.next_expiry, Dates.format(it)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun BatchRow(s: ItemStock, info: BatchInfo, onWriteOff: () -> Unit, onExpiry: (Long?) -> Unit) {
    val b = info.batch
    val colors = LocalStatusColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(Qty.format(b.remainingMilli, s.item.family) + "  of  " + Qty.format(b.originalMilli, s.item.family), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.bought_on, Dates.format(b.purchaseDate)) + " · " + b.source.label + (b.priceCents?.let { " · " + Money.format(it) } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.padding(top = 2.dp)) {
                when (info.expiry) {
                    ExpiryState.EXPIRED -> Tag(stringResource(R.string.expired_on, Dates.format(b.expiryDate)), colors.expired)
                    ExpiryState.SOON -> Tag(stringResource(R.string.expires_on, Dates.format(b.expiryDate)), colors.soon)
                    // Not shown for OK or NONE: the date (or the Add button) just below says it.
                    else -> Unit
                }
            }
            DateField(stringResource(R.string.expiry_label), b.expiryDate, onExpiry, clearable = true)
        }
        TextButton(onClick = onWriteOff) { Text(stringResource(R.string.waste)) }
    }
}

@Composable
private fun AddStockDialog(s: ItemStock, onDismiss: () -> Unit, onConfirm: (Long, Long, Long?, Long?) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(QtyUnit.valueOf(s.item.displayUnit)) }
    var bought by remember { mutableStateOf<Long?>(Dates.today()) }
    var expiry by remember { mutableStateOf<Long?>(null) }
    var price by remember { mutableStateOf("") }
    val qty = Qty.parse(amount, unit)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.add_stock)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                AmountField(stringResource(R.string.quantity), amount, { amount = it }, s.item.family, unit) { unit = it }
                QuickQuantityRow(s.item.family) { m -> unit = QtyUnit.baseUnit(s.item.family); amount = Qty.plain(Qty.toUnit(m, unit)) }
                DateField(stringResource(R.string.purchase_date), bought, { bought = it ?: bought })
                DateField(stringResource(R.string.expiry_optional), expiry, { expiry = it }, clearable = true)
                OutlinedTextField(price, { price = it }, label = { Text(stringResource(R.string.price_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = qty != null && qty > 0, onClick = { onConfirm(qty!!, bought ?: Dates.today(), expiry, Money.parse(price)) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun AdjustDialog(s: ItemStock, onDismiss: () -> Unit, onConfirm: (Long, String?) -> Unit) {
    var unit by remember { mutableStateOf(QtyUnit.valueOf(s.item.displayUnit)) }
    var amount by remember { mutableStateOf(Qty.plain(Qty.toUnit(s.totalMilli, unit))) }
    var reason by remember { mutableStateOf("") }
    val qty = Qty.parse(amount, unit)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.adjust_stock)) },
        text = {
            Column {
                Text(stringResource(R.string.adjust_hint, Qty.format(s.totalMilli, s.item.family)), style = MaterialTheme.typography.bodyMedium)
                AmountField(stringResource(R.string.actual_quantity), amount, { amount = it }, s.item.family, unit) { unit = it }
                OutlinedTextField(reason, { reason = it }, label = { Text(stringResource(R.string.reason_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = qty != null, onClick = { onConfirm(qty!!, reason.ifBlank { null }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun WriteOffDialog(s: ItemStock, b: StockBatch, onDismiss: () -> Unit, onConfirm: (Long, String?) -> Unit) {
    var unit by remember { mutableStateOf(QtyUnit.valueOf(s.item.displayUnit)) }
    var amount by remember { mutableStateOf(Qty.plain(Qty.toUnit(b.remainingMilli, unit))) }
    var reason by remember { mutableStateOf("") }
    val qty = Qty.parse(amount, unit)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.record_wastage)) },
        text = {
            Column {
                Text(stringResource(R.string.wastage_hint, Qty.format(b.remainingMilli, s.item.family)), style = MaterialTheme.typography.bodyMedium)
                AmountField(stringResource(R.string.quantity), amount, { amount = it }, s.item.family, unit) { unit = it }
                OutlinedTextField(reason, { reason = it }, label = { Text(stringResource(R.string.reason_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = qty != null && qty > 0, onClick = { onConfirm(qty!!, reason.ifBlank { null }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
