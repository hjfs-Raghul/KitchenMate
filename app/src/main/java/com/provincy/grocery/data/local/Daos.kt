package com.provincy.grocery.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM grocery_category ORDER BY sortOrder, name")
    fun observeCategories(): Flow<List<GroceryCategory>>

    @Query("SELECT COUNT(*) FROM grocery_category")
    suspend fun categoryCount(): Int

    @Insert suspend fun insertCategory(c: GroceryCategory): Long

    @Query("SELECT * FROM grocery_item WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun observeItems(): Flow<List<GroceryItem>>

    @Query("SELECT * FROM grocery_item WHERE archived = 0")
    suspend fun items(): List<GroceryItem>

    @Query("SELECT * FROM grocery_item WHERE id = :id")
    suspend fun item(id: Long): GroceryItem?

    @Insert suspend fun insertItem(i: GroceryItem): Long
    @Update suspend fun updateItem(i: GroceryItem)

    @Query("SELECT * FROM stock_threshold")
    fun observeThresholds(): Flow<List<StockThreshold>>

    @Query("SELECT * FROM stock_threshold WHERE itemId = :itemId")
    suspend fun threshold(itemId: Long): StockThreshold?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThreshold(t: StockThreshold)

    @Query("SELECT * FROM item_alias")
    suspend fun aliases(): List<ItemAlias>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlias(a: ItemAlias)

    // Used when two items are merged: every reference moves to the surviving item.
    @Query("UPDATE stock_batch SET itemId = :to WHERE itemId = :from") suspend fun moveBatches(from: Long, to: Long)
    @Query("UPDATE stock_transaction SET itemId = :to WHERE itemId = :from") suspend fun moveTransactions(from: Long, to: Long)
    @Query("UPDATE cooking_ingredient SET itemId = :to WHERE itemId = :from") suspend fun moveCookingIngredients(from: Long, to: Long)
    @Query("UPDATE cooking_allocation SET itemId = :to WHERE itemId = :from") suspend fun moveAllocations(from: Long, to: Long)
    @Query("UPDATE shopping_item SET itemId = :to WHERE itemId = :from") suspend fun moveShoppingItems(from: Long, to: Long)
    @Query("UPDATE shopping_list_item SET itemId = :to WHERE itemId = :from") suspend fun moveListItems(from: Long, to: Long)
    @Query("UPDATE item_alias SET itemId = :to WHERE itemId = :from") suspend fun moveAliases(from: Long, to: Long)
}

@Dao
interface StockDao {
    @Insert suspend fun insertBatch(b: StockBatch): Long
    @Update suspend fun updateBatch(b: StockBatch)
    @Insert suspend fun insertTx(t: StockTransaction): Long

    @Query("SELECT * FROM stock_batch WHERE id = :id")
    suspend fun batch(id: Long): StockBatch?

    @Query("SELECT * FROM stock_batch WHERE itemId = :itemId AND remainingMilli > 0")
    suspend fun activeBatches(itemId: Long): List<StockBatch>

    @Query("SELECT * FROM stock_batch WHERE itemId = :itemId ORDER BY purchaseDate DESC, id DESC")
    fun observeBatches(itemId: Long): Flow<List<StockBatch>>

    @Query("SELECT * FROM stock_batch WHERE remainingMilli > 0")
    fun observeActiveBatches(): Flow<List<StockBatch>>

    @Query("SELECT * FROM stock_batch WHERE remainingMilli > 0")
    suspend fun activeBatchesAll(): List<StockBatch>

    @Query("SELECT * FROM stock_transaction ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeTransactions(limit: Int): Flow<List<StockTransaction>>

    @Query("SELECT * FROM stock_transaction ORDER BY id")
    fun observeAllTransactions(): Flow<List<StockTransaction>>

    @Query("SELECT * FROM stock_transaction WHERE itemId = :itemId ORDER BY timestamp DESC, id DESC")
    fun observeTransactionsFor(itemId: Long): Flow<List<StockTransaction>>

    @Query("SELECT * FROM notification_log WHERE batchId = :batchId AND kind = :kind")
    suspend fun notificationLog(batchId: Long, kind: String): NotificationLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun logNotification(n: NotificationLog)
}

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipe ORDER BY name COLLATE NOCASE")
    fun observeRecipes(): Flow<List<Recipe>>

    @Query("SELECT * FROM recipe_ingredient")
    fun observeAllIngredients(): Flow<List<RecipeIngredient>>

    @Query("SELECT * FROM recipe WHERE id = :id")
    suspend fun recipe(id: Long): Recipe?

    @Query("SELECT * FROM recipe WHERE id = :id")
    fun observeRecipe(id: Long): Flow<Recipe?>

