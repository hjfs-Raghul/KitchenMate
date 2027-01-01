package com.provincy.grocery.app

import android.content.Context
import com.provincy.grocery.core.database.AppDatabase
import com.provincy.grocery.core.logging.DevLog
import com.provincy.grocery.core.notifications.ExpiryScheduler
import com.provincy.grocery.core.notifications.MealReminderScheduler
import com.provincy.grocery.core.ocr.ReceiptOcr
import com.provincy.grocery.core.security.LockController
import com.provincy.grocery.core.security.PinManager
import com.provincy.grocery.data.backup.BackupManager
import com.provincy.grocery.data.repository.CookingRepository
import com.provincy.grocery.data.repository.FamilyRepository
import com.provincy.grocery.data.repository.InventoryRepository
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.RecipeRepository
import com.provincy.grocery.data.repository.SettingsRepository
import com.provincy.grocery.data.repository.ShoppingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class AppScope {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    fun launchIo(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)
}

/** Manual dependency injection: one place that wires the database, repositories and services. */
class AppContainer(val context: Context) {
    val appScope = AppScope()
    /** Set by Home to open the Pantry already filtered (for example to Limited). The Pantry takes it once and clears it. */
    val pantryStatusRequest = kotlinx.coroutines.flow.MutableStateFlow<com.provincy.grocery.domain.inventory.StockStatus?>(null)
    val database: AppDatabase = AppDatabase.create(context)
    val settings = SettingsRepository(context)
    val inventory = InventoryRepository(database, settings)
    val cooking = CookingRepository(database)
    val shopping = ShoppingRepository(database, inventory)
    val recipes = RecipeRepository(database)
    val family = FamilyRepository(database)
    val pins = PinManager(context)
    val lock = LockController(pins)
    val ocr by lazy { ReceiptOcr(context) }
    val backup = BackupManager(context, database, settings, appVersion = "1.0.0")

    /** Hand-over between the receipt scanner and the purchase review screen. */
    val pendingPurchase = MutableStateFlow<PurchaseDraft?>(null)

    /**
     * Wipes everything (pantry, recipes, history, family, settings, PIN, log) and returns the app to first-run state.
     * Settings are cleared last-but-one so the root screen switches to onboarding once the data is gone.
     */
    suspend fun resetAll() {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        pins.clear()
        lock.initialize(false)
        ExpiryScheduler.cancel(context)
        MealReminderScheduler.cancelAll(context)
        DevLog.enabled = false
        DevLog.clear()
        seed()
        settings.clearAll()
        // Defaults are back on after the clear, so line the reminders up again.
        val defaults = settings.current()
        if (defaults.remindersEnabled) ExpiryScheduler.schedule(context, defaults.notifyHour)
        MealReminderScheduler.apply(context, defaults)
    }

    suspend fun seed() {
        family.seedCategoriesIfEmpty()
        recipes.removeUnusedBuiltIns()
    }
}
