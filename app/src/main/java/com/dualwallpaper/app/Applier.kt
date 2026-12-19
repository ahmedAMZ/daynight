package com.dualwallpaper.app

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect

object Applier {

    /** Sets the stored wallpaper of [mode] on both Lock screen and Home screen. */
    @Synchronized
    fun apply(context: Context, mode: Mode): Boolean {
        val f = Store.file(context, mode)
        if (!f.exists()) return false
        val bitmap = BitmapFactory.decodeFile(f.absolutePath) ?: return false
        return try {
            val (sw, sh) = Images.screenSize(context)
            // Wide images keep their full width so the launcher can scroll them.
            val crop = if (Images.isWide(bitmap.width, bitmap.height, sw, sh)) {
                Rect(0, 0, bitmap.width, bitmap.height)
            } else {
                null
            }
            WallpaperManager.getInstance(context.applicationContext).setBitmap(
                bitmap,
                crop,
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
