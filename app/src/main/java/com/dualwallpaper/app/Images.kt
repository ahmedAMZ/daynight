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

    /** A source is "wide" when it is clearly wider than the screen: it becomes a scrollable wallpaper. */
    private const val WIDE_FACTOR = 1.3f
    private const val MAX_WIDTH_SCREENS = 3f

    fun isWide(bitmapW: Int, bitmapH: Int, screenW: Int, screenH: Int): Boolean =
        bitmapW.toFloat() / bitmapH > (screenW.toFloat() / screenH) * 1.15f

    /**
     * Decodes [uri]. A normal image becomes exactly w x h (cover, center-cropped).
     * A very wide image keeps its width (scaled to the screen height, at most 3 screens wide)
     * so launchers can scroll it.
     */
    fun decodeWallpaper(context: Context, uri: Uri, w: Int, h: Int): Bitmap? =
        decode(context, uri, w, h, true)

    /** Decodes [uri] and returns a bitmap of exactly w x h (scaled to cover, center-cropped). */
    fun decodeCover(context: Context, uri: Uri, w: Int, h: Int): Bitmap? =
        decode(context, uri, w, h, false)

    private fun decode(context: Context, uri: Uri, w: Int, h: Int, allowWide: Boolean): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val rawWide = allowWide && bounds.outWidth.toFloat() / bounds.outHeight > (w.toFloat() / h) * WIDE_FACTOR
        var sample = 1
        while ((rawWide || bounds.outWidth / (sample * 2) >= w) && bounds.outHeight / (sample * 2) >= h) {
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
        val wide = allowWide && upright.width.toFloat() / upright.height > (w.toFloat() / h) * WIDE_FACTOR
        return if (wide) wideScale(upright, w, h) else coverCrop(upright, w, h)
    }

    /** Scales to the screen height, keeps the width (capped at 3 screen widths, center-cropped). */
    private fun wideScale(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = h.toFloat() / src.height
        val fullW = (src.width * scale).roundToInt().coerceAtLeast(w)
        val outW = min(fullW, (w * MAX_WIDTH_SCREENS).roundToInt())
        val srcW = outW / scale
        val left = ((src.width - srcW) / 2f).roundToInt().coerceIn(0, src.width - 1)
        val right = (left + srcW).roundToInt().coerceIn(left + 1, src.width)
        val out = Bitmap.createBitmap(outW, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, Rect(left, 0, right, src.height), Rect(0, 0, outW, h), Paint(Paint.FILTER_BITMAP_FLAG))
        if (out !== src) src.recycle()
        return out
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
