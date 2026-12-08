package com.provincy.grocery.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.provincy.grocery.data.local.BackupDao
import com.provincy.grocery.data.local.CatalogDao
import com.provincy.grocery.data.local.CookingAllocation
import com.provincy.grocery.data.local.CookingDao
import com.provincy.grocery.data.local.CookingIngredient
import com.provincy.grocery.data.local.CookingSession
import com.provincy.grocery.data.local.FamilyDao
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.ItemAlias
import com.provincy.grocery.data.local.NotificationLog
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeDao
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.data.local.ShoppingDao
import com.provincy.grocery.data.local.ShoppingItem
import com.provincy.grocery.data.local.ShoppingListItem
import com.provincy.grocery.data.local.ShoppingRecord
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockDao
import com.provincy.grocery.data.local.StockThreshold
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.UserProfile

@Database(
    entities = [
        UserProfile::class, FamilyMember::class, GroceryCategory::class, GroceryItem::class,
        ItemAlias::class, StockThreshold::class, StockBatch::class, StockTransaction::class,
        Recipe::class, RecipeIngredient::class, CookingSession::class, CookingIngredient::class,
        CookingAllocation::class, ShoppingRecord::class, ShoppingItem::class,
        ShoppingListItem::class, NotificationLog::class
    ],
    version = AppDatabase.VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun stockDao(): StockDao
    abstract fun recipeDao(): RecipeDao
    abstract fun cookingDao(): CookingDao
    abstract fun shoppingDao(): ShoppingDao
    abstract fun familyDao(): FamilyDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val VERSION = 1
        const val NAME = "kitchenmate.db"

        /**
         * Add one explicit Migration per schema bump here. Destructive migration is
         * deliberately NOT enabled, so household data is never wiped by an upgrade.
         * Exported schemas live in app/schemas and should be committed.
         */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
