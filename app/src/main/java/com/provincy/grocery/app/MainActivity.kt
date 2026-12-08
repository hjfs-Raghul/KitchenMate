package com.provincy.grocery.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.provincy.grocery.feature.KitchenMateRoot
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val container get() = (application as KitchenMateApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            val s = container.settings.current()
            if (savedInstanceState == null) container.lock.initialize(s.lockEnabled)
        }
        setContent { KitchenMateRoot(container, this) }
    }

    override fun onStop() {
        super.onStop()
        container.lock.onStopped()
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { container.lock.onStarted(container.settings.current().lockEnabled) }
    }
}
