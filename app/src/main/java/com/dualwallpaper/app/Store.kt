package com.dualwallpaper.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

enum class Mode(val key: String) {
    LIGHT("light"),
    DARK("dark")
}

object Store {
    private const val PREFS = "dualwallpaper"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_APPLIED = "last_applied"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun lastApplied(context: Context): String? = prefs(context).getString(KEY_LAST_APPLIED, null)

    fun setLastApplied(context: Context, mode: Mode?) {
        prefs(context).edit().putString(KEY_LAST_APPLIED, mode?.key).apply()
    }

    /** Last used generator settings (kept so they are included in backups). style "" = random. */
    class GenSettings(val hue: Float, val sat: Float, val style: String, val count: Int, val shapes: String)

    /** Colors the user picked, as "hue:sat;hue:sat", oldest first. */
    fun customColors(context: Context): String = prefs(context).getString("gen_colors", "") ?: ""

    fun setCustomColors(context: Context, colors: String) {
        prefs(context).edit().putString("gen_colors", colors).apply()
    }

    fun swipeTipDone(context: Context): Boolean = prefs(context).getBoolean("tip_swipe_done", false)

    fun setSwipeTipDone(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean("tip_swipe_done", done).apply()
    }

    fun genTune(context: Context): String = prefs(context).getString("gen_tune", "") ?: ""

    fun setGenTune(context: Context, value: String) {
        prefs(context).edit().putString("gen_tune", value).apply()
    }

    fun genSize(context: Context): Float = prefs(context).getFloat("gen_size", 1f)

    fun setGenSize(context: Context, size: Float) {
        prefs(context).edit().putFloat("gen_size", size).apply()
    }

    fun loadGen(context: Context): GenSettings {
        val p = prefs(context)
        return GenSettings(
            p.getFloat("gen_hue", 200f),
            p.getFloat("gen_sat", 0.65f),
            p.getString("gen_style", "") ?: "",
            p.getInt("gen_count", 8),
            p.getString("gen_shapes", "") ?: ""
        )
    }

    fun saveGen(context: Context, hue: Float, sat: Float, style: String, count: Int, shapes: String) {
        prefs(context).edit()
            .putFloat("gen_hue", hue)
            .putFloat("gen_sat", sat)
            .putString("gen_style", style)
            .putInt("gen_count", count)
            .putString("gen_shapes", shapes)
            .apply()
    }

    // ---- Per-style memory: number of shapes and shape types the user chose for each style.

    private const val STYLE_COUNT = "style_count_"
    private const val STYLE_SHAPES = "style_shapes_"

    fun styleCount(context: Context, style: String): Int? {
        val p = prefs(context)
        return if (p.contains(STYLE_COUNT + style)) p.getInt(STYLE_COUNT + style, 0) else null
    }

    fun styleShapes(context: Context, style: String): String? =
        prefs(context).getString(STYLE_SHAPES + style, null)

    fun saveStyleCount(context: Context, style: String, count: Int) {
        prefs(context).edit().putInt(STYLE_COUNT + style, count).apply()
    }

    /** [shapes] = comma separated shape names, or null to go back to the style's default shapes. */
    fun saveStyleShapes(context: Context, style: String, shapes: String?) {
        val e = prefs(context).edit()
        if (shapes == null) e.remove(STYLE_SHAPES + style) else e.putString(STYLE_SHAPES + style, shapes)
        e.apply()
    }

    fun allStyleCounts(context: Context): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for ((key, value) in prefs(context).all) {
            if (key.startsWith(STYLE_COUNT) && value is Int) out[key.removePrefix(STYLE_COUNT)] = value
        }
        return out
    }

    fun allStyleShapes(context: Context): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((key, value) in prefs(context).all) {
            if (key.startsWith(STYLE_SHAPES) && value is String) out[key.removePrefix(STYLE_SHAPES)] = value
        }
        return out
    }

    fun clearStyleConfig(context: Context) {
        val p = prefs(context)
        val e = p.edit()
        for (key in p.all.keys) {
            if (key.startsWith(STYLE_COUNT) || key.startsWith(STYLE_SHAPES)) e.remove(key)
        }
        e.apply()
    }

    fun currentMode(config: Configuration): Mode =
        if ((config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) {
            Mode.DARK
        } else {
            Mode.LIGHT
        }

    fun file(context: Context, mode: Mode): File =
        File(context.applicationContext.filesDir, "wallpaper_${mode.key}.jpg")

    fun saveBitmap(context: Context, mode: Mode, bitmap: Bitmap): Boolean {
        return try {
            val tmp = File(context.applicationContext.filesDir, "wallpaper_${mode.key}.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            tmp.renameTo(file(context, mode))
        } catch (e: Exception) {
            false
        }
    }

    fun saveFromUri(context: Context, uri: Uri, mode: Mode): Boolean {
        return try {
            val (w, h) = Images.screenSize(context)
            val bitmap = Images.decodeWallpaper(context, uri, w, h) ?: return false
            val ok = saveBitmap(context, mode, bitmap)
            bitmap.recycle()
            ok
        } catch (e: Throwable) {
            false
        }
    }

    /** Small decoded copy of the stored wallpaper for on-screen preview. */
    fun loadPreview(context: Context, mode: Mode, maxWidth: Int): Bitmap? {
        val f = file(context, mode)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(f.absolutePath, opts)
    }
}
