package com.provincy.grocery.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.provincy.grocery.core.common.UnitFamily
import kotlinx.serialization.Serializable

enum class AgeCategory(val label: String, val range: String) {
    INFANT("Infant", "0–2"), CHILD("Child", "3–12"), TEENAGER("Teenager", "13–17"),
    ADULT("Adult", "18–59"), SENIOR("Senior", "60+")
}

enum class StockSource(val label: String) {
    MANUAL("Manual"), RECEIPT("Receipt"), OPENING("Opening stock"), CORRECTION("Correction"), PURCHASE("Purchase")
}

enum class TxType(val label: String) {
    OPENING_STOCK("Opening stock"), PURCHASE("Purchase"), COOKING("Cooking"),
    MANUAL_ADDITION("Manual addition"), MANUAL_CORRECTION("Correction"), WASTAGE("Wastage"),
    COOKING_CORRECTION("Cooking undone"), STATUS_MARK("Status marked"), OTHER("Other")
}

@Serializable
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val householdName: String = "",
    val cuisines: String = "",
    val dietary: String = ""
)

@Serializable
@Entity(tableName = "family_member")
data class FamilyMember(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ageCategory: AgeCategory,
    val gender: String = "",
    val foodPreference: String = "",
    val cuisinePreference: String = "",
    val restrictions: String = "",
    val allergies: String = ""
)

@Serializable
@Entity(tableName = "grocery_category")
data class GroceryCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isFood: Boolean = true,
    val sortOrder: Int = 0
)

@Serializable
@Entity(
    tableName = "grocery_item",
    foreignKeys = [ForeignKey(GroceryCategory::class, ["id"], ["categoryId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("categoryId"), Index("name")]
)
data class GroceryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long,
    val family: UnitFamily,
    /** Friendly unit for display and entry; internal maths always uses the family's base unit. */
    val displayUnit: String,
    /** Optional user-defined size of one pack, in milli base units. */
    val packageSizeMilli: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/** Legacy table from before levels were learned from refills. Kept so the schema and old backups stay valid; no longer read. */
@Serializable
@Entity(
    tableName = "stock_threshold",
    foreignKeys = [ForeignKey(GroceryItem::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)]
)
data class StockThreshold(
    @PrimaryKey val itemId: Long,
    val lowMilli: Long,
    val mediumMilli: Long
)

@Serializable
@Entity(
    tableName = "item_alias",
    foreignKeys = [ForeignKey(GroceryItem::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("itemId")]
)
data class ItemAlias(@PrimaryKey val alias: String, val itemId: Long)

@Serializable
@Entity(
    tableName = "stock_batch",
    foreignKeys = [ForeignKey(GroceryItem::class, ["id"], ["itemId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("itemId"), Index("expiryDate"), Index("remainingMilli")]
)
data class StockBatch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val purchaseDate: Long,            // epoch day
    val originalMilli: Long,
    val remainingMilli: Long,
    val expiryDate: Long? = null,      // epoch day, optional
    val priceCents: Long? = null,
    val source: StockSource,
    val shoppingRecordId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "stock_transaction",
    foreignKeys = [ForeignKey(GroceryItem::class, ["id"], ["itemId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("itemId"), Index("batchId"), Index("cookingSessionId"), Index("shoppingRecordId"), Index("timestamp")]
)
data class StockTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val batchId: Long? = null,
    val type: TxType,
    val deltaMilli: Long,
    val family: UnitFamily,
    val timestamp: Long = System.currentTimeMillis(),
    val cookingSessionId: Long? = null,
    val shoppingRecordId: Long? = null,
    val reason: String? = null
)

@Serializable
@Entity(tableName = "recipe", indices = [Index("name"), Index("cuisine")])
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val cuisine: String = "",
    val tags: String = "",
    /** Diet tags used by the recommender: vegetarian, vegan, spicy, contains-egg, ... */
    val dietTags: String = "",
    val servings: Int = 4,
    val instructions: String = "",
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    /** Key of a bundled drawable, if any. Never a network URL. */
    val imageKey: String? = null,
    val isBuiltIn: Boolean = false,
    val isFavourite: Boolean = false
)

@Serializable
@Entity(
    tableName = "recipe_ingredient",
    foreignKeys = [ForeignKey(Recipe::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId")]
)
data class RecipeIngredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val name: String,
    val family: UnitFamily,
    /** Quantity for the recipe's base servings, in milli base units. */
    val amountMilli: Long,
    val optional: Boolean = false
)

@Serializable
@Entity(tableName = "cooking_session", indices = [Index("cookedAt"), Index("recipeId")])
data class CookingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long? = null,
    val title: String,
    val servings: Int,
    val cookedAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val reversed: Boolean = false,
    val reversedAt: Long? = null
)

@Serializable
@Entity(
    tableName = "cooking_ingredient",
    foreignKeys = [ForeignKey(CookingSession::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId"), Index("itemId")]
)
data class CookingIngredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val itemId: Long?,
    val name: String,
    val family: UnitFamily,
    val requestedMilli: Long,
    val usedMilli: Long,
    val shortageMilli: Long = 0
)

@Serializable
@Entity(
    tableName = "cooking_allocation",
    foreignKeys = [
        ForeignKey(CookingIngredient::class, ["id"], ["ingredientId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(StockBatch::class, ["id"], ["batchId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("ingredientId"), Index("batchId")]
)
data class CookingAllocation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ingredientId: Long,
    val batchId: Long,
    val itemId: Long,
    val milli: Long
)

@Serializable
@Entity(tableName = "shopping_record", indices = [Index("purchaseDate")])
data class ShoppingRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shopName: String = "",
    val purchaseDate: Long,
    val totalCents: Long? = null,
    val source: StockSource = StockSource.MANUAL,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "shopping_item",
    foreignKeys = [ForeignKey(ShoppingRecord::class, ["id"], ["recordId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recordId"), Index("itemId")]
)
data class ShoppingItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    val itemId: Long,
    val name: String,
    val family: UnitFamily,
    val qtyMilli: Long,
    val priceCents: Long? = null,
    val expiryDate: Long? = null,
    val batchId: Long? = null
)

@Serializable
@Entity(tableName = "shopping_list_item", indices = [Index("itemId")])
data class ShoppingListItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long? = null,
    val name: String,
    val family: UnitFamily,
    val qtyMilli: Long,
    val checked: Boolean = false,
    val categoryId: Long? = null
)

/** Remembers which expiry notifications were already shown so users are not nagged repeatedly. */
@Serializable
@Entity(tableName = "notification_log", primaryKeys = ["batchId", "kind"])
data class NotificationLog(val batchId: Long, val kind: String, val notifiedAt: Long)
