package com.provincy.grocery.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class Meal(val label: String) { BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner") }

fun AppSettings.minuteFor(meal: Meal): Int = when (meal) {
    Meal.BREAKFAST -> breakfastMinute; Meal.LUNCH -> lunchMinute; Meal.DINNER -> dinnerMinute
}

enum class ThemeMode(val label: String) { LIGHT("Light"), DARK("Dark"), HARVEST("Harvest") }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.HARVEST,
    val onboardingDone: Boolean = false,
    val oldPurchaseMonths: Int = 3,
    val remindersEnabled: Boolean = true,
    val daysBeforeExpiry: Int = 3,
    val daysAfterExpiry: Int = 1,
    val notifyHour: Int = 9,
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val profileName: String = "",
    val developerMode: Boolean = false,
    val notificationPromptShown: Boolean = false,
    val mealRemindersEnabled: Boolean = true,
    /** Minutes after midnight. */
    val breakfastMinute: Int = 8 * 60 + 30,
    val lunchMinute: Int = 13 * 60,
    val dinnerMinute: Int = 20 * 60
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kitchenmate_settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val oldMonths = intPreferencesKey("old_months")
        val reminders = booleanPreferencesKey("reminders")
        val before = intPreferencesKey("days_before")
        val after = intPreferencesKey("days_after")
        val hour = intPreferencesKey("notify_hour")
        val lock = booleanPreferencesKey("lock")
        val bio = booleanPreferencesKey("biometric")
        val profileName = stringPreferencesKey("profile_name")
        val devMode = booleanPreferencesKey("developer_mode")
        val notifPrompt = booleanPreferencesKey("notification_prompt_shown")
        val mealOn = booleanPreferencesKey("meal_reminders")
        val breakfast = intPreferencesKey("meal_breakfast")
        val lunch = intPreferencesKey("meal_lunch")
        val dinner = intPreferencesKey("meal_dinner")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.HARVEST,
            onboardingDone = p[K.onboarding] ?: false,
            oldPurchaseMonths = p[K.oldMonths] ?: 3,
            remindersEnabled = p[K.reminders] ?: true,
            daysBeforeExpiry = p[K.before] ?: 3,
            daysAfterExpiry = p[K.after] ?: 1,
            notifyHour = p[K.hour] ?: 9,
            lockEnabled = p[K.lock] ?: false,
            biometricEnabled = p[K.bio] ?: false,
            profileName = p[K.profileName].orEmpty(),
            developerMode = p[K.devMode] ?: false,
            notificationPromptShown = p[K.notifPrompt] ?: false,
            mealRemindersEnabled = p[K.mealOn] ?: true,
            breakfastMinute = p[K.breakfast] ?: (8 * 60 + 30),
            lunchMinute = p[K.lunch] ?: (13 * 60),
            dinnerMinute = p[K.dinner] ?: (20 * 60)
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(t: ThemeMode) = context.dataStore.edit { it[K.theme] = t.name }
    suspend fun setOnboardingDone(v: Boolean) = context.dataStore.edit { it[K.onboarding] = v }
    suspend fun setOldMonths(v: Int) = context.dataStore.edit { it[K.oldMonths] = v.coerceIn(1, 36) }
    suspend fun setReminders(v: Boolean) = context.dataStore.edit { it[K.reminders] = v }
    suspend fun setDaysBefore(v: Int) = context.dataStore.edit { it[K.before] = v.coerceIn(0, 30) }
    suspend fun setDaysAfter(v: Int) = context.dataStore.edit { it[K.after] = v.coerceIn(0, 30) }
    suspend fun setNotifyHour(v: Int) = context.dataStore.edit { it[K.hour] = v.coerceIn(0, 23) }
    suspend fun clearAll() = context.dataStore.edit { it.clear() }
    suspend fun setProfileName(v: String) = context.dataStore.edit { it[K.profileName] = v.trim().take(60) }
    suspend fun setMealReminders(v: Boolean) = context.dataStore.edit { it[K.mealOn] = v }
    suspend fun setMealMinute(meal: Meal, minute: Int) = context.dataStore.edit {
        val m = minute.coerceIn(0, 24 * 60 - 1)
        when (meal) { Meal.BREAKFAST -> it[K.breakfast] = m; Meal.LUNCH -> it[K.lunch] = m; Meal.DINNER -> it[K.dinner] = m }
    }
    suspend fun setDeveloperMode(v: Boolean) = context.dataStore.edit { it[K.devMode] = v }
    suspend fun setNotificationPromptShown() = context.dataStore.edit { it[K.notifPrompt] = true }
    suspend fun setLock(enabled: Boolean, biometric: Boolean) = context.dataStore.edit {
        it[K.lock] = enabled
        it[K.bio] = enabled && biometric
    }

    /** Preferences included in backups. Lock state is intentionally excluded: the PIN never leaves the device. */
    suspend fun exportMap(): Map<String, String> {
        val s = current()
        return mapOf(
            "theme" to s.theme.name,
            "oldMonths" to s.oldPurchaseMonths.toString(),
            "reminders" to s.remindersEnabled.toString(),
            "daysBefore" to s.daysBeforeExpiry.toString(),
            "daysAfter" to s.daysAfterExpiry.toString(),
            "notifyHour" to s.notifyHour.toString()
        )
    }

    suspend fun importMap(m: Map<String, String>) {
        m["theme"]?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull()?.let { setTheme(it) } }
        m["oldMonths"]?.toIntOrNull()?.let { setOldMonths(it) }
        m["reminders"]?.toBooleanStrictOrNull()?.let { setReminders(it) }
        m["daysBefore"]?.toIntOrNull()?.let { setDaysBefore(it) }
        m["daysAfter"]?.toIntOrNull()?.let { setDaysAfter(it) }
        m["notifyHour"]?.toIntOrNull()?.let { setNotifyHour(it) }
    }
}
