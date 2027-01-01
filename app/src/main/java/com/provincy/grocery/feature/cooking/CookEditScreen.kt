package com.provincy.grocery.feature.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.data.repository.InsufficientStockException
import kotlinx.coroutines.launch

/** Edit a saved cooking record: name, servings, note and the quantities actually used. Stock is corrected to match. */
@Composable
fun CookEditScreen(container: AppContainer, sessionId: Long, onBack: () -> Unit) {
    val session by container.cooking.session(sessionId).collectAsStateWithLifecycle(null)
    val ingredients by container.cooking.ingredients(sessionId).collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var loaded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amounts = remember { mutableStateMapOf<Long, String>() }
    val units = remember { mutableStateMapOf<Long, QtyUnit>() }

    LaunchedEffect(session, ingredients) {
        val s = session
        if (!loaded && s != null && ingredients.isNotEmpty()) {
            title = s.title; servings = s.servings.toString(); note = s.note
            ingredients.forEach {
                val u = QtyUnit.baseUnit(it.family)
                units[it.id] = u
                amounts[it.id] = Qty.plain(Qty.toUnit(it.usedMilli, u))
            }
            loaded = true
        }
    }

    KmScaffold(title = stringResource(R.string.edit_cooking), onBack = onBack, snackbar = snack) { pad ->
        if (!loaded) return@KmScaffold
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.dish_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                servings, { servings = it.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.servings_label)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note_optional)) }, modifier = Modifier.fillMaxWidth())
            SectionTitle(stringResource(R.string.ingredients_used))
            Text(stringResource(R.string.edit_cooking_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ingredients.forEach { ing ->
                val unit = units[ing.id] ?: QtyUnit.baseUnit(ing.family)
                AmountField(ing.name, amounts[ing.id].orEmpty(), { amounts[ing.id] = it }, ing.family, unit, cooking = true) { u ->
                    // Keep the same quantity when the unit changes.
                    val current = Qty.parse(amounts[ing.id].orEmpty(), unit)
                    units[ing.id] = u
                    if (current != null) amounts[ing.id] = Qty.plain(Qty.toUnit(current, u))
                }
            }
            val parsed = ingredients.associate { it.id to Qty.parse(amounts[it.id].orEmpty(), units[it.id] ?: QtyUnit.baseUnit(it.family)) }
            Button(
                enabled = title.isNotBlank() && parsed.values.all { it != null },
                onClick = {
                    scope.launch {
                        try {
                            container.cooking.update(sessionId, title, servings.toIntOrNull() ?: 1, note, parsed.mapValues { it.value!! })
                            onBack()
                        } catch (e: InsufficientStockException) {
                            snack.showSnackbar("Not enough ${e.itemName} in the pantry for that amount.")
                        } catch (e: Exception) {
                            snack.showSnackbar(e.message ?: "Could not save the changes.")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            ) { Text(stringResource(R.string.save)) }
        }
    }
}
