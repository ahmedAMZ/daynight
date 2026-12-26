package com.dualwallpaper.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

class LibraryItem(val id: String, val light: File, val dark: File)

/** Everything needed to rebuild (and so edit) a saved pair. */
class Recipe(
    val hue: Float,
    val sat: Float,
    val style: String,
    val seed: Long,
    val count: Int,
    val kinds: String,
    val size: Float = 1f,
    val tune: String = ""
)

/** Wallpaper pairs (light + dark) saved inside the app. */
object Library {

    fun dir(context: Context): File {
        val d = File(context.applicationContext.filesDir, "library")
        d.mkdirs()
        return d
    }

    fun files(context: Context): List<File> =
        dir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") } ?: emptyList()

    fun list(context: Context): List<LibraryItem> {
        val d = dir(context)
        return files(context)
            .filter { it.name.endsWith("_light.jpg") }
            .mapNotNull { lightFile ->
                val id = lightFile.name.removeSuffix("_light.jpg")
                val darkFile = File(d, id + "_dark.jpg")
                if (darkFile.exists()) LibraryItem(id, lightFile, darkFile) else null
            }
            .sortedByDescending { it.id.toLongOrNull() ?: 0L }
    }

    /** Pictures and recipes, for backups. */
    fun backupFiles(context: Context): List<File> =
        dir(context).listFiles()?.filter { it.isFile && (it.name.endsWith(".jpg") || it.name.endsWith(".json")) }
            ?: emptyList()

    fun recipe(context: Context, id: String): Recipe? = try {
        val o = JSONObject(File(dir(context), "$id.json").readText())
        Recipe(
            o.getDouble("hue").toFloat(),
            o.getDouble("sat").toFloat(),
            o.getString("style"),
            o.getString("seed").toLong(),
            o.getInt("count"),
            o.optString("kinds"),
            o.optDouble("size", 1.0).toFloat(),
            o.optString("tune")
        )
    } catch (e: Exception) {
        null
    }

    /** Saves a pair (replacing [id] when editing) and returns its id, or null on failure. */
    fun add(
        context: Context,
        light: Bitmap,
        dark: Bitmap,
        recipe: Recipe,
        id: String = System.currentTimeMillis().toString()
    ): String? {
        val d = dir(context)
        return try {
            writeJpeg(light, File(d, id + "_light.jpg"))
            writeJpeg(dark, File(d, id + "_dark.jpg"))
            val o = JSONObject()
            o.put("hue", recipe.hue.toDouble())
            o.put("sat", recipe.sat.toDouble())
            o.put("style", recipe.style)
            o.put("seed", recipe.seed.toString())
            o.put("count", recipe.count)
            o.put("kinds", recipe.kinds)
            o.put("size", recipe.size.toDouble())
            o.put("tune", recipe.tune)
            File(d, "$id.json").writeText(o.toString())
            id
        } catch (e: Exception) {
            null
        }
    }

    private fun writeJpeg(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
    }

    fun delete(context: Context, id: String) {
        val d = dir(context)
        File(d, id + "_light.jpg").delete()
        File(d, id + "_dark.jpg").delete()
        File(d, "$id.json").delete()
    }

    /** Makes the pair the active Light/Dark wallpapers and applies the one matching the device theme. */
    fun use(context: Context, item: LibraryItem): Boolean {
        return try {
            item.light.copyTo(Store.file(context, Mode.LIGHT), overwrite = true)
            item.dark.copyTo(Store.file(context, Mode.DARK), overwrite = true)
            Store.setLastApplied(context, null)
            Applier.apply(context, Store.currentMode(context.resources.configuration))
        } catch (e: Exception) {
            false
        }
    }

    fun thumb(file: File, maxWidth: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}

/** Saves images to the device gallery (Pictures/DayNight). */
object Gallery {

    private fun insert(
        context: Context,
        displayName: String,
        mime: String,
        writer: (OutputStream) -> Boolean
    ): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DayNight")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        val ok = try {
            resolver.openOutputStream(uri)?.use { writer(it) } ?: false
        } catch (e: Exception) {
            false
        }
        if (!ok) resolver.delete(uri, null, null)
        return ok
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, name: String): Boolean =
        insert(context, "$name.png", "image/png") { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

    fun saveFile(context: Context, file: File, name: String): Boolean =
        insert(context, "$name.jpg", "image/jpeg") { out ->
            file.inputStream().use { it.copyTo(out) }
            true
        }
}
