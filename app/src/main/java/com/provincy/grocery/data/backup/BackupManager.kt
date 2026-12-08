package com.provincy.grocery.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.data.local.CookingAllocation
import com.provincy.grocery.data.local.CookingIngredient
import com.provincy.grocery.data.local.CookingSession
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.data.local.GroceryItem
import com.provincy.grocery.data.local.ItemAlias
import com.provincy.grocery.data.local.NotificationLog
import com.provincy.grocery.data.local.Recipe
import com.provincy.grocery.data.local.RecipeIngredient
import com.provincy.grocery.data.local.ShoppingItem
import com.provincy.grocery.data.local.ShoppingListItem
import com.provincy.grocery.data.local.ShoppingRecord
import com.provincy.grocery.data.local.StockBatch
import com.provincy.grocery.data.local.StockThreshold
import com.provincy.grocery.data.local.StockTransaction
import com.provincy.grocery.data.local.UserProfile
import com.provincy.grocery.data.repository.SettingsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BackupData(
    val profiles: List<UserProfile> = emptyList(),
    val members: List<FamilyMember> = emptyList(),
    val categories: List<GroceryCategory> = emptyList(),
    val items: List<GroceryItem> = emptyList(),
    val aliases: List<ItemAlias> = emptyList(),
    val thresholds: List<StockThreshold> = emptyList(),
    val batches: List<StockBatch> = emptyList(),
    val transactions: List<StockTransaction> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val recipeIngredients: List<RecipeIngredient> = emptyList(),
    val sessions: List<CookingSession> = emptyList(),
    val cookingIngredients: List<CookingIngredient> = emptyList(),
    val allocations: List<CookingAllocation> = emptyList(),
    val records: List<ShoppingRecord> = emptyList(),
    val shoppingItems: List<ShoppingItem> = emptyList(),
    val listItems: List<ShoppingListItem> = emptyList(),
    val notificationLogs: List<NotificationLog> = emptyList()
)

@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int,
    val schemaVersion: Int,
    val createdAt: Long,
    val appVersion: String,
    val settings: Map<String, String>,
    val data: BackupData
) {
    companion object {
        const val FORMAT = "kitchenmate-backup"
        const val CURRENT_VERSION = 1
    }
}

sealed interface RestoreResult {
    data class Success(val itemCount: Int, val batchCount: Int) : RestoreResult
    data class Failure(val message: String) : RestoreResult
}

/**
 * Versioned JSON backup via the Storage Access Framework.
 * Restore is staged: the file is fully parsed and validated in memory first, a safety snapshot of the
 * current data is written, and then the swap runs in ONE database transaction. Any failure rolls it back,
 * so a working database is never left half-overwritten.
 * Recipes reference only bundled image keys (never files), so no image reference can break after restore.
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val appVersion: String
) {
    private val dao = db.backupDao()
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun build(): BackupFile = db.withTransaction {
        BackupFile(
            version = BackupFile.CURRENT_VERSION, schemaVersion = AppDatabase.VERSION, createdAt = System.currentTimeMillis(),
            appVersion = appVersion, settings = settings.exportMap(),
            data = BackupData(
                dao.profiles(), dao.members(), dao.categories(), dao.items(), dao.aliases(), dao.thresholds(),
                dao.batches(), dao.transactions(), dao.recipes(), dao.recipeIngredients(), dao.sessions(),
                dao.cookingIngredients(), dao.allocations(), dao.records(), dao.shoppingItems(), dao.listItems(), dao.notificationLogs()
            )
        )
    }

    suspend fun export(target: Uri) {
        val text = json.encodeToString(BackupFile.serializer(), build())
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("Could not open the destination file")
    }

    suspend fun restore(source: Uri): RestoreResult {
        val text = try {
            context.contentResolver.openInputStream(source)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: return RestoreResult.Failure("Could not open the selected file")
        } catch (e: Exception) { return RestoreResult.Failure("Could not read the selected file") }

        val file = try { json.decodeFromString(BackupFile.serializer(), text) }
        catch (e: Exception) { return RestoreResult.Failure("This is not a valid KitchenMate backup, or the file is corrupt") }

        BackupValidator.validate(file)?.let { return RestoreResult.Failure(it) }

        return try {
            writeSafetySnapshot()
            db.withTransaction { replaceAll(file.data) }
            settings.importMap(file.settings)
            RestoreResult.Success(file.data.items.size, file.data.batches.size)
        } catch (e: Exception) {
            RestoreResult.Failure("Restore failed and your existing data was left unchanged: ${e.message ?: "unknown error"}")
        }
    }

    private suspend fun replaceAll(d: BackupData) {
        dao.clearNotificationLogs(); dao.clearAllocations(); dao.clearCookingIngredients(); dao.clearSessions()
        dao.clearShoppingItems(); dao.clearListItems(); dao.clearTransactions(); dao.clearBatches(); dao.clearRecords()
        dao.clearRecipeIngredients(); dao.clearRecipes(); dao.clearThresholds(); dao.clearAliases(); dao.clearItems()
        dao.clearCategories(); dao.clearMembers(); dao.clearProfiles()

        dao.putProfiles(d.profiles); dao.putMembers(d.members); dao.putCategories(d.categories); dao.putItems(d.items)
        dao.putAliases(d.aliases); dao.putThresholds(d.thresholds); dao.putBatches(d.batches); dao.putTransactions(d.transactions)
        dao.putRecipes(d.recipes); dao.putRecipeIngredients(d.recipeIngredients); dao.putSessions(d.sessions)
        dao.putCookingIngredients(d.cookingIngredients); dao.putAllocations(d.allocations); dao.putRecords(d.records)
        dao.putShoppingItems(d.shoppingItems); dao.putListItems(d.listItems); dao.putNotificationLogs(d.notificationLogs)
    }

    /** Keeps the latest pre-restore snapshot inside the app's private storage as a recovery point. */
    private suspend fun writeSafetySnapshot() {
        val dir = File(context.filesDir, "snapshots").apply { mkdirs() }
        File(dir, "pre_restore_latest.json").writeText(json.encodeToString(BackupFile.serializer(), build()))
    }

}

