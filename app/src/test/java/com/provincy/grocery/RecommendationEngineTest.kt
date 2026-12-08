package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.local.AgeCategory
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.domain.inventory.StockEngine
import com.provincy.grocery.domain.recommendations.RecommendationEngine
import com.provincy.grocery.domain.recommendations.RecommendationInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val today = 100L

    private fun ing(recipeId: Long, name: String, grams: Long = 100) =
        RecipeIngredient(recipeId = recipeId, name = name, family = UnitFamily.MASS, amountMilli = grams * T.G)

    private fun stockOf(vararg names: String, grams: Long = 5000) = names.mapIndexed { i, n ->
        val item = T.item(i + 1L, n)
        StockEngine.summarize(item, null, null, listOf(T.batch(i + 1L, item.id, grams * T.G)), today, 3, 3)
    }

    private fun input(
        recipes: List<Recipe>, ings: List<RecipeIngredient>, stock: List<com.provincy.grocery.domain.inventory.ItemStock>,
        members: List<FamilyMember> = emptyList(), cuisines: List<String> = emptyList(), diet: List<String> = emptyList(),
        cooked: List<Long> = emptyList()
    ) = RecommendationInput(recipes, ings, stock.map { it.item }, stock, members, cuisines, diet, cooked)

    private val dal = Recipe(id = 1, name = "Dal", cuisine = "Indian")
    private val curry = Recipe(id = 2, name = "Chicken Curry", cuisine = "Indian")

    @Test fun allergyIsAHardExclusion() {
        val member = FamilyMember(name = "Asha", ageCategory = AgeCategory.CHILD, allergies = "peanut")
        val r = Recipe(id = 5, name = "Satay")
        val result = RecommendationEngine.recommend(
            input(listOf(r), listOf(ing(5, "Peanut butter")), stockOf("Peanut butter"), members = listOf(member))
        ).single()
        assertTrue(result.excluded)
        assertTrue(result.exclusionReasons.first().contains("Asha"))
        assertTrue(result.score < 0)
    }

    @Test fun householdVegetarianExcludesMeatRecipes() {
        val out = RecommendationEngine.recommend(
            input(listOf(dal, curry), listOf(ing(1, "Toor dal"), ing(2, "Chicken")), stockOf("Toor dal", "Chicken"), diet = listOf("Vegetarian"))
        )
        assertEquals(listOf(false, true), out.map { it.excluded }) // suitable recipe ranks first
        assertEquals("Dal", out.first().recipe.name)
    }

    @Test fun memberRestrictionExcludes() {
        val member = FamilyMember(name = "Ravi", ageCategory = AgeCategory.ADULT, restrictions = "Vegan")
        val r = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Curd")), stockOf("Curd"), members = listOf(member))).single()
        assertTrue(r.excluded)
    }

    @Test fun excludedRecipesAreFlaggedNotDropped() {
        val member = FamilyMember(name = "Asha", ageCategory = AgeCategory.ADULT, allergies = "egg")
        val out = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Eggs")), stockOf("Eggs"), members = listOf(member)))
        assertEquals(1, out.size)
        assertTrue(out.single().excluded)
    }

    @Test fun fullyAvailableRecipeExplainsWhy() {
        val r = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Toor dal"), ing(1, "Onion")), stockOf("Toor dal", "Onion"))).single()
        assertFalse(r.excluded)
        assertTrue(r.missing.isEmpty())
        assertEquals(1.0, r.availability, 0.0001)
        assertTrue(r.reasons.contains("You have everything needed"))
    }

    @Test fun missingIngredientsAreListed() {
        val r = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Toor dal"), ing(1, "Tomato")), stockOf("Toor dal"))).single()
        assertEquals(listOf("Tomato"), r.missing)
        assertEquals(0.5, r.availability, 0.0001)
    }

    @Test fun insufficientQuantityCountsAsMissing() {
        val r = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Toor dal", grams = 500)), stockOf("Toor dal", grams = 100))).single()
        assertEquals(listOf("Toor dal"), r.missing)
    }

    @Test fun optionalIngredientsDoNotBlockARecipe() {
        val optional = RecipeIngredient(recipeId = 1, name = "Coriander leaves", family = UnitFamily.MASS, amountMilli = 10 * T.G, optional = true)
        val r = RecommendationEngine.recommend(input(listOf(dal), listOf(ing(1, "Toor dal"), optional), stockOf("Toor dal"))).single()
        assertTrue(r.missing.isEmpty())
    }

    @Test fun favouritesAndPreferredCuisineRankHigher() {
        val plain = Recipe(id = 1, name = "A", cuisine = "Thai")
        val liked = Recipe(id = 2, name = "B", cuisine = "Indian", isFavourite = true)
        val out = RecommendationEngine.recommend(
            input(listOf(plain, liked), listOf(ing(1, "Rice"), ing(2, "Rice")), stockOf("Rice"), cuisines = listOf("Indian"))
        )
        assertEquals("B", out.first().recipe.name)
        assertTrue(out.first().reasons.any { it.contains("Marked as a favourite") })
        assertTrue(out.first().reasons.any { it.contains("preferred cuisine") })
    }

    @Test fun recentlyCookedRecipesAreSlightlyDeprioritised() {
        val a = Recipe(id = 1, name = "A", cuisine = "X")
        val b = Recipe(id = 2, name = "B", cuisine = "X")
        val ings = listOf(ing(1, "Rice"), ing(2, "Rice"))
        val out = RecommendationEngine.recommend(input(listOf(a, b), ings, stockOf("Rice"), cooked = listOf(1L)))
        assertEquals("B", out.first().recipe.name)
    }

    @Test fun infantAndSpicyProducesAWarningNotAnExclusion() {
        val baby = FamilyMember(name = "Mini", ageCategory = AgeCategory.INFANT)
        val spicy = Recipe(id = 1, name = "Spicy", dietTags = "spicy")
        val r = RecommendationEngine.recommend(input(listOf(spicy), listOf(ing(1, "Rice")), stockOf("Rice"), members = listOf(baby))).single()
        assertFalse(r.excluded)
        assertTrue(r.warnings.any { it.contains("Mini") })
    }
}
