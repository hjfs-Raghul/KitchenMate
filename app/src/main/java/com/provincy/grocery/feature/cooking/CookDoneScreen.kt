package com.provincy.grocery.feature.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.StatusLabel
import com.provincy.grocery.domain.inventory.StockStatus
import kotlinx.coroutines.launch

/** Shown after saving (and reused from cooking history): what was used, what is left, quick stock-level actions. */
@Composable
fun CookDoneScreen(container: AppContainer, sessionId: Long, onBack: () -> Unit, onOpenItem: (Long) -> Unit, justSaved: Boolean) {
    val session by container.cooking.session(sessionId).collectAsStateWithLifecycle(null)
    val ingredients by container.cooking.ingredients(sessionId).collectAsStateWithLifecycle(emptyList())
    val stock by container.inventory.observeStock().collectAsStateWithLifecycle(emptyList())
    val recipe by remember(session?.recipeId) { session?.recipeId?.let { container.recipes.recipe(it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var confirmUndo by remember { mutableStateOf(false) }
    val colors = LocalStatusColors.current
    val s = session

    KmScaffold(title = stringResource(if (justSaved) R.string.cooking_saved else R.string.cooking_details), onBack = onBack, snackbar = snack) { pad ->
        if (s == null) return@KmScaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                Text(s.title, style = MaterialTheme.typography.headlineSmall)
                Text(Dates.formatTime(s.cookedAt) + " · " + stringResource(R.string.n_servings, s.servings), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (s.reversed) Text(stringResource(R.string.session_undone), style = MaterialTheme.typography.bodyMedium, color = colors.soon, modifier = Modifier.padding(top = 4.dp))
                SectionTitle(stringResource(R.string.ingredients_used))
            }
            items(ingredients.filter { it.usedMilli > 0 }, key = { it.id }) { ing ->
                val live = ing.itemId?.let { id -> stock.firstOrNull { it.item.id == id } }
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Row {
                        Text(ing.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(Qty.format(ing.usedMilli, ing.family), style = MaterialTheme.typography.titleSmall)
                    }
                    if (ing.shortageMilli > 0) Text(stringResource(R.string.recorded_short, Qty.format(ing.shortageMilli, ing.family)), style = MaterialTheme.typography.bodySmall, color = colors.out)
                    if (live != null && !s.reversed) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.remaining, Qty.format(live.totalMilli, live.item.family)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusLabel(live.status)
                        }
                        if (justSaved) Row {
                            TextButton(onClick = {
                                scope.launch {
                                    container.inventory.markStatus(live.item.id, StockStatus.LIMITED)
                                    snack.showSnackbar(live.item.name + " marked as limited")
                                }
                            }) { Text(stringResource(R.string.mark_as_limited)) }
                            TextButton(onClick = { onOpenItem(live.item.id) }) { Text(stringResource(R.string.view_item)) }
                        }
                    }
                }
                Hairline()
            }
            val skipped = ingredients.filter { it.usedMilli <= 0 }
            if (skipped.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.skipped_section))
                Text(skipped.joinToString { it.name }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.skipped_history_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            if (!justSaved) item {
                SectionTitle(stringResource(R.string.recipe_steps))
                val steps = recipe?.instructions.orEmpty()
                Text(
                    steps.ifBlank { stringResource(R.string.no_recipe_steps) }, style = MaterialTheme.typography.bodyMedium,
                    color = if (steps.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                if (!s.reversed) TextButton(onClick = { confirmUndo = true }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.undo_cooking)) }
                if (justSaved) Button(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text(stringResource(R.string.done)) }
            }
        }
    }

    if (confirmUndo) ConfirmDialog(
        title = stringResource(R.string.undo_cooking), text = stringResource(R.string.undo_cooking_body),
        confirmLabel = stringResource(R.string.undo), onDismiss = { confirmUndo = false },
        onConfirm = { confirmUndo = false; scope.launch { container.cooking.undo(sessionId) } }
    )
}
