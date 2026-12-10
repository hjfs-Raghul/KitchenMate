package com.provincy.grocery.domain.inventory

import com.provincy.grocery.core.common.UnitFamily

data class CategorySeed(val name: String, val isFood: Boolean)

object DefaultCategories {
    const val GRAINS = "Grains & Pulses"
    const val PRODUCE = "Vegetables & Fruit"
    const val DAIRY = "Dairy & Eggs"
    const val MEAT = "Meat & Fish"
    const val SPICES = "Spices & Essentials"
    const val OILS = "Oils & Sauces"
    const val SNACKS = "Snacks & Beverages"
    const val CLEANING = "Cleaning"
    const val DETERGENT = "Detergents & Laundry"
    const val PERSONAL = "Soap & Personal Care"
    const val OTHER = "Other Household"

    val all = listOf(
        CategorySeed(GRAINS, true), CategorySeed(PRODUCE, true), CategorySeed(DAIRY, true),
        CategorySeed(MEAT, true), CategorySeed(SPICES, true), CategorySeed(OILS, true),
        CategorySeed(SNACKS, true), CategorySeed(CLEANING, false), CategorySeed(DETERGENT, false),
        CategorySeed(PERSONAL, false), CategorySeed(OTHER, false)
    )
}

data class CommonItem(
    val name: String,
    val category: String,
    val family: UnitFamily,
    val aliases: List<String> = emptyList()
)

/**
 * Offline item dictionary: used for onboarding quick-add, recipe-to-pantry matching and
 * receipt parsing. Users' own aliases (learned from receipt corrections) are stored in the database.
 */
object CommonItems {
    private val M = UnitFamily.MASS
    private val V = UnitFamily.VOLUME
    private val C = UnitFamily.COUNT

