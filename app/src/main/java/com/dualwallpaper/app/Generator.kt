package com.dualwallpaper.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class GenStyle { BLOBS, WAVES, RINGS, SHAPES, BANDS }

/** Tonal palette derived from a seed hue/saturation, for the light or dark variant. */
private class Palette(private val hue: Float, private val sat: Float, private val dark: Boolean) {
    private val lights: FloatArray =
        if (dark) floatArrayOf(0.12f, 0.18f, 0.26f, 0.38f, 0.54f)
        else floatArrayOf(0.92f, 0.86f, 0.78f, 0.67f, 0.55f)
    private val sats: FloatArray = floatArrayOf(0.50f, 0.60f, 0.70f, 0.82f, 0.90f)

    val bg: Int = hsl(0f, sat * 0.5f, if (dark) 0.07f else 0.95f)

    /** i = 0 (close to background) .. 4 (accent). */
    fun tone(i: Int, hueShift: Float = 0f): Int {
        val k = i.coerceIn(0, 4)
        return hsl(hueShift, sat * sats[k], lights[k])
    }

    private fun hsl(hueShift: Float, s: Float, l: Float): Int {
        val h = (((hue + hueShift) % 360f) + 360f) % 360f
        return ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f)))
    }
}

object Generator {

    private val TWO_PI: Float = (2.0 * PI).toFloat()

    fun resolveStyle(style: GenStyle?, seed: Long): GenStyle {
        if (style != null) return style
        val all = GenStyle.values()
        return all[Random(seed xor 0x5DEECE66DL).nextInt(all.size)]
    }

    /**
     * Same [seed] gives the same composition for light and dark; only the colors change.
     * Resolution independent: everything is positioned relative to width/height.
     */
    fun generate(
        width: Int,
        height: Int,
        hue: Float,
        sat: Float,
        style: GenStyle?,
        seed: Long,
        dark: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = Palette(hue, sat, dark)
        val rnd = Random(seed)
        val w = width.toFloat()
        val h = height.toFloat()
        when (resolveStyle(style, seed)) {
            GenStyle.BLOBS -> blobs(canvas, w, h, palette, rnd)
            GenStyle.WAVES -> waves(canvas, w, h, palette, rnd)
            GenStyle.RINGS -> rings(canvas, w, h, palette, rnd)
            GenStyle.SHAPES -> shapes(canvas, w, h, palette, rnd)
            GenStyle.BANDS -> bands(canvas, w, h, palette, rnd)
        }
        return bitmap
    }

    private fun newPaint() = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun blobs(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val count = 5 + rnd.nextInt(3)
        repeat(count) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val radius = w * (0.55f + rnd.nextFloat() * 0.7f)
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 28f)
            paint.shader = RadialGradient(
                cx, cy, radius,
                ColorUtils.setAlphaComponent(color, 235),
                ColorUtils.setAlphaComponent(color, 0),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, radius, paint)
        }
    }

    private fun waves(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(1), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val layers = 5 + rnd.nextInt(3)
        val steps = 80
        for (i in 0 until layers) {
            val t = i.toFloat() / layers
            val baseY = h * (0.18f + 0.8f * t)
            val amp = w * (0.06f + rnd.nextFloat() * 0.12f)
            val freq = 0.6f + rnd.nextFloat() * 1.4f
            val phase = rnd.nextFloat() * TWO_PI
            val amp2 = amp * 0.4f
            val freq2 = freq * 2.1f
            val phase2 = rnd.nextFloat() * TWO_PI
            val path = Path()
            path.moveTo(0f, h)
            for (s in 0..steps) {
                val x = w * s / steps
                val y = baseY +
                    amp * sin(TWO_PI * freq * x / w + phase) +
                    amp2 * sin(TWO_PI * freq2 * x / w + phase2)
                path.lineTo(x, y)
            }
            path.lineTo(w, h)
            path.close()
            val color = pal.tone(1 + (i * 3) / layers, (i % 3 - 1) * 22f)
            val fade = ColorUtils.blendARGB(color, pal.bg, 0.35f)
            paint.shader = LinearGradient(0f, baseY - amp, 0f, h, color, fade, Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
        }
    }

    private fun rings(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random) {
        c.drawColor(pal.bg)
        val paint = newPaint()
        val cx = w * (0.2f + rnd.nextFloat() * 0.6f)
        val cy = h * (0.15f + rnd.nextFloat() * 0.55f)
        val count = 7 + rnd.nextInt(4)
        val maxRadius = hypot(max(cx, w - cx), max(cy, h - cy))
        for (k in count downTo 1) {
            val f = k.toFloat() / count
            val radius = maxRadius * f.pow(1.25f)
            val index = ((1f - f) * 4.99f).toInt()
            paint.color = pal.tone(index, if (k % 2 == 0) 14f else -14f)
            c.drawCircle(cx, cy, radius, paint)
        }
    }

    private fun shapes(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val count = 6 + rnd.nextInt(4)
        repeat(count) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val size = w * (0.18f + rnd.nextFloat() * 0.32f)
            val rotation = rnd.nextFloat() * 360f
            val kind = rnd.nextInt(3)
            val lobes = 5 + rnd.nextInt(5)
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 30f)
            val path = shapePath(kind, size, lobes)
            c.save()
            c.translate(cx, cy)
            c.rotate(rotation)
            paint.shader = LinearGradient(
                -size, -size, size, size,
                color, ColorUtils.blendARGB(color, pal.bg, 0.3f),
                Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
            c.restore()
        }
    }

    /** kind 0 = circle, 1 = flower (cookie), 2 = squircle. */
    private fun shapePath(kind: Int, radius: Float, lobes: Int): Path {
        val path = Path()
        val steps = 180
        for (s in 0..steps) {
            val t = TWO_PI * s / steps
            val r = when (kind) {
                0 -> radius
                1 -> radius * (1f + 0.12f * cos(lobes * t))
                else -> {
                    val e = 4f
                    radius / (abs(cos(t)).pow(e) + abs(sin(t)).pow(e)).pow(1f / e)
                }
            }
            val x = r * cos(t)
            val y = r * sin(t)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun bands(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val diag = hypot(w, h)
        val rect = RectF()
        c.save()
        c.rotate(-18f - rnd.nextFloat() * 24f, w / 2f, h / 2f)
        var y = h / 2f - diag * 0.6f
        val end = h / 2f + diag * 0.6f
        while (y < end) {
            val thickness = w * (0.10f + rnd.nextFloat() * 0.22f)
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 26f)
            val color2 = ColorUtils.blendARGB(color, pal.tone(rnd.nextInt(5)), 0.5f)
            rect.set(w / 2f - diag * 0.6f, y, w / 2f + diag * 0.6f, y + thickness)
            paint.shader = LinearGradient(rect.left, 0f, rect.right, 0f, color, color2, Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, thickness / 2f, thickness / 2f, paint)
            y += thickness * (0.5f + rnd.nextFloat() * 0.5f)
        }
        c.restore()
    }
}
