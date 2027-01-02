package com.provincy.grocery.feature.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.csvList
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.domain.recommendations.RecommendationEngine
import com.provincy.grocery.domain.recommendations.RecommendationInput
import com.provincy.grocery.domain.recommendations.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

enum class RecipeTab(val label: String) { RECOMMENDED("For you"), ALL("All"), FAVOURITES("Favourites") }

/** Builds ranked suggestions from live pantry, family, favourites and cooking history. */
fun suggestionsFlow(c: AppContainer): Flow<List<Suggestion>> {
    val base = combine(c.recipes.recipes, c.recipes.allIngredients, c.inventory.observeStock()) { r, i, s -> Triple(r, i, s) }
    val people = combine(c.family.members, c.family.profile, c.cooking.sessions) { m, p, s -> Triple(m, p, s) }
    return combine(base, people) { (recipes, ings, stock), (members, profile, sessions) ->
        RecommendationEngine.recommend(
            RecommendationInput(
                recipes = recipes, ingredients = ings, items = stock.map { it.item }, stock = stock, members = members,
                householdCuisines = profile?.cuisines?.csvList().orEmpty(), householdDietary = profile?.dietary?.csvList().orEmpty(),
                cookedRecipeIds = sessions.filter { !it.reversed }.mapNotNull { it.recipeId }
            )
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)  // ranking runs off the main thread
}

class RecipesViewModel(private val c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val cuisine = MutableStateFlow<String?>(null)
    val tab = MutableStateFlow(RecipeTab.RECOMMENDED)

    private val all = suggestionsFlow(c).asState(viewModelScope, emptyList())

    val cuisines = c.recipes.recipes.let { f -> flow { f.collect { list -> emit(list.map { it.cuisine }.filter { it.isNotBlank() }.distinct().sorted()) } } }
        .asState(viewModelScope, emptyList())

    val visible = combine(all, query, cuisine, tab) { list, q, cu, t ->
        list.filter { s ->
            (q.isBlank() || s.recipe.name.contains(q.trim(), true) || s.recipe.tags.contains(q.trim(), true)) &&
                (cu == null || s.recipe.cuisine == cu) &&
                (t != RecipeTab.FAVOURITES || s.recipe.isFavourite)
        }.let { filtered ->
            when (t) {
                RecipeTab.RECOMMENDED -> filtered.filter { !it.excluded }
                RecipeTab.ALL -> filtered.sortedBy { it.recipe.name.lowercase() }
                RecipeTab.FAVOURITES -> filtered.sortedBy { it.recipe.name.lowercase() }
            }
        }
    }.asState(viewModelScope, emptyList())

    suspend fun toggleFavourite(r: Recipe) = c.recipes.setFavourite(r.id, !r.isFavourite)
}
