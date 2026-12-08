package com.provincy.grocery.app

import android.app.Application
import com.provincy.grocery.core.notifications.ExpiryScheduler

class KitchenMateApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ExpiryScheduler.createChannel(this)
        container.appScope.launchIo {
            container.seed()
            val s = container.settings.current()
            if (s.remindersEnabled) ExpiryScheduler.schedule(this@KitchenMateApplication, s.notifyHour)
        }
    }
}
