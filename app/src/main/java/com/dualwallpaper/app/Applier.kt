package com.dualwallpaper.app

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory

object Applier {

    /** Sets the stored wallpaper of [mode] on both Lock screen and Home screen. */
    @Synchronized
    fun apply(context: Context, mode: Mode): Boolean {
        val f = Store.file(context, mode)
        if (!f.exists()) return false
        val bitmap = BitmapFactory.decodeFile(f.absolutePath) ?: return false
        return try {
            WallpaperManager.getInstance(context.applicationContext).setBitmap(
                bitmap,
                null,
                true,
                WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            )
            Store.setLastApplied(context, mode)
            true
        } catch (e: Exception) {
            false
        } finally {
            bitmap.recycle()
        }
    }
}
