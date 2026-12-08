package com.provincy.grocery.data.local

import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily

/** Original recipes written for KitchenMate. No external content or images are used. */
object SeedData {
    data class SeedIngredient(val name: String, val family: UnitFamily, val milli: Long, val optional: Boolean = false)
    data class SeedRecipe(val recipe: Recipe, val ingredients: List<SeedIngredient>)

    private fun g(name: String, grams: Number, opt: Boolean = false) = SeedIngredient(name, UnitFamily.MASS, Qty.toMilli(grams.toDouble(), QtyUnit.G), opt)
    private fun ml(name: String, v: Number, opt: Boolean = false) = SeedIngredient(name, UnitFamily.VOLUME, Qty.toMilli(v.toDouble(), QtyUnit.ML), opt)
    private fun pc(name: String, v: Number, opt: Boolean = false) = SeedIngredient(name, UnitFamily.COUNT, Qty.toMilli(v.toDouble(), QtyUnit.PIECE), opt)

    private fun r(
        name: String, desc: String, cuisine: String, tags: String, diet: String, servings: Int,
        prep: Int, cook: Int, steps: String, vararg ings: SeedIngredient
    ) = SeedRecipe(
        Recipe(name = name, description = desc, cuisine = cuisine, tags = tags, dietTags = diet, servings = servings,
            instructions = steps.trimIndent(), prepMinutes = prep, cookMinutes = cook, isBuiltIn = true),
        ings.toList()
    )

