package com.provincy.grocery.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.provincy.grocery.R
import com.provincy.grocery.app.KitchenMateApplication
import com.provincy.grocery.app.MainActivity
import com.provincy.grocery.core.logging.DevLog
import com.provincy.grocery.data.repository.AppSettings
import com.provincy.grocery.data.repository.Meal
import com.provincy.grocery.data.repository.minuteFor
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Daily breakfast, lunch and dinner reminders. Each meal is one unique work request that, once it has run,
 * schedules the same meal for the next day. Android may deliver background work a few minutes late.
 */
object MealReminderScheduler {
    const val CHANNEL_ID = "meal_reminders"
    private const val KEY_MEAL = "meal"
    private fun workName(m: Meal) = "kitchenmate_meal_${m.name.lowercase()}"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, context.getString(R.string.meal_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = context.getString(R.string.meal_channel_desc)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    /** (Re)schedules all three meals from the settings, or cancels them when the reminders are off. */
    fun apply(context: Context, s: AppSettings) {
        if (!s.mealRemindersEnabled) { cancelAll(context); return }
        Meal.entries.forEach { scheduleNext(context, it, s.minuteFor(it)) }
    }

    fun scheduleNext(context: Context, meal: Meal, minuteOfDay: Int, fromWorker: Boolean = false) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(minuteOfDay / 60, minuteOfDay % 60)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes().coerceAtLeast(1)
        val request = OneTimeWorkRequestBuilder<MealReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString(KEY_MEAL, meal.name).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(meal),
            // A running worker must not cancel itself by replacing its own work, so it appends the next day instead.
            if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, request
        )
        DevLog.d("MealReminder", "Scheduled ${meal.name} in $delay min")
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        Meal.entries.forEach { wm.cancelUniqueWork(workName(it)) }
    }

    internal fun mealFrom(data: Data): Meal? = data.getString(KEY_MEAL)?.let { runCatching { Meal.valueOf(it) }.getOrNull() }
}

class MealReminderWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val meal = MealReminderScheduler.mealFrom(inputData) ?: return Result.success()
        val container = (ctx.applicationContext as KitchenMateApplication).container
        val s = container.settings.current()
        if (!s.mealRemindersEnabled) return Result.success()
        // Always line up tomorrow's reminder first, so one skipped notification never ends the chain.
        MealReminderScheduler.scheduleNext(ctx, meal, s.minuteFor(meal), fromWorker = true)

        if (!ExpiryScheduler.hasPermission(ctx)) return Result.success()
        // Don't nag if something was already recorded in the last two hours.
        val recent = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(2)
        if (container.cooking.sessions.first().any { it.cookedAt >= recent && !it.reversed }) {
            DevLog.d("MealReminder", "Skipped ${meal.name}: cooking already recorded")
            return Result.success()
        }
        MealReminderScheduler.createChannel(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, MealReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(ctx.getString(R.string.meal_notif_title, meal.label.lowercase()))
            .setContentText(ctx.getString(R.string.meal_notif_text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(100 + meal.ordinal, n) }
        DevLog.d("MealReminder", "Notified ${meal.name}")
        return Result.success()
    }
}
