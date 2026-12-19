package com.dualwallpaper.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the watcher after reboot and after an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Store.isEnabled(context)) {
            ThemeWatcherService.start(context)
        }
    }
}