    val recipes: List<SeedRecipe> = listOf(
        r("Dal Tadka", "Everyday lentils finished with a sizzling spice tempering.", "Indian", "Main,Comfort", "vegetarian,vegan", 4, 10, 25,
            """
            Rinse the dal and pressure cook with turmeric and water until soft.
            Mash lightly and add salt.
            Heat oil, crackle cumin, then fry garlic, chilli and chopped onion until golden.
            Add tomato and chilli powder, cook until soft, then stir into the dal.
            Simmer a few minutes and finish with coriander leaves.
            """,
            g("Toor dal", 200), g("Onion", 100), g("Tomato", 150), g("Garlic", 10), g("Turmeric powder", 2), g("Cumin seeds", 3),
            g("Chilli powder", 3), ml("Cooking oil", 20), g("Salt", 5), g("Coriander leaves", 10, true)),
        r("Vegetable Pulao", "A fragrant one-pot rice with mixed vegetables.", "Indian", "Main,One-pot", "vegetarian", 4, 15, 25,
            """
            Wash and soak the rice for 15 minutes.
            Heat ghee, add whole spices if you have them, then onion and ginger.
            Add chopped carrot and peas and sauté briefly.
            Add rice and water (about 1.5 times the rice), salt, and cook covered until fluffy.
            Rest for 5 minutes before serving.
            """,
            g("Rice", 300), g("Onion", 100), g("Carrot", 100), g("Green peas", 80), g("Ginger", 10), g("Ghee", 20), g("Salt", 5), g("Garam masala", 3, true)),
        r("Tomato Rice", "Tangy, quick rice that works well for lunch boxes.", "Indian", "Main,Quick", "vegetarian,vegan,spicy", 3, 10, 20,
            """
            Cook rice separately and let it cool.
            Heat oil, splutter mustard seeds, then add onion and green chilli.
            Add chopped tomato, chilli powder and salt; cook down to a thick masala.
            Fold in the rice gently and finish with coriander leaves.
            """,
            g("Rice", 250), g("Tomato", 250), g("Onion", 100), g("Green chilli", 10), g("Mustard seeds", 3), g("Chilli powder", 3), ml("Cooking oil", 25), g("Salt", 5), g("Coriander leaves", 10, true)),
        r("Lemon Rice", "Light, zesty rice with a crunchy tempering.", "Indian", "Main,Quick", "vegetarian,vegan", 3, 5, 15,
            """
            Spread cooked rice on a plate to cool.
            Heat oil and splutter mustard seeds; add curry leaves, chilli and a pinch of turmeric.
            Switch off the heat, add lemon juice and salt, then toss with the rice.
            """,
            g("Rice", 250), pc("Lemon", 1), g("Mustard seeds", 3), g("Curry leaves", 5), g("Turmeric powder", 1), g("Green chilli", 5), ml("Cooking oil", 20), g("Salt", 4)),
        r("Egg Curry", "Boiled eggs simmered in an onion-tomato gravy.", "Indian", "Main", "contains-egg,spicy", 4, 10, 25,
            """
            Boil the eggs, peel and set aside.
            Fry onion in oil until golden, add ginger-garlic, tomato and spices.
            Cook until the oil separates, add a cup of water and salt.
            Add the eggs and simmer for 8 minutes.
            """,
            pc("Eggs", 6), g("Onion", 150), g("Tomato", 200), g("Ginger", 10), g("Garlic", 10), g("Chilli powder", 4), g("Turmeric powder", 2), g("Coriander powder", 5), ml("Cooking oil", 30), g("Salt", 5)),
        r("Chicken Curry", "Home-style chicken in a spiced onion gravy.", "Indian", "Main,Non-veg", "contains-meat,spicy", 4, 20, 35,
            """
            Marinate chicken with curd, turmeric and salt for 15 minutes.
            Fry onion until deep golden; add ginger-garlic and tomato.
            Add chilli and coriander powder; cook until oil separates.
            Add chicken and a little water, cover and cook until tender.
            Finish with garam masala.
            """,
            g("Chicken", 600), g("Onion", 200), g("Tomato", 200), g("Curd", 60), g("Ginger", 10), g("Garlic", 10), g("Chilli powder", 5), g("Coriander powder", 8), g("Turmeric powder", 2), g("Garam masala", 3), ml("Cooking oil", 40), g("Salt", 6)),
        r("Aloo Gobi", "Dry potato and cauliflower sauté with warm spices.", "Indian", "Side,Main", "vegetarian,vegan", 4, 15, 25,
            """
            Heat oil and crackle cumin seeds.
            Add onion and cook until soft, then turmeric, chilli and coriander powders.
            Add potato and cauliflower pieces with salt and a splash of water.
            Cover and cook on low heat until tender, stirring occasionally.
            """,
            g("Potato", 250), g("Cauliflower", 300), g("Onion", 100), g("Cumin seeds", 3), g("Turmeric powder", 2), g("Chilli powder", 3), g("Coriander powder", 4), ml("Cooking oil", 25), g("Salt", 5)),
        r("Upma", "Soft, savoury semolina porridge for a quick breakfast.", "Indian", "Breakfast,Quick", "vegetarian,vegan", 3, 5, 15,
            """
            Dry roast the semolina until fragrant and set aside.
            Heat oil, splutter mustard seeds, add onion, chilli, ginger and curry leaves.
            Add hot water and salt, bring to a boil.
            Pour in the semolina while stirring, cover and cook for 3 minutes.
            """,
            g("Semolina", 150), g("Onion", 80), g("Green chilli", 5), g("Ginger", 5), g("Mustard seeds", 2), g("Curry leaves", 3, true), ml("Cooking oil", 20), g("Salt", 4)),
        r("Masala Omelette", "A fast breakfast omelette with onion, chilli and tomato.", "Indian", "Breakfast,Quick", "contains-egg", 2, 5, 5,
            """
            Whisk the eggs with salt, onion, tomato, chilli and coriander.
            Heat oil in a pan and pour in the mixture.
            Cook until set, fold and serve hot.
            """,
            pc("Eggs", 3), g("Onion", 40), g("Tomato", 40), g("Green chilli", 3), ml("Cooking oil", 10), g("Salt", 2), g("Coriander leaves", 5, true)),
        r("Tomato Pasta", "Simple pasta in a garlicky tomato sauce.", "Italian", "Main,Quick", "vegetarian", 2, 10, 20,
            """
            Boil the pasta in salted water until just tender; reserve a cup of the water.
            Sauté garlic in oil, add chopped tomato and cook down to a sauce.
            Season with salt and pepper, toss in the pasta, loosening with pasta water.
            Top with cheese if you like.
            """,
            g("Pasta", 200), g("Tomato", 300), g("Garlic", 8), ml("Cooking oil", 20), g("Salt", 5), g("Black pepper", 1), g("Cheese", 30, true)),
        r("Vegetable Fried Rice", "A weeknight fried rice using whatever vegetables you have.", "Chinese", "Main,Quick", "vegetarian,vegan", 3, 10, 12,
            """
            Use cold, cooked rice so the grains stay separate.
            Heat oil on high, stir-fry garlic, then carrot and onion for 2 minutes.
            Add the rice, soy sauce, salt and pepper and toss until hot.
            """,
            g("Rice", 250), g("Carrot", 80), g("Onion", 80), g("Garlic", 8), ml("Soy sauce", 20), ml("Cooking oil", 20), g("Black pepper", 1), g("Salt", 3)),
        r("Curd Rice", "Cooling rice and yoghurt with a gentle tempering.", "Indian", "Main,Comfort,Quick", "vegetarian", 2, 5, 5,
            """
            Mash cooked rice while warm, then let it cool.
            Mix in curd and a little milk and salt.
            Temper mustard seeds and curry leaves in oil and pour over.
            """,
            g("Rice", 150), g("Curd", 200), ml("Milk", 60), g("Mustard seeds", 2), g("Curry leaves", 3, true), ml("Cooking oil", 10), g("Salt", 3))
    )
}
