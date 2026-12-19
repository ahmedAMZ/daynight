package com.dualwallpaper.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Idle foreground service. It holds no wake lock and schedules no alarms: it only wakes up
 * when the system reports a configuration change, so it does not affect deep sleep.
 */
class ThemeWatcherService : Service() {

    private lateinit var executor: ExecutorService

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val pending: BroadcastReceiver.PendingResult? = goAsync()
            try {
                executor.execute {
                    try {
                        applyIfNeeded(null)
                    } finally {
                        pending?.finish()
                    }
                }
            } catch (e: Exception) {
                pending?.finish()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        executor = Executors.newSingleThreadExecutor()
        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        request(null)
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        request(newConfig)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try {
            unregisterReceiver(receiver)
        } catch (e: Exception) {
            // already unregistered
        }
        executor.shutdown()
        super.onDestroy()
    }

    private fun request(config: Configuration?) {
        try {
            executor.execute { applyIfNeeded(config) }
        } catch (e: Exception) {
            // executor already shut down
        }
    }

    private fun applyIfNeeded(config: Configuration?) {
        val ctx = applicationContext
        if (!Store.isEnabled(ctx)) return
        // our live wallpaper is showing: leave it alone (it has its own sky colors)
        if (SkyStore.isActive(ctx)) return
        val mode = Store.currentMode(config ?: resources.configuration)
        if (Store.lastApplied(ctx) == mode.key) return
        Applier.apply(ctx, mode)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel),
            NotificationManager.IMPORTANCE_MIN
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "theme_watcher"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ThemeWatcherService::class.java)
                )
            } catch (e: Exception) {
                // background start not allowed right now
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ThemeWatcherService::class.java))
        }
    }
}
