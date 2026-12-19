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
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class GenStyle { BLOBS, WAVES, RINGS, SHAPES, BANDS, MOSAIC, NESTED, CONFETTI }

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
    private val kinds: Array<ShapeKind> = ShapeKind.values()

    fun resolveStyle(style: GenStyle?, seed: Long): GenStyle {
        if (style != null) return style
        val all = GenStyle.values()
        return all[Random(seed xor 0x5DEECE66DL).nextInt(all.size)]
    }

    /**
     * Same [seed] gives the same composition for light and dark; only the colors change.
     * Resolution independent: everything is positioned relative to width/height.
     * [density] is 0..1 (how many / how small the elements are).
     */
    fun generate(
        width: Int,
        height: Int,
        hue: Float,
        sat: Float,
        style: GenStyle?,
        seed: Long,
        dark: Boolean,
        density: Float
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = Palette(hue, sat, dark)
        val rnd = Random(seed)
        val w = width.toFloat()
        val h = height.toFloat()
        val d = density.coerceIn(0f, 1f)
        when (resolveStyle(style, seed)) {
            GenStyle.BLOBS -> blobs(canvas, w, h, palette, rnd, d)
            GenStyle.WAVES -> waves(canvas, w, h, palette, rnd, d)
            GenStyle.RINGS -> rings(canvas, w, h, palette, rnd, d)
            GenStyle.SHAPES -> shapes(canvas, w, h, palette, rnd, d)
            GenStyle.BANDS -> bands(canvas, w, h, palette, rnd, d)
            GenStyle.MOSAIC -> mosaic(canvas, w, h, palette, rnd, d)
            GenStyle.NESTED -> nested(canvas, w, h, palette, rnd, d)
            GenStyle.CONFETTI -> confetti(canvas, w, h, palette, rnd, d)
        }
        return bitmap
    }

    private fun newPaint() = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun background(c: Canvas, w: Float, h: Float, pal: Palette, vertical: Boolean) {
        val paint = newPaint()
        paint.shader = if (vertical) {
            LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, w, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawShape(
        c: Canvas, paint: Paint, kind: ShapeKind,
        cx: Float, cy: Float, radius: Float, rotation: Float,
        color: Int, color2: Int
    ) {
        c.save()
        c.translate(cx, cy)
        c.rotate(rotation)
        paint.shader = LinearGradient(-radius, -radius, radius, radius, color, color2, Shader.TileMode.CLAMP)
        paint.pathEffect = Shapes.effect(kind, radius)
        c.drawPath(Shapes.path(kind, radius), paint)
        paint.pathEffect = null
        paint.shader = null
        c.restore()
    }

    private fun blobs(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val count = lerp(3f, 11f, density).toInt() + rnd.nextInt(2)
        val sizeScale = lerp(1f, 0.6f, density)
        repeat(count) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val radius = w * (0.55f + rnd.nextFloat() * 0.7f) * sizeScale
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

    private fun waves(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(1), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val layers = lerp(3f, 12f, density).toInt() + rnd.nextInt(2)
        val steps = 80
        for (i in 0 until layers) {
            val t = i.toFloat() / layers
            val baseY = h * (0.18f + 0.8f * t)
            val amp = w * (0.06f + rnd.nextFloat() * 0.12f) * lerp(1f, 0.6f, density)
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

    private fun rings(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        c.drawColor(pal.bg)
        val paint = newPaint()
        val cx = w * (0.2f + rnd.nextFloat() * 0.6f)
        val cy = h * (0.15f + rnd.nextFloat() * 0.55f)
        val count = lerp(4f, 20f, density).toInt() + rnd.nextInt(3)
        val maxRadius = hypot(max(cx, w - cx), max(cy, h - cy))
        for (k in count downTo 1) {
            val f = k.toFloat() / count
            val radius = maxRadius * f.pow(1.25f)
            val index = ((1f - f) * 4.99f).toInt()
            paint.color = pal.tone(index, if (k % 2 == 0) 14f else -14f)
            c.drawCircle(cx, cy, radius, paint)
        }
    }

    private fun shapes(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val count = lerp(4f, 24f, density).toInt() + rnd.nextInt(3)
        val base = lerp(0.34f, 0.11f, density)
        repeat(count) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val radius = w * base * (0.6f + rnd.nextFloat() * 0.7f)
            val rotation = rnd.nextFloat() * 360f
            val kind = kinds[rnd.nextInt(kinds.size)]
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 30f)
            drawShape(c, paint, kind, cx, cy, radius, rotation, color, ColorUtils.blendARGB(color, pal.bg, 0.3f))
        }
    }

    private fun mosaic(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        background(c, w, h, pal, true)
        val paint = newPaint()
        val cols = (3 + (density * 4f).toInt()).coerceIn(3, 7)
        val cell = w / cols
        val rows = ceil(h / cell).toInt() + 1
        val offsetY = (h - rows * cell) / 2f
        val probability = lerp(0.35f, 1f, density)
        val tile = RectF()
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val roll = rnd.nextFloat()
                val kind = kinds[rnd.nextInt(kinds.size)]
                val quarter = rnd.nextInt(4)
                val toneIndex = 1 + rnd.nextInt(4)
                val shift = (rnd.nextInt(3) - 1) * 28f
                val tileRoll = rnd.nextFloat()
                val cx = (col + 0.5f) * cell
                val cy = offsetY + (row + 0.5f) * cell
                if (tileRoll < 0.3f) {
                    val inset = cell * 0.06f
                    tile.set(cx - cell / 2f + inset, cy - cell / 2f + inset, cx + cell / 2f - inset, cy + cell / 2f - inset)
                    paint.color = pal.tone(1)
                    c.drawRoundRect(tile, cell * 0.28f, cell * 0.28f, paint)
                }
                if (roll < probability) {
                    val color = pal.tone(toneIndex, shift)
                    drawShape(
                        c, paint, kind, cx, cy, cell * 0.4f, quarter * 90f,
                        color, ColorUtils.blendARGB(color, pal.bg, 0.25f)
                    )
                }
            }
        }
    }

    private fun nested(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        background(c, w, h, pal, true)
        val paint = newPaint()
        val kind = kinds[rnd.nextInt(kinds.size)]
        val cx = w * (0.25f + rnd.nextFloat() * 0.5f)
        val cy = h * (0.2f + rnd.nextFloat() * 0.5f)
        val count = 4 + (density * 6f).toInt()
        val baseRadius = w * (0.75f + rnd.nextFloat() * 0.35f)
        val step = 6f + rnd.nextFloat() * 16f
        for (k in 0 until count) {
            val f = 1f - k.toFloat() / count
            val index = ((k.toFloat() / count) * 4.99f).toInt()
            val color = pal.tone(index, (k % 3 - 1) * 14f)
            drawShape(
                c, paint, kind, cx, cy, baseRadius * f, k * step,
                color, ColorUtils.blendARGB(color, pal.bg, 0.2f)
            )
        }
    }

    private fun confetti(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val count = lerp(25f, 140f, density).toInt()
        repeat(count) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val radius = w * (0.018f + rnd.nextFloat() * 0.05f)
            val kind = kinds[rnd.nextInt(kinds.size)]
            val rotation = rnd.nextFloat() * 360f
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 30f)
            drawShape(c, paint, kind, cx, cy, radius, rotation, color, color)
        }
    }

    private fun bands(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, density: Float) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val diag = hypot(w, h)
        val rect = RectF()
        val thicknessScale = lerp(1.3f, 0.45f, density)
        c.save()
        c.rotate(-18f - rnd.nextFloat() * 24f, w / 2f, h / 2f)
        var y = h / 2f - diag * 0.6f
        val end = h / 2f + diag * 0.6f
        while (y < end) {
            val thickness = w * (0.10f + rnd.nextFloat() * 0.22f) * thicknessScale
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
