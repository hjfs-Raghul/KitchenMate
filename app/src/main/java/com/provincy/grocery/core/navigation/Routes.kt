package com.provincy.grocery.core.navigation

object Routes {
    const val HOME = "home"
    const val PANTRY = "pantry"
    const val COOK = "cook"
    const val SHOPPING = "shopping"

    const val ITEM = "item/{id}"
    fun item(id: Long) = "item/$id"
    const val ITEM_EDIT = "itemEdit/{id}"
    fun itemEdit(id: Long) = "itemEdit/$id"

    const val RECIPE = "recipe/{id}"
    fun recipe(id: Long) = "recipe/$id"
    const val RECIPE_EDIT = "recipeEdit/{id}"
    fun recipeEdit(id: Long) = "recipeEdit/$id"

    /** recipeId 0 = custom dish without a recipe. */
    const val COOK_SESSION = "cookSession/{recipeId}"
    fun cookSession(recipeId: Long) = "cookSession/$recipeId"
    const val COOK_DONE = "cookDone/{sessionId}"
    fun cookDone(sessionId: Long) = "cookDone/$sessionId"
    const val COOK_DETAILS = "cookDetails/{sessionId}"
    fun cookDetails(sessionId: Long) = "cookDetails/$sessionId"

    const val COOK_EDIT = "cookEdit/{sessionId}"
    fun cookEdit(sessionId: Long) = "cookEdit/$sessionId"

    const val RECEIPT_SCAN = "receiptScan"
    const val PURCHASE_REVIEW = "purchaseReview"

    const val HISTORY_COOKING = "history/cooking"
    const val HISTORY_SHOPPING = "history/shopping"
    const val HISTORY_STOCK = "history/stock"

    const val FAMILY = "family"
    const val MEMBER_EDIT = "memberEdit/{id}"
    fun memberEdit(id: Long) = "memberEdit/$id"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"
    const val SEARCH = "search"
    const val BULK_ADD = "bulkAdd"

    val tabs = listOf(HOME, PANTRY, COOK, SHOPPING)
}
