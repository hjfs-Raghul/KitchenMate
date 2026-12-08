package com.provincy.grocery.feature.recipes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.csvList
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.data.local.RecipeIngredient
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun RecipeDetailScreen(
    container: AppContainer, recipeId: Long, onBack: () -> Unit,
    onCook: (Long) -> Unit, onEdit: (Long) -> Unit
) {
    val recipe by container.recipes.recipe(recipeId).collectAsStateWithLifecycle(null)
    val ingredients by container.recipes.ingredients(recipeId).collectAsStateWithLifecycle(emptyList())
    val suggestion by remember(recipeId) { suggestionsFlow(container).map { l -> l.firstOrNull { it.recipe.id == recipeId } } }
        .collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val colors = LocalStatusColors.current
    val r = recipe

    KmScaffold(
        title = r?.name.orEmpty(), onBack = onBack,
        actions = {
            if (r != null) {
                IconButton(onClick = { scope.launch { container.recipes.setFavourite(r.id, !r.isFavourite) } }) {
                    Icon(if (r.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, stringResource(R.string.favourite))
                }
                if (!r.isBuiltIn) IconButton(onClick = { onEdit(r.id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
            }
        }
    ) { pad ->
        if (r == null) return@KmScaffold
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            val meta = listOfNotNull(
                r.cuisine.takeIf { it.isNotBlank() }, r.prepMinutes?.let { "Prep $it min" }, r.cookMinutes?.let { "Cook $it min" }, "${r.servings} servings"
            ).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            if (r.tags.isNotBlank() || r.dietTags.isNotBlank()) {
                Text((r.tags.csvList() + r.dietTags.csvList()).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }

            suggestion?.let { s ->
                if (s.excluded) {
                    SectionTitle(stringResource(R.string.not_suitable))
                    s.exclusionReasons.forEach { Text(it, color = colors.out, style = MaterialTheme.typography.bodyMedium) }
                }
                s.warnings.forEach { Text(it, color = colors.soon, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp)) }
                if (s.missing.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.missing_ingredients))
                    Text(s.missing.joinToString(), style = MaterialTheme.typography.bodyMedium, color = colors.low)
                }
            }

            SectionTitle(stringResource(R.string.ingredients))
            ingredients.forEach { i -> IngredientLine(i); Hairline() }

            SectionTitle(stringResource(R.string.method))
            Text(r.instructions.ifBlank { stringResource(R.string.no_method) }, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.dietary_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))

            Button(onClick = { onCook(r.id) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(stringResource(R.string.start_cooking)) }
            if (r.isBuiltIn) {
                OutlinedButton(onClick = { scope.launch { onEdit(container.recipes.duplicate(r.id)) } }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.make_my_version)) }
            } else {
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete_recipe)) }
            }
            Row(Modifier.padding(bottom = 24.dp)) {}
        }
    }

    if (confirmDelete && r != null) ConfirmDialog(
        title = stringResource(R.string.delete_recipe), text = stringResource(R.string.delete_recipe_body),
        confirmLabel = stringResource(R.string.delete), onDismiss = { confirmDelete = false },
        onConfirm = { scope.launch { container.recipes.deleteUserRecipe(r.id); onBack() } }
    )
}

@Composable
private fun IngredientLine(i: RecipeIngredient) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(i.name + if (i.optional) " (optional)" else "", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(Qty.format(i.amountMilli, i.family), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
