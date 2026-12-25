package com.dualwallpaper.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Update(val version: String, val notes: String, val apkUrl: String)

/** In-app updates from the GitHub Releases of BuildConfig.GITHUB_REPO. */
object Updater {

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "DayNight")
        if (c.responseCode != 200) {
            val code = c.responseCode
            c.disconnect()
            throw IOException("HTTP $code")
        }
        return c
    }

    /** Returns the newer release, or null when this version is up to date. */
    suspend fun check(): Update? = withContext(Dispatchers.IO) {
        val c = open("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
        val json = try {
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
        val version = json.getString("tag_name").removePrefix("v")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return@withContext null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") }
            ?: throw IOException("No APK in release")
        Update(version, json.optString("body").trim(), apk.getString("browser_download_url"))
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val d = r.getOrElse(i) { 0 } - l.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    suspend fun download(context: Context, update: Update, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val part = File(dir, "update.part")
            val c = open(update.apkUrl)
            try {
                val total = c.contentLengthLong
                var done = 0L
                c.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
                if (total > 0 && done != total) throw IOException("Incomplete download")
            } finally {
                c.disconnect()
            }
            File(dir, "DayNight-v${update.version}.apk").also {
                if (!part.renameTo(it)) throw IOException("Cannot save APK")
            }
        }

    /** Opens the system installer, or first the "install unknown apps" setting. */
    fun install(context: Context, apk: File) {
        val intent = if (!context.packageManager.canRequestPackageInstalls()) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
