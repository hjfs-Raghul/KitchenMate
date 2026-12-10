package com.provincy.grocery.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.ChipRow
import com.provincy.grocery.core.ui.DateField
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.UnitPicker
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.domain.inventory.CommonItems
import kotlinx.coroutines.launch

/** Add a new pantry item (itemId = 0) or edit an existing one. */
@Composable
fun ItemEditScreen(container: AppContainer, itemId: Long, onDone: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val cats by container.inventory.categories.collectAsStateWithLifecycle(emptyList())
    val existing by container.inventory.observeItem(itemId).collectAsStateWithLifecycle(null)
    val isNew = itemId == 0L

    var loaded by remember { mutableStateOf(isNew) }
    var name by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var family by remember { mutableStateOf(UnitFamily.MASS) }
    var unit by remember { mutableStateOf(QtyUnit.KG) }
    var opening by remember { mutableStateOf("") }
    var openingExpiry by remember { mutableStateOf<Long?>(null) }

    var duplicate by remember { mutableStateOf<com.provincy.grocery.data.local.GroceryItem?>(null) }

    suspend fun createNew() {
        val id = container.inventory.createItem(name, categoryId!!, family, unit, null)
        Qty.parse(opening, unit)?.takeIf { it > 0 }?.let {
            container.inventory.addStock(id, it, Dates.today(), openingExpiry, null, StockSource.OPENING, TxType.OPENING_STOCK, "Opening stock")
        }
    }

    LaunchedEffect(existing) {
        val e = existing
        if (!loaded && e != null) {
            name = e.item.name; categoryId = e.item.categoryId; family = e.item.family
            unit = QtyUnit.valueOf(e.item.displayUnit)
            loaded = true
        }
    }
    LaunchedEffect(cats) { if (categoryId == null && cats.isNotEmpty()) categoryId = cats.first().id }

    fun applyFamily(f: UnitFamily) {
        family = f
        unit = when (f) { UnitFamily.MASS -> QtyUnit.KG; UnitFamily.VOLUME -> QtyUnit.L; UnitFamily.COUNT -> QtyUnit.PIECE }
    }

    KmScaffold(
        title = stringResource(if (isNew) R.string.add_item else R.string.edit_item), onBack = onBack, snackbar = snack
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                name, {
                    name = it
                    // Suggest category and unit from the offline dictionary while adding a new item.
                    if (isNew) CommonItems.find(it)?.let { c ->
                        cats.firstOrNull { cat -> cat.name == c.category }?.let { cat -> categoryId = cat.id }
                        if (c.family != family) applyFamily(c.family)
                    }
                },
                label = { Text(stringResource(R.string.item_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            SectionTitle(stringResource(R.string.category))
            ChipRow(cats, cats.firstOrNull { it.id == categoryId }, { it.name }) { categoryId = it.id }
            if (isNew) {
                SectionTitle(stringResource(R.string.current_stock_optional))
                ChipRow(UnitFamily.entries.toList(), family, { it.label }) { applyFamily(it) }
                AmountField(stringResource(R.string.quantity_on_hand), opening, { opening = it }, family, unit) { unit = it }
                DateField(stringResource(R.string.expiry_optional), openingExpiry, { openingExpiry = it }, clearable = true)
            } else {
                SectionTitle(stringResource(R.string.display_unit))
                UnitPicker(family, unit) { unit = it }
            }

            Button(
                enabled = name.isNotBlank() && categoryId != null,
                onClick = {
                    scope.launch {
                        if (isNew) {
                            val same = container.inventory.findSameProduct(name, family).firstOrNull()
                            if (same != null) { duplicate = same; return@launch }
                            createNew()
                        } else existing?.let { e ->
                            container.inventory.updateItem(e.item.copy(name = name.trim(), categoryId = categoryId!!, family = e.item.family, displayUnit = unit.name))
                        }
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            ) { Text(stringResource(R.string.save)) }
        }
    }
    duplicate?.let { d ->
        AlertDialog(
            onDismissRequest = { duplicate = null }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.already_exists_title, d.name)) },
            text = { Text(stringResource(R.string.already_exists_body)) },
            confirmButton = {
                TextButton(onClick = {
                    duplicate = null
                    scope.launch {
                        Qty.parse(opening, unit)?.takeIf { it > 0 }?.let {
                            container.inventory.addStock(d.id, it, Dates.today(), openingExpiry, null, StockSource.MANUAL, TxType.MANUAL_ADDITION, "Added")
                        }
                        onDone()
                    }
                }) { Text(stringResource(R.string.add_to_existing)) }
            },
            dismissButton = {
                Column {
                    TextButton(onClick = { duplicate = null; scope.launch { createNew(); onDone() } }) { Text(stringResource(R.string.create_separate)) }
                    TextButton(onClick = { duplicate = null }) { Text(stringResource(R.string.cancel)) }
                }
            }
        )
    }
}