    val all: List<CommonItem> = listOf(
        CommonItem("Rice", DefaultCategories.GRAINS, M, listOf("basmati", "basmati rice", "raw rice", "ponni rice", "sona masoori", "idli rice")),
        CommonItem("Wheat flour", DefaultCategories.GRAINS, M, listOf("atta", "wheat atta", "chakki atta", "flour")),
        CommonItem("Toor dal", DefaultCategories.GRAINS, M, listOf("tur dal", "toor", "arhar dal", "thuvaram paruppu", "lentils", "dal")),
        CommonItem("Moong dal", DefaultCategories.GRAINS, M, listOf("mung dal", "green gram dal", "paasi paruppu")),
        CommonItem("Chana dal", DefaultCategories.GRAINS, M, listOf("bengal gram", "kadalai paruppu")),
        CommonItem("Urad dal", DefaultCategories.GRAINS, M, listOf("black gram dal", "ulundu")),
        CommonItem("Semolina", DefaultCategories.GRAINS, M, listOf("rava", "sooji", "suji", "rawa")),
        CommonItem("Pasta", DefaultCategories.GRAINS, M, listOf("spaghetti", "penne", "macaroni", "noodles")),
        CommonItem("Bread", DefaultCategories.GRAINS, C, listOf("sandwich bread", "loaf")),
        CommonItem("Sugar", DefaultCategories.SPICES, M, listOf("white sugar", "sugar crystals")),
        CommonItem("Salt", DefaultCategories.SPICES, M, listOf("iodised salt", "table salt", "rock salt")),
        CommonItem("Tea powder", DefaultCategories.SNACKS, M, listOf("tea", "tea leaves", "chai powder")),
        CommonItem("Coffee powder", DefaultCategories.SNACKS, M, listOf("coffee", "filter coffee")),
        CommonItem("Onion", DefaultCategories.PRODUCE, M, listOf("onions", "red onion", "big onion", "small onion", "shallots", "sambar onion")),
        CommonItem("Tomato", DefaultCategories.PRODUCE, M, listOf("tomatoes")),
        CommonItem("Potato", DefaultCategories.PRODUCE, M, listOf("potatoes", "aloo")),
        CommonItem("Carrot", DefaultCategories.PRODUCE, M, listOf("carrots")),
        CommonItem("Green peas", DefaultCategories.PRODUCE, M, listOf("peas", "matar")),
        CommonItem("Cauliflower", DefaultCategories.PRODUCE, M, listOf("gobi", "cauli")),
        CommonItem("Green chilli", DefaultCategories.PRODUCE, M, listOf("green chillies", "chilli", "chillies")),
        CommonItem("Ginger", DefaultCategories.PRODUCE, M, listOf("adrak", "inji")),
        CommonItem("Garlic", DefaultCategories.PRODUCE, M, listOf("lahsun", "poondu")),
        CommonItem("Lemon", DefaultCategories.PRODUCE, C, listOf("lime", "lemons")),
        CommonItem("Coriander leaves", DefaultCategories.PRODUCE, M, listOf("cilantro", "dhania leaves", "kothamalli")),
        CommonItem("Curry leaves", DefaultCategories.PRODUCE, M, listOf("karivepillai", "kadi patta")),
        CommonItem("Banana", DefaultCategories.PRODUCE, C, listOf("bananas")),
        CommonItem("Apple", DefaultCategories.PRODUCE, C, listOf("apples")),
        CommonItem("Milk", DefaultCategories.DAIRY, V, listOf("full cream milk", "toned milk", "pasteurised milk", "doodh")),
        CommonItem("Curd", DefaultCategories.DAIRY, M, listOf("yogurt", "yoghurt", "dahi", "thayir")),
        CommonItem("Butter", DefaultCategories.DAIRY, M, listOf("salted butter", "unsalted butter")),
        CommonItem("Ghee", DefaultCategories.DAIRY, M, listOf("clarified butter")),
        CommonItem("Paneer", DefaultCategories.DAIRY, M, listOf("cottage cheese")),
        CommonItem("Cheese", DefaultCategories.DAIRY, M, listOf("cheddar", "mozzarella", "cheese slices")),
        CommonItem("Eggs", DefaultCategories.DAIRY, C, listOf("egg", "hen eggs", "farm eggs")),
        CommonItem("Chicken", DefaultCategories.MEAT, M, listOf("broiler chicken", "chicken curry cut")),
        CommonItem("Fish", DefaultCategories.MEAT, M, listOf("seer fish", "tilapia", "sardine")),
        CommonItem("Prawns", DefaultCategories.MEAT, M, listOf("shrimp", "shrimps")),
        CommonItem("Mutton", DefaultCategories.MEAT, M, listOf("goat meat", "lamb")),
        CommonItem("Turmeric powder", DefaultCategories.SPICES, M, listOf("haldi", "turmeric", "manjal")),
        CommonItem("Chilli powder", DefaultCategories.SPICES, M, listOf("red chilli powder", "mirchi powder")),
        CommonItem("Coriander powder", DefaultCategories.SPICES, M, listOf("dhania powder", "malli powder")),
        CommonItem("Cumin seeds", DefaultCategories.SPICES, M, listOf("jeera", "cumin", "seeragam")),
        CommonItem("Mustard seeds", DefaultCategories.SPICES, M, listOf("mustard", "rai", "kadugu")),
        CommonItem("Garam masala", DefaultCategories.SPICES, M, listOf("masala powder")),
        CommonItem("Black pepper", DefaultCategories.SPICES, M, listOf("pepper", "milagu")),
        CommonItem("Tamarind", DefaultCategories.SPICES, M, listOf("imli", "puli")),
        CommonItem("Cooking oil", DefaultCategories.OILS, V, listOf("sunflower oil", "refined oil", "vegetable oil", "groundnut oil", "oil")),
        CommonItem("Coconut oil", DefaultCategories.OILS, V, listOf("coconut oil")),
        CommonItem("Tomato ketchup", DefaultCategories.OILS, M, listOf("ketchup", "tomato sauce")),
        CommonItem("Soy sauce", DefaultCategories.OILS, V, listOf("soya sauce")),
        CommonItem("Coconut", DefaultCategories.PRODUCE, C, listOf("fresh coconut", "thengai")),
        CommonItem("Biscuits", DefaultCategories.SNACKS, C, listOf("biscuit", "cookies")),
        CommonItem("Dish wash liquid", DefaultCategories.CLEANING, V, listOf("dishwash", "dish wash gel", "vim", "dishwashing liquid")),
        CommonItem("Floor cleaner", DefaultCategories.CLEANING, V, listOf("lizol", "phenyl")),
        CommonItem("Toilet cleaner", DefaultCategories.CLEANING, V, listOf("harpic")),
        CommonItem("Washing powder", DefaultCategories.DETERGENT, M, listOf("detergent", "detergent powder", "surf", "ariel", "tide")),
        CommonItem("Liquid detergent", DefaultCategories.DETERGENT, V, listOf("laundry liquid")),
        CommonItem("Bathing soap", DefaultCategories.PERSONAL, C, listOf("soap", "bath soap")),
        CommonItem("Shampoo", DefaultCategories.PERSONAL, V, listOf("hair shampoo")),
        CommonItem("Toothpaste", DefaultCategories.PERSONAL, M, listOf("tooth paste")),
        CommonItem("Hand wash", DefaultCategories.PERSONAL, V, listOf("handwash", "hand soap")),
        CommonItem("Toilet paper", DefaultCategories.OTHER, C, listOf("tissue roll", "toilet roll")),
        CommonItem("Garbage bags", DefaultCategories.OTHER, C, listOf("trash bags", "bin liners"))
    )

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** Finds the dictionary entry whose name or alias best matches the text. */
    fun find(text: String): CommonItem? {
        val t = norm(text)
        if (t.isEmpty()) return null
        all.firstOrNull { norm(it.name) == t || it.aliases.any { a -> norm(a) == t } }?.let { return it }
        return all.filter { c -> (listOf(c.name) + c.aliases).any { n -> val nn = norm(n); nn.length >= 3 && containsWord(t, nn) } }
            .maxByOrNull { c -> (listOf(c.name) + c.aliases).filter { containsWord(t, norm(it)) }.maxOf { it.length } }
    }

