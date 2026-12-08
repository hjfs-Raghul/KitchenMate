package com.provincy.grocery.data.repository

import androidx.room.withTransaction
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.data.local.SeedData
import com.provincy.grocery.data.local.UserProfile
import com.provincy.grocery.domain.inventory.DefaultCategories

class RecipeRepository(private val db: AppDatabase) {
    private val dao = db.recipeDao()

    val recipes = dao.observeRecipes()
    val allIngredients = dao.observeAllIngredients()
    fun recipe(id: Long) = dao.observeRecipe(id)
    fun ingredients(id: Long) = dao.observeIngredientsOf(id)
    suspend fun ingredientsOnce(id: Long) = dao.ingredientsOf(id)
    suspend fun recipeOnce(id: Long) = dao.recipe(id)

    suspend fun setFavourite(id: Long, fav: Boolean) = dao.setFavourite(id, fav)
    suspend fun deleteUserRecipe(id: Long) = dao.deleteUserRecipe(id)

    /** Creates or replaces a user recipe and its ingredients atomically. Built-in recipes cannot be overwritten. */
    suspend fun save(recipe: Recipe, ingredients: List<RecipeIngredient>): Long = db.withTransaction {
        val id = if (recipe.id == 0L) {
            dao.insertRecipe(recipe.copy(isBuiltIn = false))
        } else {
            val existing = dao.recipe(recipe.id)
            if (existing?.isBuiltIn == true) error("Built-in recipes cannot be edited; duplicate it instead")
            dao.updateRecipe(recipe); dao.deleteIngredientsOf(recipe.id); recipe.id
        }
        dao.insertIngredients(ingredients.map { it.copy(id = 0, recipeId = id) })
        id
    }

    /** Copies any recipe (including built-in ones) into an editable user recipe. */
    suspend fun duplicate(id: Long): Long = db.withTransaction {
        val r = dao.recipe(id) ?: error("Recipe not found")
        val newId = dao.insertRecipe(r.copy(id = 0, name = r.name + " (my version)", isBuiltIn = false, isFavourite = false))
        dao.insertIngredients(dao.ingredientsOf(id).map { it.copy(id = 0, recipeId = newId) })
        newId
    }

    suspend fun seedIfEmpty() = db.withTransaction {
        if (dao.count() > 0) return@withTransaction
        SeedData.recipes.forEach { s ->
            val id = dao.insertRecipe(s.recipe)
            dao.insertIngredients(s.ingredients.map { RecipeIngredient(recipeId = id, name = it.name, family = it.family, amountMilli = it.milli, optional = it.optional) })
        }
    }
}

class FamilyRepository(private val db: AppDatabase) {
    private val dao = db.familyDao()
    private val catalog = db.catalogDao()

    val profile = dao.observeProfile()
    val members = dao.observeMembers()

    suspend fun profileOnce() = dao.profile() ?: UserProfile()
    suspend fun saveProfile(p: UserProfile) = dao.upsertProfile(p.copy(id = 1))
    suspend fun member(id: Long) = dao.member(id)
    suspend fun saveMember(m: FamilyMember) { if (m.id == 0L) dao.insertMember(m) else dao.updateMember(m) }
    suspend fun deleteMember(id: Long) = dao.deleteMember(id)

    suspend fun seedCategoriesIfEmpty() = db.withTransaction {
        if (catalog.categoryCount() > 0) return@withTransaction
        DefaultCategories.all.forEachIndexed { i, c -> catalog.insertCategory(GroceryCategory(name = c.name, isFood = c.isFood, sortOrder = i)) }
    }
}