/** Pure structural checks on a parsed backup. Runs before anything is written, so a bad file never touches live data. */
object BackupValidator {
    /** Returns an error message, or null when the backup is acceptable. */
    fun validate(f: BackupFile): String? {
        if (f.format != BackupFile.FORMAT) return "This file is not a KitchenMate backup"
        if (f.version > BackupFile.CURRENT_VERSION) return "This backup was made by a newer version of the app (format ${f.version}). Please update KitchenMate."
        if (f.version < 1) return "Unsupported backup version"
        val d = f.data
        fun dup(name: String, ids: List<Long>): String? = if (ids.size != ids.toSet().size) "Backup contains duplicate $name records" else null
        dup("category", d.categories.map { it.id })?.let { return it }
        dup("item", d.items.map { it.id })?.let { return it }
        dup("batch", d.batches.map { it.id })?.let { return it }
        dup("transaction", d.transactions.map { it.id })?.let { return it }
        dup("recipe", d.recipes.map { it.id })?.let { return it }
        dup("session", d.sessions.map { it.id })?.let { return it }

        val cats = d.categories.map { it.id }.toSet()
        val items = d.items.map { it.id }.toSet()
        val batches = d.batches.map { it.id }.toSet()
        val recipes = d.recipes.map { it.id }.toSet()
        val sessions = d.sessions.map { it.id }.toSet()
        val ings = d.cookingIngredients.map { it.id }.toSet()
        val records = d.records.map { it.id }.toSet()

        if (d.items.any { it.categoryId !in cats }) return "Backup is inconsistent: an item refers to a missing category"
        if (d.batches.any { it.itemId !in items }) return "Backup is inconsistent: a stock batch refers to a missing item"
        if (d.batches.any { it.remainingMilli < 0 || it.remainingMilli > it.originalMilli }) return "Backup contains invalid stock quantities"
        if (d.transactions.any { it.itemId !in items }) return "Backup is inconsistent: a stock transaction refers to a missing item"
        if (d.thresholds.any { it.itemId !in items }) return "Backup is inconsistent: a threshold refers to a missing item"
        if (d.aliases.any { it.itemId !in items }) return "Backup is inconsistent: an alias refers to a missing item"
        if (d.recipeIngredients.any { it.recipeId !in recipes }) return "Backup is inconsistent: a recipe ingredient refers to a missing recipe"
        if (d.cookingIngredients.any { it.sessionId !in sessions }) return "Backup is inconsistent: a cooking record is missing its session"
        if (d.allocations.any { it.ingredientId !in ings || it.batchId !in batches }) return "Backup is inconsistent: a batch allocation is broken"
        if (d.shoppingItems.any { it.recordId !in records }) return "Backup is inconsistent: a shopping row is missing its record"
        return null
    }
}
