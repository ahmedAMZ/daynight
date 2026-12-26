package com.dualwallpaper.app

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup = one ZIP file with:
 *  - settings.json                (on/off + generator settings + per-style shape settings)
 *  - current/wallpaper_*.jpg      (the active Light / Dark wallpapers)
 *  - library/<id>_light|dark.jpg  (wallpapers saved inside the app)
 */
object Backup {
    private val CURRENT_NAME = Regex("wallpaper_(light|dark)\\.jpg")
    private val LIBRARY_NAME = Regex("\\d+(_(light|dark)\\.jpg|\\.json)")

    fun create(context: Context, uri: Uri): Boolean {
        return try {
            val output = context.contentResolver.openOutputStream(uri) ?: return false
            ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                val gen = Store.loadGen(context)
                val settings = JSONObject()
                settings.put("app", "DayNight")
                settings.put("appVersion", BuildConfig.VERSION_NAME)
                settings.put("enabled", Store.isEnabled(context))
                settings.put("genHue", gen.hue.toDouble())
                settings.put("genSat", gen.sat.toDouble())
                settings.put("genStyle", gen.style)
                settings.put("genCount", gen.count)
                settings.put("genShapes", gen.shapes)
                settings.put("genColors", Store.customColors(context))
                settings.put("genSize", Store.genSize(context).toDouble())
                settings.put("genTune", Store.genTune(context))
                val counts = JSONObject()
                for ((style, value) in Store.allStyleCounts(context)) counts.put(style, value)
                settings.put("styleCounts", counts)
                val shapes = JSONObject()
                for ((style, value) in Store.allStyleShapes(context)) shapes.put(style, value)
                settings.put("styleShapes", shapes)
                settings.put("skyPreset", SkyStore.preset(context))
                if (SkyStore.hasLocation(context)) {
                    val loc = SkyStore.location(context)
                    settings.put("skyLat", loc.first)
                    settings.put("skyLon", loc.second)
                }
                putBytes(zip, "settings.json", settings.toString().toByteArray(Charsets.UTF_8))

                for (mode in Mode.values()) {
                    val f = Store.file(context, mode)
                    if (f.exists()) putFile(zip, "current/" + f.name, f)
                }
                for (f in Library.backupFiles(context)) {
                    putFile(zip, "library/" + f.name, f)
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Returns false if the file is not a DayNight (or older DualWallpaper) backup. */
    fun restore(context: Context, uri: Uri): Boolean {
        return try {
            var valid = false
            val input = context.contentResolver.openInputStream(uri) ?: return false
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name == "settings.json") {
                        val json = JSONObject(String(zip.readBytes(), Charsets.UTF_8))
                        if (json.optString("app") == "DayNight" || json.optString("app") == "DualWallpaper") {
                            applySettings(context, json)
                            valid = true
                        }
                    } else if (name.startsWith("current/")) {
                        val fileName = name.removePrefix("current/")
                        if (CURRENT_NAME.matches(fileName)) {
                            writeTo(File(context.applicationContext.filesDir, fileName), zip)
                        }
                    } else if (name.startsWith("library/")) {
                        val fileName = name.removePrefix("library/")
                        if (LIBRARY_NAME.matches(fileName)) {
                            writeTo(File(Library.dir(context), fileName), zip)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            valid
        } catch (e: Exception) {
            false
        }
    }

    private fun applySettings(context: Context, json: JSONObject) {
        Store.setEnabled(context, json.optBoolean("enabled", false))
        if (json.has("genColors")) Store.setCustomColors(context, json.optString("genColors"))
        Store.setGenSize(context, json.optDouble("genSize", 1.0).toFloat())
        Store.setGenTune(context, json.optString("genTune", ""))
        Store.saveGen(
            context,
            json.optDouble("genHue", 200.0).toFloat(),
            json.optDouble("genSat", 0.65).toFloat(),
            json.optString("genStyle", ""),
            json.optInt("genCount", 8),
            json.optString("genShapes", "")
        )
        SkyStore.setPreset(context, json.optInt("skyPreset", 0))
        if (json.has("skyLat") && json.has("skyLon")) {
            SkyStore.setLocation(context, json.optDouble("skyLat", 30.0), json.optDouble("skyLon", 31.0))
        }
        Store.clearStyleConfig(context)
        json.optJSONObject("styleCounts")?.let { counts ->
            for (style in counts.keys()) Store.saveStyleCount(context, style, counts.optInt(style, 0))
        }
        json.optJSONObject("styleShapes")?.let { shapes ->
            for (style in shapes.keys()) Store.saveStyleShapes(context, style, shapes.optString(style))
        }
    }

    private fun putBytes(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun putFile(zip: ZipOutputStream, name: String, file: File) {
        zip.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    private fun writeTo(dest: File, input: InputStream) {
        val tmp = File(dest.parentFile, dest.name + ".tmp")
        FileOutputStream(tmp).use { out -> input.copyTo(out) }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    }
}