    @Query("SELECT * FROM recipe_ingredient WHERE recipeId = :id ORDER BY id")
    suspend fun ingredientsOf(id: Long): List<RecipeIngredient>

    @Query("SELECT * FROM recipe_ingredient WHERE recipeId = :id ORDER BY id")
    fun observeIngredientsOf(id: Long): Flow<List<RecipeIngredient>>

    @Query("SELECT COUNT(*) FROM recipe") suspend fun count(): Int
    @Insert suspend fun insertRecipe(r: Recipe): Long
    @Update suspend fun updateRecipe(r: Recipe)
    @Insert suspend fun insertIngredients(list: List<RecipeIngredient>)
    @Query("DELETE FROM recipe_ingredient WHERE recipeId = :id") suspend fun deleteIngredientsOf(id: Long)
    @Query("DELETE FROM recipe WHERE id = :id AND isBuiltIn = 0") suspend fun deleteUserRecipe(id: Long)
    @Query("UPDATE recipe SET isFavourite = :fav WHERE id = :id") suspend fun setFavourite(id: Long, fav: Boolean)
    @Query("SELECT COUNT(*) FROM recipe WHERE LOWER(name) = LOWER(:name)") suspend fun countByName(name: String): Int
    @Query("DELETE FROM recipe WHERE isBuiltIn = 1 AND isFavourite = 0 AND id NOT IN (SELECT recipeId FROM cooking_session WHERE recipeId IS NOT NULL)")
    suspend fun deleteUnusedBuiltIns()
}

@Dao
interface CookingDao {
    @Insert suspend fun insertSession(s: CookingSession): Long
    @Update suspend fun updateSession(s: CookingSession)
    @Insert suspend fun insertIngredient(i: CookingIngredient): Long
    @Insert suspend fun insertAllocation(a: CookingAllocation): Long
    @Update suspend fun updateIngredient(i: CookingIngredient)
    @Update suspend fun updateAllocation(a: CookingAllocation)
    @Query("DELETE FROM cooking_allocation WHERE id = :id") suspend fun deleteAllocation(id: Long)
    @Query("DELETE FROM cooking_session WHERE id = :id") suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM cooking_session WHERE id = :id")
    suspend fun session(id: Long): CookingSession?

    @Query("SELECT * FROM cooking_session WHERE id = :id")
    fun observeSession(id: Long): Flow<CookingSession?>

    @Query("SELECT * FROM cooking_session ORDER BY cookedAt DESC")
    fun observeSessions(): Flow<List<CookingSession>>

    @Query("SELECT * FROM cooking_ingredient")
    fun observeAllIngredients(): Flow<List<CookingIngredient>>

    @Query("SELECT * FROM cooking_ingredient WHERE sessionId = :id ORDER BY id")
    suspend fun ingredients(id: Long): List<CookingIngredient>

    @Query("SELECT * FROM cooking_ingredient WHERE sessionId = :id ORDER BY id")
    fun observeIngredients(id: Long): Flow<List<CookingIngredient>>

    @Query("SELECT * FROM cooking_allocation WHERE ingredientId = :ingredientId")
    suspend fun allocations(ingredientId: Long): List<CookingAllocation>
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_list_item ORDER BY checked, name COLLATE NOCASE")
    fun observeList(): Flow<List<ShoppingListItem>>

    @Insert suspend fun insertListItem(i: ShoppingListItem): Long
    @Update suspend fun updateListItem(i: ShoppingListItem)
    @Query("DELETE FROM shopping_list_item WHERE id = :id") suspend fun deleteListItem(id: Long)
    @Query("DELETE FROM shopping_list_item WHERE checked = 1") suspend fun deleteChecked()
    @Query("DELETE FROM shopping_list_item WHERE itemId = :itemId") suspend fun deleteListItemsForItem(itemId: Long)

    @Insert suspend fun insertRecord(r: ShoppingRecord): Long
    @Update suspend fun updateRecord(r: ShoppingRecord)
    @Insert suspend fun insertShoppingItem(i: ShoppingItem): Long
    @Update suspend fun updateShoppingItem(i: ShoppingItem)

    @Query("SELECT * FROM shopping_record ORDER BY purchaseDate DESC, id DESC")
    fun observeRecords(): Flow<List<ShoppingRecord>>

    @Query("SELECT * FROM shopping_item")
    fun observeShoppingItems(): Flow<List<ShoppingItem>>
}

