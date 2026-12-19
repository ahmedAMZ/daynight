package com.dualwallpaper.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Images {

    /** Portrait screen size in pixels (long side capped to keep memory reasonable). */
    fun screenSize(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        val bounds = wm.maximumWindowMetrics.bounds
        var w = min(bounds.width(), bounds.height())
        var h = max(bounds.width(), bounds.height())
        val cap = 2560
        if (h > cap) {
            w = (w * cap.toFloat() / h).roundToInt()
            h = cap
        }
        return Pair(w, h)
    }

    /** Decodes [uri] and returns a bitmap of exactly w x h (scaled to cover, center-cropped). */
    fun decodeCover(context: Context, uri: Uri, w: Int, h: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val upright = rotate(decoded, orientation)
        return coverCrop(upright, w, h)
    }

    private fun rotate(src: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return src
        }
        val m = Matrix()
        m.postRotate(degrees)
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    private fun coverCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val srcW = w / scale
        val srcH = h / scale
        val left = ((src.width - srcW) / 2f).roundToInt().coerceIn(0, src.width - 1)
        val top = ((src.height - srcH) / 2f).roundToInt().coerceIn(0, src.height - 1)
        val right = (left + srcW).roundToInt().coerceIn(left + 1, src.width)
        val bottom = (top + srcH).roundToInt().coerceIn(top + 1, src.height)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, Rect(left, top, right, bottom), Rect(0, 0, w, h), paint)
        if (out !== src) src.recycle()
        return out
    }
}
