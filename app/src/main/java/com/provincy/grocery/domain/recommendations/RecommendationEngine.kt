package com.provincy.grocery.domain.recommendations

import com.provincy.grocery.core.common.csvList
import com.provincy.grocery.data.local.AgeCategory
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.domain.inventory.ItemMatcher
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.StockStatus

/** Fixed dietary options offered in the UI. Each maps to ingredient keywords that must not appear. */
object DietRules {
    val options = listOf("Vegetarian", "Vegan", "Eggetarian", "Gluten-free", "Dairy-free", "No pork", "No beef", "Halal")

    private val meat = listOf("chicken", "mutton", "lamb", "beef", "pork", "bacon", "ham", "fish", "prawn", "shrimp", "crab", "meat", "sausage", "salami")
    private val dairy = listOf("milk", "curd", "yogurt", "yoghurt", "ghee", "paneer", "butter", "cheese", "cream", "khoa", "whey")
    private val egg = listOf("egg")
    private val gluten = listOf("wheat", "atta", "maida", "bread", "pasta", "noodle", "semolina", "rava", "sooji", "barley", "chapati", "roti", "flour")

    fun forbidden(restriction: String): List<String> = when (restriction.trim().lowercase()) {
        "vegetarian" -> meat + egg
        "eggetarian" -> meat
        "vegan" -> meat + egg + dairy + listOf("honey")
        "gluten-free" -> gluten
        "dairy-free" -> dairy
        "no pork" -> listOf("pork", "bacon", "ham", "sausage")
        "no beef" -> listOf("beef")
        "halal" -> listOf("pork", "bacon", "ham", "wine", "beer", "rum", "alcohol")
        else -> listOf(restriction.trim().lowercase())
    }
}

object AllergenRules {
    /** Expands common allergens to the words they appear as in ingredient lists. */
    fun keywords(allergy: String): List<String> {
        val a = allergy.trim().lowercase()
        return when {
            a.isEmpty() -> emptyList()
            a in listOf("peanut", "peanuts", "groundnut") -> listOf("peanut", "groundnut")
            a in listOf("nut", "nuts", "tree nuts", "tree nut") -> listOf("almond", "cashew", "walnut", "pistachio", "hazelnut", "nut")
            a in listOf("dairy", "milk", "lactose") -> listOf("milk", "curd", "yogurt", "yoghurt", "ghee", "paneer", "butter", "cheese", "cream")
            a in listOf("egg", "eggs") -> listOf("egg")
            a in listOf("shellfish", "seafood") -> listOf("prawn", "shrimp", "crab", "lobster", "squid", "fish")
            a == "fish" -> listOf("fish")
            a in listOf("gluten", "wheat") -> listOf("wheat", "atta", "maida", "bread", "pasta", "noodle", "semolina", "rava", "flour")
            a in listOf("soy", "soya") -> listOf("soy", "soya", "tofu")
            a in listOf("sesame", "gingelly") -> listOf("sesame", "gingelly", "til")
            a == "mustard" -> listOf("mustard")
            else -> listOf(a)
        }
    }
}

data class RecipeIngredientStatus(
    val ingredient: RecipeIngredient,
    val itemId: Long?,
    val have: Boolean,
    val enough: Boolean
)

data class Suggestion(
    val recipe: Recipe,
    val excluded: Boolean,
    val exclusionReasons: List<String>,
    val warnings: List<String>,
    val reasons: List<String>,
    val missing: List<String>,
    val availability: Double,
    val score: Double
)

data class RecommendationInput(
    val recipes: List<Recipe>,
    val ingredients: List<RecipeIngredient>,
    val items: List<GroceryItem>,
    val stock: List<ItemStock>,
    val members: List<FamilyMember>,
    val householdCuisines: List<String>,
    val householdDietary: List<String>,
    val cookedRecipeIds: List<Long>,          // one entry per past cooking session (newest first)
    val aliases: Map<String, Long> = emptyMap()
)

/**
 * Offline, rule-based recommender. Allergies and dietary restrictions are HARD exclusions:
 * excluded recipes are returned flagged (not silently dropped) so the UI can show why.
 * Nothing here claims medical or nutritional safety.
 */
object RecommendationEngine {

