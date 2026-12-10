package com.provincy.grocery.feature.dashboard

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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.StatusBadge

/** Search over the pantry and the recipe book, opened from the Home screen. */
@Composable
fun SearchScreen(container: AppContainer, onBack: () -> Unit, onOpenItem: (Long) -> Unit, onOpenRecipe: (Long) -> Unit) {
    val stock by container.inventory.observeStock().collectAsStateWithLifecycle(emptyList())
    val recipes by container.recipes.recipes.collectAsStateWithLifecycle(emptyList())
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val q = query.trim()
    val itemHits = if (q.isEmpty()) emptyList() else stock.filter { it.item.name.contains(q, true) || it.category?.name?.contains(q, true) == true }
    val recipeHits = if (q.isEmpty()) emptyList() else recipes.filter { it.name.contains(q, true) || it.tags.contains(q, true) || it.cuisine.contains(q, true) }

    KmScaffold(title = stringResource(R.string.search), onBack = onBack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.search_everything)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus)
            )
            if (q.isNotEmpty() && itemHits.isEmpty() && recipeHits.isEmpty()) {
                Text(stringResource(R.string.search_nothing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                if (itemHits.isNotEmpty()) item(key = "ph") { SectionTitle(stringResource(R.string.search_pantry_results)) }
                items(itemHits, key = { "i" + it.item.id }) { s ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenItem(s.item.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.item.name, style = MaterialTheme.typography.titleSmall)
                            Text(Qty.format(s.totalMilli, s.item.family), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(s.status)
                    }
                    Hairline()
                }
                if (recipeHits.isNotEmpty()) item(key = "rh") { SectionTitle(stringResource(R.string.search_recipe_results)) }
                items(recipeHits, key = { "r" + it.id }) { r ->
                    Column(Modifier.fillMaxWidth().clickable { onOpenRecipe(r.id) }.padding(vertical = 12.dp)) {
                        Text(r.name, style = MaterialTheme.typography.titleSmall)
                        val meta = listOfNotNull(r.cuisine.takeIf { it.isNotBlank() }, "${r.servings} servings").joinToString(" · ")
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Hairline()
                }
            }
        }
    }
}
