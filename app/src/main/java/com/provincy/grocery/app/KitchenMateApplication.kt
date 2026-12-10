package com.provincy.grocery.app

import android.app.Application
import com.provincy.grocery.core.logging.DevLog
import com.provincy.grocery.core.notifications.ExpiryScheduler
import com.provincy.grocery.core.notifications.MealReminderScheduler

class KitchenMateApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        DevLog.init(this)
        container = AppContainer(this)
        ExpiryScheduler.createChannel(this)
        container.appScope.launchIo {
            container.seed()
            val s = container.settings.current()
            DevLog.enabled = s.developerMode
            DevLog.d("App", "Started, version ${BuildConfigInfo.version(this@KitchenMateApplication)}")
            if (s.remindersEnabled) ExpiryScheduler.schedule(this@KitchenMateApplication, s.notifyHour)
            MealReminderScheduler.apply(this@KitchenMateApplication, s)
        }
    }
}

private object BuildConfigInfo {
    fun version(app: Application): String = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
}
