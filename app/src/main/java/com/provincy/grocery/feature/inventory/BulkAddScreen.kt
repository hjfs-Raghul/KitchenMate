package com.provincy.grocery.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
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
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.ui.DropdownField
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.data.repository.InventoryRepository
import com.provincy.grocery.domain.inventory.CommonItems
import kotlinx.coroutines.launch

/** One line of the bulk-add form. Category and unit are filled from the dictionary until the user picks them by hand. */
private class BulkRow {
    var name by mutableStateOf("")
    var categoryId by mutableStateOf<Long?>(null)
    var unit by mutableStateOf(QtyUnit.KG)
    var qty by mutableStateOf("")
    var categoryTouched = false
    var unitTouched = false
}

private val BulkUnits = listOf(QtyUnit.G, QtyUnit.KG, QtyUnit.ML, QtyUnit.L, QtyUnit.PIECE, QtyUnit.PACK)

/** Add many pantry items in one go: name, category, quantity and unit per item. Expiry is set later, per item. */
@Composable
fun BulkAddScreen(container: AppContainer, onDone: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val cats by container.inventory.categories.collectAsStateWithLifecycle(emptyList())
    val rows = remember { mutableStateListOf(BulkRow(), BulkRow()) }
    var saving by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<InventoryRepository.BulkResult?>(null) }

    fun fill(row: BulkRow) {
        val c = CommonItems.find(row.name) ?: return
        if (!row.categoryTouched) cats.firstOrNull { it.name == c.category }?.let { row.categoryId = it.id }
        if (!row.unitTouched) row.unit = when (c.family) {
            com.provincy.grocery.core.common.UnitFamily.MASS -> QtyUnit.KG
            com.provincy.grocery.core.common.UnitFamily.VOLUME -> QtyUnit.L
            com.provincy.grocery.core.common.UnitFamily.COUNT -> QtyUnit.PIECE
        }
    }

    val filled = rows.filter { it.name.isNotBlank() }
    // A row is ready when it has a name, a category and either no quantity or a valid one.
    val ready = filled.isNotEmpty() && filled.all { r -> (r.categoryId ?: cats.firstOrNull()?.id) != null && (r.qty.isBlank() || Qty.parse(r.qty, r.unit) != null) }

    KmScaffold(title = stringResource(R.string.add_several_items), onBack = onBack, snackbar = snack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.bulk_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            rows.forEachIndexed { index, row ->
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            row.name, { row.name = it; fill(row) }, label = { Text(stringResource(R.string.item_name)) },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { if (rows.size > 1) rows.removeAt(index) else { row.name = ""; row.qty = "" } }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.remove))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DropdownField(
                            stringResource(R.string.category), cats.firstOrNull { it.id == (row.categoryId ?: cats.firstOrNull()?.id) }?.name.orEmpty(),
                            cats.map { it.name }, Modifier.weight(1.5f)
                        ) { picked -> cats.firstOrNull { it.name == picked }?.let { row.categoryId = it.id; row.categoryTouched = true } }
                        OutlinedTextField(
                            row.qty, { row.qty = it }, label = { Text(stringResource(R.string.qty_short)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.9f)
                        )
                        DropdownField(stringResource(R.string.unit), row.unit.label, BulkUnits.map { it.label }, Modifier.weight(0.9f)) { picked ->
                            BulkUnits.firstOrNull { it.label == picked }?.let { row.unit = it; row.unitTouched = true }
                        }
                    }
                }
                Hairline()
            }
            OutlinedButton(onClick = { rows.add(BulkRow()) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Icon(Icons.Filled.Add, null)
                Text(stringResource(R.string.add_another_item), modifier = Modifier.padding(start = 8.dp))
            }
            Button(
                enabled = ready && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val entries = filled.map { r ->
                            InventoryRepository.BulkEntry(r.name.trim(), r.categoryId ?: cats.first().id, r.unit, Qty.parse(r.qty, r.unit))
                        }
                        runCatching { container.inventory.addItemsBulk(entries) }
                            .onSuccess { result = it }
                            .onFailure { snack.showSnackbar(it.message ?: "Could not save") }
                        saving = false
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            ) { Text(stringResource(R.string.save_all, filled.size)) }
        }
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null; onDone() }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.bulk_saved_title)) },
            text = { Text(stringResource(R.string.bulk_saved_body, r.created, r.addedToExisting)) },
            confirmButton = { TextButton(onClick = { result = null; onDone() }) { Text(stringResource(R.string.ok)) } }
        )
    }
}