    fun recommend(input: RecommendationInput): List<Suggestion> {
        val byRecipe = input.ingredients.groupBy { it.recipeId }
        val stockById = input.stock.associateBy { it.item.id }
        val cookCount = input.cookedRecipeIds.groupingBy { it }.eachCount()
        val recentlyCooked = input.cookedRecipeIds.take(3).toSet()
        val householdDiet = input.householdDietary
        val cuisinePrefs = (input.householdCuisines + input.members.flatMap { it.cuisinePreference.csvList() }).map { it.lowercase() }.toSet()

        return input.recipes.map { r ->
            val ings = byRecipe[r.id].orEmpty()
            val exclusion = mutableListOf<String>()
            val warnings = mutableListOf<String>()
            checkSafety(r, ings, input.members, householdDiet, exclusion, warnings)

            val statuses = ings.map { ing -> status(ing, input, stockById) }
            val needed = statuses.filter { !it.ingredient.optional }
            val availability = if (needed.isEmpty()) 1.0 else needed.count { it.enough }.toDouble() / needed.size
            val missing = needed.filter { !it.enough }.map { it.ingredient.name }

            val reasons = mutableListOf<String>()
            var score = availability * 60
            if (missing.isEmpty() && needed.isNotEmpty()) reasons += "You have everything needed"
            else if (availability >= 0.7) reasons += "Most ingredients available"
            if (r.cuisine.lowercase() in cuisinePrefs) { score += 15; reasons += "Matches preferred cuisine (${r.cuisine})" }
            if (r.isFavourite) { score += 10; reasons += "Marked as a favourite" }
            val times = cookCount[r.id] ?: 0
            if (times > 0) { score += minOf(times, 3) * 2.0; reasons += "You have cooked this before" }
            if (r.id in recentlyCooked) { score -= 12; reasons += "Cooked recently" }
            val lowUsed = statuses.filter { st -> st.itemId?.let { stockById[it]?.status } in listOf(StockStatus.LIMITED) }
            if (lowUsed.isNotEmpty()) { score -= 5; warnings += "Uses ingredients running low: " + lowUsed.joinToString { it.ingredient.name } }

            Suggestion(r, exclusion.isNotEmpty(), exclusion, warnings, reasons, missing, availability, if (exclusion.isNotEmpty()) -1000.0 else score)
        }.sortedByDescending { it.score }
    }

    private fun status(ing: RecipeIngredient, input: RecommendationInput, stockById: Map<Long, ItemStock>): RecipeIngredientStatus {
        val id = ItemMatcher.match(ing.name, input.items, input.aliases)
        val s = id?.let { stockById[it] }
        val have = s != null && s.totalMilli > 0
        // Quantities are compared only when units are compatible; otherwise "present" counts as enough.
        val enough = have && (s!!.item.family != ing.family || s.totalMilli >= ing.amountMilli)
        return RecipeIngredientStatus(ing, id, have, enough)
    }

    private fun checkSafety(
        r: Recipe, ings: List<RecipeIngredient>, members: List<FamilyMember>, householdDiet: List<String>,
        exclusion: MutableList<String>, warnings: MutableList<String>
    ) {
        val names = ings.map { it.name.lowercase() }
        fun hit(words: List<String>): String? = names.firstOrNull { n -> words.any { w -> n.contains(w) } }
        val tags = r.dietTags.csvList().map { it.lowercase() }

        // Household-level restrictions
        householdDiet.forEach { rule ->
            hit(DietRules.forbidden(rule))?.let { exclusion += "Not $rule: contains $it" }
        }
        members.forEach { m ->
            m.restrictions.csvList().forEach { rule ->
                hit(DietRules.forbidden(rule))?.let { exclusion += "${m.name} follows '$rule': contains $it" }
            }
            m.allergies.csvList().forEach { allergy ->
                hit(AllergenRules.keywords(allergy))?.let { exclusion += "${m.name} is allergic to $allergy: contains $it" }
            }
            when (m.ageCategory) {
                AgeCategory.INFANT -> {
                    if (names.any { it.contains("honey") }) warnings += "Contains honey, which is not suitable for infants (${m.name})"
                    if ("spicy" in tags) warnings += "Spicy dish; consider a milder portion for ${m.name}"
                }
                AgeCategory.CHILD -> if ("spicy" in tags) warnings += "Spicy dish; consider a milder portion for ${m.name}"
                AgeCategory.SENIOR -> if ("fried" in tags) warnings += "Fried dish; ${m.name} may prefer a lighter option"
                else -> Unit
            }
        }
    }
}
