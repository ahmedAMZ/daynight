package com.dualwallpaper.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dualwallpaper.app.ui.DualWallpaperTheme
import com.dualwallpaper.app.ui.ImportDialog

/**
 * Receives an image shared from a gallery app ("Share" or "Set as") and lets the user
 * choose if it becomes the Light wallpaper, the Dark wallpaper or both.
 */
class ImportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = extractUri(intent)
        if (uri == null) {
            Toast.makeText(this, R.string.import_failed, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        setContent {
            DualWallpaperTheme {
                ImportDialog(uri = uri, onFinish = { finish() })
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractUri(intent: Intent): Uri? {
        val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        }
        if (stream != null) return stream
        if (intent.data != null) return intent.data
        val clip = intent.clipData
        return if (clip != null && clip.itemCount > 0) clip.getItemAt(0).uri else null
    }
}
