package com.dualwallpaper.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

class LibraryItem(val id: String, val light: File, val dark: File)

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

    /** Saves a pair and returns its id, or null on failure. */
    fun add(context: Context, light: Bitmap, dark: Bitmap): String? {
        val id = System.currentTimeMillis().toString()
        val d = dir(context)
        return try {
            writeJpeg(light, File(d, id + "_light.jpg"))
            writeJpeg(dark, File(d, id + "_dark.jpg"))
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

/** Saves images to the device gallery (Pictures/DualWallpaper). */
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
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DualWallpaper")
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