    private fun containsWord(haystack: String, needle: String): Boolean =
        " $haystack ".contains(" $needle ") || " $haystack ".contains(" ${needle}s ")
}

/** Matches free text (recipe ingredient or receipt line) to the household's pantry items. */
object ItemMatcher {
    /** Words that turn one product into another ("coconut" is not "coconut oil"), so they must match on both sides. */
    private val PRODUCT_WORDS = setOf(
        "oil", "powder", "flour", "paste", "sauce", "milk", "juice", "cream", "butter", "ghee", "seed", "masala", "vinegar",
        "syrup", "curd", "yogurt", "yoghurt", "cheese", "stock", "essence", "extract", "leaf", "chutney", "pickle", "bread", "biscuit"
    )

    /** Strong enough to use without asking. Weaker (partial) matches are shown to the user to confirm. */
    const val CONFIDENT = 80

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun singular(w: String): String = when {
        w == "leaves" -> "leaf"
        w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
        w.length > 4 && w.endsWith("oes") -> w.dropLast(2)
        w.length > 4 && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes")) -> w.dropLast(2)
        w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") -> w.dropLast(1)
        else -> w
    }

    private fun tokens(text: String): Set<String> = norm(text).split(' ').filter { it.isNotEmpty() }.map(::singular).toSet()

    /** Same product, ignoring capitals, word order and plurals: "Chickens" == "chicken". */
    fun sameProduct(a: String, b: String): Boolean = tokens(a).let { it.isNotEmpty() && it == tokens(b) }

    data class Candidate(val itemId: Long, val score: Int)

    /**
     * All plausible pantry items, best first. Scores: 100 exact name, 95 learned alias, 90 same words (plurals and order ignored),
     * 80 same dictionary entry, below 80 partial (all words of the shorter name appear in the longer one, and any extra
     * words are not product words such as oil or powder).
     */
    fun candidates(text: String, items: List<com.provincy.grocery.data.local.GroceryItem>, userAliases: Map<String, Long> = emptyMap()): List<Candidate> {
        val t = norm(text)
        if (t.isEmpty()) return emptyList()
        val wanted = tokens(text)
        val scores = mutableMapOf<Long, Int>()
        fun bump(id: Long, score: Int) { if (score > (scores[id] ?: 0)) scores[id] = score }
        userAliases[t]?.let { id -> if (items.any { it.id == id }) bump(id, 95) }
        // Dictionary matches count only when the whole text is a known name or alias ("Tur dal" = "Toor dal"), not a loose word hit.
        fun exact(x: String): CommonItem? = CommonItems.find(x)?.takeIf { c -> (listOf(c.name) + c.aliases).any { norm(it) == norm(x) } }
        val common = exact(text)
        for (item in items) {
            val n = norm(item.name)
            val have = tokens(item.name)
            if (n.isEmpty()) continue
            when {
                n == t -> bump(item.id, 100)
                have == wanted -> bump(item.id, 90)
                common != null && exact(item.name)?.name == common.name -> bump(item.id, 80)
                else -> {
                    val small = if (have.size <= wanted.size) have else wanted
                    val big = if (have.size <= wanted.size) wanted else have
                    if (small.isNotEmpty() && big.containsAll(small)) {
                        val extra = big - small
                        if (extra.none { it in PRODUCT_WORDS }) bump(item.id, 60 - extra.size)
                    }
                }
            }
        }
        return scores.entries.sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key }).map { Candidate(it.key, it.value) }
    }

    /** The single best candidate, or null when nothing matches. */
    fun match(text: String, items: List<com.provincy.grocery.data.local.GroceryItem>, userAliases: Map<String, Long> = emptyMap()): Long? =
        candidates(text, items, userAliases).firstOrNull()?.itemId
}