@Dao
interface FamilyDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfile?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun profile(): UserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(p: UserProfile)

    @Query("SELECT * FROM family_member ORDER BY id")
    fun observeMembers(): Flow<List<FamilyMember>>

    @Query("SELECT * FROM family_member WHERE id = :id")
    suspend fun member(id: Long): FamilyMember?

    @Insert suspend fun insertMember(m: FamilyMember): Long
    @Update suspend fun updateMember(m: FamilyMember)
    @Query("DELETE FROM family_member WHERE id = :id") suspend fun deleteMember(id: Long)
}

/** Whole-table access used only by the backup/restore engine. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM user_profile") suspend fun profiles(): List<UserProfile>
    @Query("SELECT * FROM family_member") suspend fun members(): List<FamilyMember>
    @Query("SELECT * FROM grocery_category") suspend fun categories(): List<GroceryCategory>
    @Query("SELECT * FROM grocery_item") suspend fun items(): List<GroceryItem>
    @Query("SELECT * FROM item_alias") suspend fun aliases(): List<ItemAlias>
    @Query("SELECT * FROM stock_threshold") suspend fun thresholds(): List<StockThreshold>
    @Query("SELECT * FROM stock_batch") suspend fun batches(): List<StockBatch>
    @Query("SELECT * FROM stock_transaction") suspend fun transactions(): List<StockTransaction>
    @Query("SELECT * FROM recipe") suspend fun recipes(): List<Recipe>
    @Query("SELECT * FROM recipe_ingredient") suspend fun recipeIngredients(): List<RecipeIngredient>
    @Query("SELECT * FROM cooking_session") suspend fun sessions(): List<CookingSession>
    @Query("SELECT * FROM cooking_ingredient") suspend fun cookingIngredients(): List<CookingIngredient>
    @Query("SELECT * FROM cooking_allocation") suspend fun allocations(): List<CookingAllocation>
    @Query("SELECT * FROM shopping_record") suspend fun records(): List<ShoppingRecord>
    @Query("SELECT * FROM shopping_item") suspend fun shoppingItems(): List<ShoppingItem>
    @Query("SELECT * FROM shopping_list_item") suspend fun listItems(): List<ShoppingListItem>
    @Query("SELECT * FROM notification_log") suspend fun notificationLogs(): List<NotificationLog>

    @Insert suspend fun putProfiles(l: List<UserProfile>)
    @Insert suspend fun putMembers(l: List<FamilyMember>)
    @Insert suspend fun putCategories(l: List<GroceryCategory>)
    @Insert suspend fun putItems(l: List<GroceryItem>)
    @Insert suspend fun putAliases(l: List<ItemAlias>)
    @Insert suspend fun putThresholds(l: List<StockThreshold>)
    @Insert suspend fun putBatches(l: List<StockBatch>)
    @Insert suspend fun putTransactions(l: List<StockTransaction>)
    @Insert suspend fun putRecipes(l: List<Recipe>)
    @Insert suspend fun putRecipeIngredients(l: List<RecipeIngredient>)
    @Insert suspend fun putSessions(l: List<CookingSession>)
    @Insert suspend fun putCookingIngredients(l: List<CookingIngredient>)
    @Insert suspend fun putAllocations(l: List<CookingAllocation>)
    @Insert suspend fun putRecords(l: List<ShoppingRecord>)
    @Insert suspend fun putShoppingItems(l: List<ShoppingItem>)
    @Insert suspend fun putListItems(l: List<ShoppingListItem>)
    @Insert suspend fun putNotificationLogs(l: List<NotificationLog>)

    // Delete children before parents so foreign keys hold during the transaction.
    @Query("DELETE FROM notification_log") suspend fun clearNotificationLogs()
    @Query("DELETE FROM cooking_allocation") suspend fun clearAllocations()
    @Query("DELETE FROM cooking_ingredient") suspend fun clearCookingIngredients()
    @Query("DELETE FROM cooking_session") suspend fun clearSessions()
    @Query("DELETE FROM shopping_item") suspend fun clearShoppingItems()
    @Query("DELETE FROM shopping_list_item") suspend fun clearListItems()
    @Query("DELETE FROM stock_transaction") suspend fun clearTransactions()
    @Query("DELETE FROM stock_batch") suspend fun clearBatches()
    @Query("DELETE FROM shopping_record") suspend fun clearRecords()
    @Query("DELETE FROM recipe_ingredient") suspend fun clearRecipeIngredients()
    @Query("DELETE FROM recipe") suspend fun clearRecipes()
    @Query("DELETE FROM stock_threshold") suspend fun clearThresholds()
    @Query("DELETE FROM item_alias") suspend fun clearAliases()
    @Query("DELETE FROM grocery_item") suspend fun clearItems()
    @Query("DELETE FROM grocery_category") suspend fun clearCategories()
    @Query("DELETE FROM family_member") suspend fun clearMembers()
    @Query("DELETE FROM user_profile") suspend fun clearProfiles()
}
