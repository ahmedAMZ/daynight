package com.dualwallpaper.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dualwallpaper.app.ui.App
import com.dualwallpaper.app.ui.DualWallpaperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Store.isEnabled(this)) {
            ThemeWatcherService.start(this)
        }
        setContent {
            DualWallpaperTheme {
                App()
            }
        }
    }
}
