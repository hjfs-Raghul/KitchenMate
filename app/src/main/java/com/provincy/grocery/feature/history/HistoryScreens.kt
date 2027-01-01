package com.provincy.grocery.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.data.local.CookingSession
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Money
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.ui.EmptyState
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors

@Composable
fun CookingHistoryScreen(container: AppContainer, onBack: () -> Unit, onView: (Long) -> Unit, onEdit: (Long) -> Unit) {
    val sessions by container.cooking.sessions.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<CookingSession?>(null) }
    val colors = LocalStatusColors.current
    KmScaffold(title = stringResource(R.string.cooking_history), onBack = onBack) { pad ->
        if (sessions.isEmpty()) EmptyState(stringResource(R.string.no_cooking_yet), stringResource(R.string.no_cooking_yet_body))
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(sessions, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title, style = MaterialTheme.typography.titleSmall)
                        Text(Dates.formatTime(s.cookedAt) + " · " + stringResource(R.string.n_servings, s.servings), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.reversed) Text(stringResource(R.string.undone), style = MaterialTheme.typography.labelMedium, color = colors.soon)
                    }
                    IconButton(onClick = { onView(s.id) }) { Icon(Icons.Filled.Visibility, stringResource(R.string.view)) }
                    IconButton(enabled = !s.reversed, onClick = { onEdit(s.id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
                    IconButton(onClick = { deleting = s }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                }
                Hairline()
            }
        }
    }
    deleting?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.delete_cooking_title), text = stringResource(R.string.delete_cooking_body),
            confirmLabel = stringResource(R.string.delete), onDismiss = { deleting = null },
            onConfirm = { deleting = null; scope.launch { container.cooking.delete(d.id) } }
        )
    }
}

@Composable
fun ShoppingHistoryScreen(container: AppContainer, onBack: () -> Unit) {
    val records by container.shopping.records.collectAsStateWithLifecycle(emptyList())
    val rows by container.shopping.shoppingItems.collectAsStateWithLifecycle(emptyList())
    val byRecord = remember(rows) { rows.groupBy { it.recordId } }
    KmScaffold(title = stringResource(R.string.shopping_history), onBack = onBack) { pad ->
        if (records.isEmpty()) EmptyState(stringResource(R.string.no_purchases_yet), stringResource(R.string.no_purchases_yet_body))
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(records, key = { it.id }) { r ->
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Row {
                        Text(r.shopName.ifBlank { stringResource(R.string.purchase) }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(Money.format(r.totalCents).takeIf { r.totalCents != null } ?: "", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(Dates.format(r.purchaseDate) + " · " + r.source.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    byRecord[r.id].orEmpty().forEach { i ->
                        Row(Modifier.padding(top = 4.dp)) {
                            Text(i.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(Qty.format(i.qtyMilli, i.family) + (i.priceCents?.let { " · " + Money.format(it) } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Hairline()
            }
        }
    }
}

@Composable
fun StockHistoryScreen(container: AppContainer, onBack: () -> Unit) {
    val allTx by container.inventory.transactions.collectAsStateWithLifecycle(emptyList())
    // Marking a status changes no quantity, so it is not a stock movement.
    val tx = remember(allTx) { allTx.filter { it.type != com.provincy.grocery.data.local.TxType.STATUS_MARK } }
    val stock by container.inventory.observeStock().collectAsStateWithLifecycle(emptyList())
    val names = remember(stock) { stock.associate { it.item.id to it.item.name } }
    KmScaffold(title = stringResource(R.string.stock_history), onBack = onBack) { pad ->
        if (tx.isEmpty()) EmptyState(stringResource(R.string.no_history))
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(tx, key = { it.id }) { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(names[t.itemId] ?: stringResource(R.string.removed_item), style = MaterialTheme.typography.bodyLarge)
                        Text(t.type.label + " · " + Dates.formatTime(t.timestamp) + (t.reason?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text((if (t.deltaMilli > 0) "+" else "") + Qty.format(t.deltaMilli, t.family), style = MaterialTheme.typography.titleSmall)
                }
                Hairline()
            }
        }
    }
}
