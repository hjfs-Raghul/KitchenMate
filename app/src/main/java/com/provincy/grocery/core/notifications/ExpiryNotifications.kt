package com.provincy.grocery.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.provincy.grocery.R
import com.provincy.grocery.app.KitchenMateApplication
import com.provincy.grocery.app.MainActivity
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.data.local.NotificationLog
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object ExpiryScheduler {
    private const val WORK_NAME = "kitchenmate_expiry_check"
    const val CHANNEL_ID = "expiry_reminders"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = context.getString(R.string.notif_channel_desc)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    /**
     * Schedules one daily check at the chosen hour. Re-called after boot, time-zone or clock changes
     * (see [TimeChangeReceiver]) so the daily time stays aligned with the device's local time.
     */
    fun schedule(context: Context, hour: Int) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(hour, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes().coerceAtLeast(1)
        val request = PeriodicWorkRequestBuilder<ExpiryCheckWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

/** Each batch is notified at most once per kind (upcoming / expired), so users are never nagged repeatedly. */
class ExpiryCheckWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val container = (ctx.applicationContext as KitchenMateApplication).container
        val s = container.settings.current()
        if (!s.remindersEnabled || !ExpiryScheduler.hasPermission(ctx)) return Result.success()

        val stock = container.database.stockDao()
        val catalog = container.database.catalogDao()
        val today = Dates.today()
        val soon = mutableListOf<String>()
        val expired = mutableListOf<String>()
        for (b in stock.activeBatchesAll()) {
            val exp = b.expiryDate ?: continue
            val name = catalog.item(b.itemId)?.name ?: continue
            when {
                exp >= today && exp - today <= s.daysBeforeExpiry && stock.notificationLog(b.id, "SOON") == null -> {
                    soon += name; stock.logNotification(NotificationLog(b.id, "SOON", System.currentTimeMillis()))
                }
                exp < today && today - exp >= s.daysAfterExpiry && stock.notificationLog(b.id, "EXPIRED") == null -> {
                    expired += name; stock.logNotification(NotificationLog(b.id, "EXPIRED", System.currentTimeMillis()))
                }
            }
        }
        if (soon.isNotEmpty()) notify(1, ctx.getString(R.string.notif_soon_title), soon.distinct().joinToString())
        if (expired.isNotEmpty()) notify(2, ctx.getString(R.string.notif_expired_title), expired.distinct().joinToString())
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        ExpiryScheduler.createChannel(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, ExpiryScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as KitchenMateApplication).container
        val pending = goAsync()
        container.appScope.launchIo {
            try {
                val s = container.settings.current()
                if (s.remindersEnabled) ExpiryScheduler.schedule(context, s.notifyHour)
                MealReminderScheduler.apply(context, s)
            } finally { pending.finish() }
        }
    }
}
