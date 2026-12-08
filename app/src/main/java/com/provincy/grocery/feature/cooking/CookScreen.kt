package com.provincy.grocery.feature.cooking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.ui.EmptyState
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.domain.recommendations.Suggestion
import com.provincy.grocery.feature.recipes.RecipeTab
import com.provincy.grocery.feature.recipes.RecipesViewModel
import kotlinx.coroutines.launch

/** Cook tab: start a recipe or a custom dish, and discover recipes. */
@Composable
fun CookScreen(container: AppContainer, onOpenRecipe: (Long) -> Unit, onCustomDish: () -> Unit, onNewRecipe: () -> Unit) {
    val vm = rememberVm { RecipesViewModel(container) }
    val list by vm.visible.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val cuisine by vm.cuisine.collectAsStateWithLifecycle()
    val cuisines by vm.cuisines.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    KmScaffold(
        title = stringResource(R.string.tab_cook),
        actions = { IconButton(onClick = onNewRecipe) { Icon(Icons.Filled.Add, stringResource(R.string.new_recipe)) } }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCustomDish, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.custom_dish)) }
            }
            OutlinedTextField(
                value = query, onValueChange = { vm.query.value = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.search_recipes)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            TabRow(selectedTabIndex = tab.ordinal, containerColor = MaterialTheme.colorScheme.background) {
                RecipeTab.entries.forEach { t ->
                    Tab(selected = tab == t, onClick = { vm.tab.value = t }, text = { Text(t.label) })
                }
            }
            if (cuisines.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = cuisine == null, onClick = { vm.cuisine.value = null }, label = { Text(stringResource(R.string.all)) }) }
                items(cuisines) { c -> FilterChip(selected = cuisine == c, onClick = { vm.cuisine.value = if (cuisine == c) null else c }, label = { Text(c) }) }
            }
            if (list.isEmpty()) EmptyState(
                stringResource(if (tab == RecipeTab.FAVOURITES) R.string.no_favourites else R.string.no_recipes),
                stringResource(if (tab == RecipeTab.FAVOURITES) R.string.no_favourites_body else R.string.no_recipes_body)
            ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.recipe.id }) { s ->
                    SuggestionRow(s, showReasons = tab == RecipeTab.RECOMMENDED,
                        onClick = { onOpenRecipe(s.recipe.id) }, onFavourite = { scope.launch { vm.toggleFavourite(s.recipe) } })
                    Hairline()
                }
            }
        }
    }
}

@Composable
fun SuggestionRow(s: Suggestion, showReasons: Boolean, onClick: () -> Unit, onFavourite: () -> Unit) {
    val colors = LocalStatusColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(s.recipe.name, style = MaterialTheme.typography.titleMedium)
            val meta = listOfNotNull(
                s.recipe.cuisine.takeIf { it.isNotBlank() },
                ((s.recipe.prepMinutes ?: 0) + (s.recipe.cookMinutes ?: 0)).takeIf { it > 0 }?.let { "$it min" },
                s.recipe.servings.let { "$it servings" }
            ).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.excluded) {
                Text(s.exclusionReasons.first(), style = MaterialTheme.typography.bodySmall, color = colors.out, modifier = Modifier.padding(top = 4.dp))
            } else if (s.missing.isEmpty()) {
                Text(stringResource(R.string.have_everything), style = MaterialTheme.typography.bodySmall, color = colors.high, modifier = Modifier.padding(top = 4.dp))
            } else {
                Text(stringResource(R.string.missing_n, s.missing.size, s.missing.take(3).joinToString()), style = MaterialTheme.typography.bodySmall, color = colors.low, modifier = Modifier.padding(top = 4.dp))
            }
            if (showReasons && s.reasons.isNotEmpty()) {
                Text(s.reasons.take(2).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            s.warnings.firstOrNull()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.soon) }
        }
        IconButton(onClick = onFavourite) {
            Icon(if (s.recipe.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, stringResource(R.string.favourite),
                tint = if (s.recipe.isFavourite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
