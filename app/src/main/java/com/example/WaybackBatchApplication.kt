package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class WaybackBatchApplication : Application() {

    val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        createBatchNotificationChannel()
    }

    private fun createBatchNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_BATCH_PROGRESS,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            enableLights(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_BATCH_PROGRESS = "wayback_batch_progress"
    }
}
