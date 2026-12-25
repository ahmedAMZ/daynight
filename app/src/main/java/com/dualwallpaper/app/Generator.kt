package com.dualwallpaper.app

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class GenStyle {
    BLOBS, SHAPES, ORGANIC, AURORA, TILES, CONTOUR, PASTEL, EDGE, GLASS, FLOW,
    ORNAMENT, RIPPLES, LIQUID, DUNES, LEAVES, STARS,
    MOSQUE, NIGHT_MOSQUE, MIHRAB, LANTERNS,
    MOLECULE, BENZENE, ATOM
}

/** Allowed range and default for the "number of shapes" slider of a style. */
class CountSpec(val min: Int, val max: Int, val default: Int)

/** Tonal palette derived from a seed hue/saturation, for the light or dark variant. */
private class Palette(private val hue: Float, private val sat: Float, val dark: Boolean) {
    private val lights: FloatArray =
        if (dark) floatArrayOf(0.12f, 0.18f, 0.26f, 0.38f, 0.54f)
        else floatArrayOf(0.86f, 0.80f, 0.72f, 0.62f, 0.52f)
    private val sats: FloatArray = floatArrayOf(0.50f, 0.60f, 0.70f, 0.82f, 0.90f)
    private val neutralLights: FloatArray =
        if (dark) floatArrayOf(0.16f, 0.24f, 0.34f, 0.50f, 0.70f)
        else floatArrayOf(0.84f, 0.75f, 0.64f, 0.48f, 0.30f)

    val bg: Int = if (dark) hsl(0f, sat * 0.5f, 0.07f) else hsl(0f, 0.25f + sat * 0.40f, 0.89f)
    /** Strong neutral that contrasts with the background (charcoal on light, cream on dark). */
    val ink: Int = hsl(0f, sat * 0.25f, if (dark) 0.93f else 0.14f)
    /** Tinted dark color used for soft drop shadows on the light variant. */
    val deepShadow: Int = hsl(0f, 0.45f + sat * 0.25f, 0.22f)
    /** Bright edge highlight used by the 3D petals. */
    val rim: Int = hsl(0f, if (dark) sat * 0.25f else 0.30f + sat * 0.30f, if (dark) 0.88f else 0.93f)
    /** Hazy backdrop of the aurora style. */
    val haze: Int = hsl(0f, sat * 0.45f, if (dark) 0.10f else 0.74f)
    /** Muted slate backdrop. */
    val slate: Int = hsl(0f, sat * 0.30f, if (dark) 0.20f else 0.76f)
    /** Saturated field color for flat compositions. */
    val field: Int = if (dark) hsl(0f, sat * 0.60f, 0.18f) else hsl(0f, 0.25f + sat * 0.45f, 0.87f)

    /** Backdrop of lightness [l] tinted with the seed hue (so it is never pure white). */
    fun soft(l: Float, s: Float): Int = hsl(0f, sat * s, l)

    /** i = 0 (close to background) .. 4 (accent). */
    fun tone(i: Int, hueShift: Float = 0f): Int {
        val k = i.coerceIn(0, 4)
        return hsl(hueShift, sat * sats[k], lights[k])
    }

    /** Almost colorless tones tinted with the seed hue. i = 0 (light-ish) .. 4 (strong). */
    fun neutral(i: Int): Int = hsl(0f, sat * 0.18f, neutralLights[i.coerceIn(0, 4)])

    /** Contrasting accent (roughly the complementary hue), same in light and dark. */
    fun accent(i: Int): Int =
        hsl(150f + 45f * (i % 3), (0.55f + 0.4f * sat).coerceAtMost(0.92f), if (dark) 0.56f else 0.52f)

    private fun hsl(hueShift: Float, s: Float, l: Float): Int {
        val h = (((hue + hueShift) % 360f) + 360f) % 360f
        return ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f)))
    }
}

object Generator {

    private val TWO_PI: Float = (2.0 * PI).toFloat()
    private val PI_F: Float = PI.toFloat()
    private val kinds: Array<ShapeKind> = ShapeKind.values()

    fun spec(style: GenStyle): CountSpec = when (style) {
        GenStyle.BLOBS -> CountSpec(2, 8, 4)
        GenStyle.SHAPES -> CountSpec(2, 12, 5)
        GenStyle.ORGANIC -> CountSpec(1, 5, 3)
        GenStyle.AURORA -> CountSpec(1, 5, 3)
        GenStyle.TILES -> CountSpec(4, 16, 8)
        GenStyle.CONTOUR -> CountSpec(2, 6, 4)
        GenStyle.PASTEL -> CountSpec(3, 8, 5)
        GenStyle.EDGE -> CountSpec(2, 6, 3)
        GenStyle.GLASS -> CountSpec(3, 6, 4)
        GenStyle.FLOW -> CountSpec(6, 18, 10)
        GenStyle.ORNAMENT -> CountSpec(2, 5, 3)
        GenStyle.RIPPLES -> CountSpec(6, 18, 10)
        GenStyle.LIQUID -> CountSpec(1, 3, 1)
        GenStyle.DUNES -> CountSpec(2, 7, 3)
        GenStyle.LEAVES -> CountSpec(3, 8, 5)
        GenStyle.STARS -> CountSpec(1, 4, 2)
        GenStyle.MOSQUE -> CountSpec(2, 4, 2)
        GenStyle.NIGHT_MOSQUE -> CountSpec(1, 8, 4)
        GenStyle.MIHRAB -> CountSpec(1, 3, 2)
        GenStyle.LANTERNS -> CountSpec(2, 5, 3)
        GenStyle.MOLECULE -> CountSpec(3, 7, 5)
        GenStyle.BENZENE -> CountSpec(2, 5, 3)
        GenStyle.ATOM -> CountSpec(2, 4, 3)
    }

    /** Shapes a style draws by default (empty = the style does not use shape types). */
    fun defaultKinds(style: GenStyle): List<ShapeKind> = when (style) {
        GenStyle.SHAPES -> kinds.toList()
        GenStyle.ORGANIC -> organicKinds.toList()
        GenStyle.CONTOUR -> contourKinds.toList()
        GenStyle.PASTEL -> pastelKinds.toList().distinct()
        GenStyle.EDGE -> edgeKinds.toList()
        GenStyle.GLASS -> glassKinds.toList()
        else -> emptyList()
    }

    fun usesShapes(style: GenStyle): Boolean = defaultKinds(style).isNotEmpty()

    fun resolveStyle(style: GenStyle?, seed: Long): GenStyle {
        if (style != null) return style
        val all = GenStyle.values()
        return all[Random(seed xor 0x5DEECE66DL).nextInt(all.size)]
    }

    /**
     * Same [seed] gives the same composition for light and dark; only the colors change.
     * Resolution independent: everything is positioned relative to width/height.
     * [count] is the number of shapes (clamped to the range of the resolved style).
     */
    fun generate(
        width: Int,
        height: Int,
        hue: Float,
        sat: Float,
        style: GenStyle?,
        seed: Long,
        dark: Boolean,
        count: Int,
        allowed: List<ShapeKind> = emptyList()
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = Palette(hue, sat, dark)
        val rnd = Random(seed)
        val w = width.toFloat()
        val h = height.toFloat()
        val resolved = resolveStyle(style, seed)
        val sp = spec(resolved)
        val n = count.coerceIn(sp.min, sp.max)
        val pool: Array<ShapeKind> = (if (allowed.isEmpty()) defaultKinds(resolved) else allowed).toTypedArray()
        val d = (n - sp.min).toFloat() / (sp.max - sp.min).toFloat()
        when (resolved) {
            GenStyle.BLOBS -> blobs(canvas, w, h, palette, rnd, n, d)
            GenStyle.SHAPES -> shapes(canvas, w, h, palette, rnd, n, d, pool)
            GenStyle.ORGANIC -> organic(canvas, w, h, palette, rnd, n, pool)
            GenStyle.AURORA -> aurora(canvas, w, h, palette, rnd, n)
            GenStyle.TILES -> tiles(canvas, w, h, palette, rnd, n)
            GenStyle.CONTOUR -> contour(canvas, w, h, palette, rnd, n, pool)
            GenStyle.PASTEL -> pastel(canvas, w, h, palette, rnd, n, pool)
            GenStyle.EDGE -> edge(canvas, w, h, palette, rnd, n, d, pool)
            GenStyle.GLASS -> glass(canvas, w, h, palette, rnd, n, pool)
            GenStyle.FLOW -> flow(canvas, w, h, palette, rnd, n)
            GenStyle.ORNAMENT -> ornament(canvas, w, h, palette, rnd, n)
            GenStyle.RIPPLES -> ripples(canvas, w, h, palette, rnd, n)
            GenStyle.LIQUID -> liquid(canvas, w, h, palette, rnd, n)
            GenStyle.DUNES -> dunes(canvas, w, h, palette, rnd, n)
            GenStyle.LEAVES -> leaves(canvas, w, h, palette, rnd, n)
            GenStyle.STARS -> stars(canvas, w, h, palette, rnd, n)
            GenStyle.MOSQUE -> mosqueSunset(canvas, w, h, palette, rnd, n)
            GenStyle.NIGHT_MOSQUE -> mosqueNight(canvas, w, h, palette, rnd, n)
            GenStyle.MIHRAB -> mihrab(canvas, w, h, palette, rnd, n)
            GenStyle.LANTERNS -> lanterns(canvas, w, h, palette, rnd, n)
            GenStyle.MOLECULE -> molecule(canvas, w, h, palette, rnd, n)
            GenStyle.BENZENE -> benzene(canvas, w, h, palette, rnd, n)
            GenStyle.ATOM -> atom(canvas, w, h, palette, rnd, n)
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

    /**
     * Draws a shape; if [color] == [color2] the fill is flat, otherwise a diagonal gradient.
     * A non-zero [outline] adds a thin line of that color around the shape.
     */
    private fun drawShape(
        c: Canvas, paint: Paint, kind: ShapeKind,
        cx: Float, cy: Float, radius: Float, rotation: Float,
        color: Int, color2: Int,
        sx: Float = 1f, sy: Float = 1f,
        outline: Int = 0, outlineWidth: Float = 0f,
        shadowRadius: Float = 0f, shadowDy: Float = 0f, shadowColor: Int = 0
    ) {
        c.save()
        c.translate(cx, cy)
        c.rotate(rotation)
        if (sx != 1f || sy != 1f) c.scale(sx, sy)
        if (color == color2) {
            paint.shader = null
            paint.color = color
        } else {
            paint.shader = LinearGradient(-radius, -radius, radius, radius, color, color2, Shader.TileMode.CLAMP)
        }
        paint.pathEffect = Shapes.effect(kind, radius)
        val path = Shapes.path(kind, radius)
        if (shadowRadius > 0f) paint.setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        c.drawPath(path, paint)
        if (shadowRadius > 0f) paint.clearShadowLayer()
        if (outline != 0) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = outlineWidth
            paint.color = outline
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        paint.pathEffect = null
        paint.shader = null
        c.restore()
    }

    private fun flat(
        c: Canvas, paint: Paint, kind: ShapeKind,
        cx: Float, cy: Float, radius: Float, rotation: Float, color: Int,
        sx: Float = 1f, sy: Float = 1f
    ) = drawShape(c, paint, kind, cx, cy, radius, rotation, color, color, sx, sy)

    // ---------------------------------------------------------------- nature styles

    /** A soft sun (or moon) above [n] layers of sand. */
    private fun dunes(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        background(c, w, h, pal, true)
        val paint = newPaint()
        paint.color = if (pal.dark) pal.soft(0.72f, 0.45f) else pal.tone(3, 20f)
        c.drawCircle(w * lerp(0.22f, 0.78f, rnd.nextFloat()), h * lerp(0.2f, 0.32f, rnd.nextFloat()), w * 0.13f, paint)
        for (i in 0 until n) {
            val t = i.toFloat() / (n - 1)
            val base = h * lerp(0.54f, 0.84f, t)
            val y0 = base + h * lerp(-0.06f, 0.06f, rnd.nextFloat())
            val y1 = base + h * lerp(-0.06f, 0.06f, rnd.nextFloat())
            val path = Path().apply {
                moveTo(0f, y0)
                cubicTo(
                    w * lerp(0.2f, 0.4f, rnd.nextFloat()), base - h * lerp(0.02f, 0.12f, rnd.nextFloat()),
                    w * lerp(0.6f, 0.8f, rnd.nextFloat()), base + h * lerp(0f, 0.08f, rnd.nextFloat()),
                    w, y1
                )
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            val top = if (pal.dark) pal.soft(lerp(0.30f, 0.11f, t), 0.45f) else pal.soft(lerp(0.74f, 0.46f, t), 0.55f)
            paint.shader = LinearGradient(0f, base - h * 0.06f, 0f, h, top, ColorUtils.blendARGB(top, pal.bg, 0.25f), Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
            paint.shader = null
        }
    }

    /** [n] large leaves growing in from the bottom-left and top-right corners; the middle stays calm. */
    private fun leaves(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        background(c, w, h, pal, true)
        val fill = newPaint()
        val vein = newPaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.004f
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until n) {
            val bottom = i % 3 != 2
            val x = if (bottom) w * lerp(-0.08f, 0.14f, rnd.nextFloat()) else w * lerp(0.9f, 1.08f, rnd.nextFloat())
            val y = if (bottom) h * lerp(0.9f, 1.04f, rnd.nextFloat()) else h * lerp(-0.04f, 0.08f, rnd.nextFloat())
            val angle = if (bottom) lerp(0f, 80f, rnd.nextFloat()) else lerp(190f, 250f, rnd.nextFloat())
            val len = w * lerp(0.42f, 0.78f, rnd.nextFloat())
            val half = len * lerp(0.2f, 0.3f, rnd.nextFloat())
            val path = Path().apply {
                moveTo(0f, 0f)
                cubicTo(-half * 1.3f, -len * 0.28f, -half, -len * 0.76f, 0f, -len)
                cubicTo(half, -len * 0.76f, half * 1.3f, -len * 0.28f, 0f, 0f)
                close()
            }
            fill.color = pal.tone(1 + rnd.nextInt(3), lerp(-18f, 18f, rnd.nextFloat()))
            vein.color = ColorUtils.setAlphaComponent(pal.bg, 150)
            c.save()
            c.translate(x, y)
            c.rotate(angle)
            c.drawPath(path, fill)
            c.drawLine(0f, 0f, 0f, -len * 0.86f, vein)
            c.restore()
        }
    }

    /** A faint star field with [n] constellations. */
    private fun stars(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        background(c, w, h, pal, true)
        val dot = newPaint()
        val star = if (pal.dark) pal.soft(0.90f, 0.5f) else pal.soft(0.30f, 0.6f)
        repeat(60) {
            dot.color = ColorUtils.setAlphaComponent(star, 40 + rnd.nextInt(130))
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, w * lerp(0.0015f, 0.005f, rnd.nextFloat()), dot)
        }
        val line = newPaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.0025f
            color = ColorUtils.setAlphaComponent(star, 85)
        }
        // One constellation per horizontal band, so they never pile up.
        val band = h * 0.82f / n
        for (i in 0 until n) {
            val points = 4 + rnd.nextInt(3)
            val left = w * lerp(0.06f, 0.34f, rnd.nextFloat())
            val span = w * lerp(0.45f, 0.6f, rnd.nextFloat())
            val top = h * 0.11f + band * i
            val height = min(band * 0.75f, w * 0.5f)
            val xs = FloatArray(points) { left + span * (it + rnd.nextFloat() * 0.6f) / points }
            val ys = FloatArray(points) { top + height * rnd.nextFloat() }
            for (k in 1 until points) c.drawLine(xs[k - 1], ys[k - 1], xs[k], ys[k], line)
            for (k in 0 until points) {
                val r = w * lerp(0.006f, 0.011f, rnd.nextFloat())
                dot.color = ColorUtils.setAlphaComponent(star, 35)
                c.drawCircle(xs[k], ys[k], r * 2.6f, dot)
                dot.color = star
                c.drawCircle(xs[k], ys[k], r, dot)
            }
        }
    }

    // ---------------------------------------------------------------- Islamic styles

    /** Onion dome standing on [y], half width [r], with its finial. */
    private fun dome(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
        val path = Path().apply {
            moveTo(x - r, y)
            cubicTo(x - r * 1.25f, y - r * 0.85f, x - r * 0.2f, y - r * 0.95f, x, y - r * 1.5f)
            cubicTo(x + r * 0.2f, y - r * 0.95f, x + r * 1.25f, y - r * 0.85f, x + r, y)
            close()
        }
        c.drawPath(path, p)
        c.drawRect(x - r * 0.025f, y - r * 1.8f, x + r * 0.025f, y - r * 1.45f, p)
        c.drawCircle(x, y - r * 1.82f, r * 0.07f, p)
    }

    /** Minaret of height [mh] and shaft half width [r], standing on [y]. */
    private fun minaret(c: Canvas, p: Paint, x: Float, y: Float, mh: Float, r: Float) {
        c.drawRect(x - r, y - mh, x + r, y, p)
        c.drawRect(x - r * 1.8f, y - mh * 0.72f, x + r * 1.8f, y - mh * 0.72f + r, p)
        c.drawRect(x - r * 1.6f, y - mh, x + r * 1.6f, y - mh + r * 0.8f, p)
        c.drawRect(x - r * 0.7f, y - mh - r * 3f, x + r * 0.7f, y - mh, p)
        dome(c, p, x, y - mh - r * 3f, r * 1.2f)
    }

    /** A mosque silhouette along the bottom with [towers] minarets. */
    private fun mosque(c: Canvas, w: Float, h: Float, p: Paint, rnd: Random, towers: Int) {
        val base = h * 0.86f
        val r = w * lerp(0.18f, 0.23f, rnd.nextFloat())
        val mh = h * lerp(0.28f, 0.34f, rnd.nextFloat())
        if (towers >= 3) minaret(c, p, w * 0.27f, h, mh * 1.12f, w * 0.018f)
        if (towers >= 4) minaret(c, p, w * 0.73f, h, mh * 1.12f, w * 0.018f)
        minaret(c, p, w * 0.11f, h, mh, w * 0.028f)
        minaret(c, p, w * 0.89f, h, mh, w * 0.028f)
        c.drawRect(w * 0.18f, base, w * 0.82f, h, p)
        dome(c, p, w * 0.5f, base, r)
        dome(c, p, w * 0.29f, base + h * 0.05f, r * 0.52f)
        dome(c, p, w * 0.71f, base + h * 0.05f, r * 0.52f)
        c.drawRect(0f, h * 0.95f, w, h, p)
    }

    private fun crescent(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
        val moon = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
        val cut = Path().apply { addCircle(x + r * 0.45f, y - r * 0.2f, r * 0.85f, Path.Direction.CW) }
        moon.op(cut, Path.Op.DIFFERENCE)
        c.drawPath(moon, p)
    }

    private fun sky(c: Canvas, w: Float, h: Float, top: Int, bottom: Int) {
        val p = newPaint()
        p.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
    }

    private fun mosqueSunset(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        if (pal.dark) sky(c, w, h, pal.soft(0.10f, 0.5f), pal.soft(0.34f, 0.55f))
        else sky(c, w, h, pal.soft(0.74f, 0.6f), pal.soft(0.90f, 0.7f))
        val p = newPaint()
        p.color = pal.soft(if (pal.dark) 0.58f else 0.95f, 0.7f)
        c.drawCircle(w * 0.5f, h * lerp(0.56f, 0.62f, rnd.nextFloat()), w * 0.3f, p)
        p.color = pal.soft(if (pal.dark) 0.06f else 0.32f, 0.45f)
        mosque(c, w, h, p, rnd, n)
    }

    /** Crescent and stars over a mosque; [n] sets how many stars. */
    private fun mosqueNight(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        if (pal.dark) sky(c, w, h, pal.soft(0.09f, 0.55f), pal.soft(0.22f, 0.5f))
        else sky(c, w, h, pal.soft(0.62f, 0.5f), pal.soft(0.86f, 0.55f))
        val p = newPaint()
        val light = pal.soft(if (pal.dark) 0.85f else 0.97f, 0.6f)
        repeat(n * 10) {
            p.color = ColorUtils.setAlphaComponent(light, 60 + rnd.nextInt(150))
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.65f, w * lerp(0.0015f, 0.005f, rnd.nextFloat()), p)
        }
        p.color = light
        crescent(c, p, w * lerp(0.25f, 0.75f, rnd.nextFloat()), h * lerp(0.2f, 0.3f, rnd.nextFloat()), w * 0.12f)
        p.color = pal.soft(if (pal.dark) 0.04f else 0.24f, 0.5f)
        mosque(c, w, h, p, rnd, 2)
    }

    private fun archPath(x: Float, y: Float, r: Float, wall: Float) = Path().apply {
        moveTo(x - r, y)
        lineTo(x - r, y - wall)
        cubicTo(x - r, y - wall - r * 0.8f, x - r * 0.25f, y - wall - r * 0.9f, x, y - wall - r * 1.35f)
        cubicTo(x + r * 0.25f, y - wall - r * 0.9f, x + r, y - wall - r * 0.8f, x + r, y - wall)
        lineTo(x + r, y)
        close()
    }

    /** A mihrab arch with [n] frames, opening on a sky with a crescent and a mosque. */
    private fun mihrab(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        sky(c, w, h, pal.soft(if (pal.dark) 0.12f else 0.70f, 0.45f), pal.soft(if (pal.dark) 0.08f else 0.60f, 0.45f))
        val p = newPaint()
        val y = h * 0.88f
        val wall = h * 0.36f
        var r = w * 0.40f
        for (i in 0 until n) {
            p.color = if (i % 2 == 0) pal.soft(if (pal.dark) 0.52f else 0.90f, 0.6f)
            else pal.soft(if (pal.dark) 0.22f else 0.48f, 0.5f)
            c.drawPath(archPath(w / 2f, y, r, wall), p)
            r -= w * 0.022f
        }
        val opening = archPath(w / 2f, y, r, wall)
        p.color = pal.soft(if (pal.dark) 0.16f else 0.93f, 0.6f)
        c.drawPath(opening, p)
        c.save()
        c.clipPath(opening)
        p.color = pal.soft(if (pal.dark) 0.86f else 0.66f, 0.65f)
        crescent(c, p, w * lerp(0.52f, 0.62f, rnd.nextFloat()), h * 0.40f, w * 0.09f)
        p.color = pal.soft(if (pal.dark) 0.34f else 0.42f, 0.4f)
        minaret(c, p, w * 0.30f, y, h * 0.20f, w * 0.022f)
        dome(c, p, w * 0.58f, y - h * 0.03f, w * 0.15f)
        c.drawRect(0f, y - h * 0.03f, w, y, p)
        c.restore()
        p.color = pal.soft(if (pal.dark) 0.52f else 0.90f, 0.6f)
        c.drawRect(w * 0.07f, y, w * 0.93f, y + h * 0.014f, p)
    }

    /** [n] Ramadan lanterns hanging from the top, with a crescent below. */
    private fun lanterns(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        sky(c, w, h, pal.soft(if (pal.dark) 0.10f else 0.84f, 0.5f), pal.soft(if (pal.dark) 0.18f else 0.92f, 0.55f))
        val p = newPaint()
        val metal = pal.soft(if (pal.dark) 0.66f else 0.36f, 0.65f)
        val glass = pal.soft(if (pal.dark) 0.82f else 0.72f, 0.85f)
        repeat(14) {
            p.color = ColorUtils.setAlphaComponent(metal, 50 + rnd.nextInt(100))
            c.drawCircle(rnd.nextFloat() * w, h * lerp(0.5f, 1f, rnd.nextFloat()), w * 0.004f, p)
        }
        p.color = metal
        crescent(c, p, w * lerp(0.2f, 0.35f, rnd.nextFloat()), h * 0.80f, w * 0.13f)
        val slot = w / n
        for (i in 0 until n) {
            val x = slot * (i + 0.5f)
            val y = h * lerp(0.18f, 0.48f, rnd.nextFloat())
            // Unit: the lantern is about 34 units wide and 70 tall.
            val u = min(slot * 0.8f, w * 0.26f) / 34f * lerp(0.75f, 1f, rnd.nextFloat())
            p.color = metal
            c.drawRect(x - u * 0.4f, 0f, x + u * 0.4f, y - u * 32f, p)
            p.color = ColorUtils.setAlphaComponent(glass, 40)
            c.drawCircle(x, y + u * 4f, u * 32f, p)
            p.color = metal
            dome(c, p, x, y - u * 12f, u * 12f)
            val body = Path().apply {
                moveTo(x - u * 12f, y - u * 12f)
                lineTo(x + u * 12f, y - u * 12f)
                lineTo(x + u * 17f, y + u * 4f)
                lineTo(x + u * 10f, y + u * 28f)
                lineTo(x - u * 10f, y + u * 28f)
                lineTo(x - u * 17f, y + u * 4f)
                close()
            }
            c.drawPath(body, p)
            c.drawRect(x - u * 8f, y + u * 28f, x + u * 8f, y + u * 32f, p)
            val pane = Path().apply {
                moveTo(x - u * 8f, y - u * 7f)
                lineTo(x + u * 8f, y - u * 7f)
                lineTo(x + u * 11f, y + u * 5f)
                lineTo(x + u * 6f, y + u * 23f)
                lineTo(x - u * 6f, y + u * 23f)
                lineTo(x - u * 11f, y + u * 5f)
                close()
            }
            p.color = glass
            c.drawPath(pane, p)
            p.color = metal
            c.drawRect(x - u * 0.6f, y - u * 7f, x + u * 0.6f, y + u * 23f, p)
            c.drawRect(x - u * 11f, y + u * 4.4f, x + u * 11f, y + u * 5.6f, p)
        }
    }

    // ---------------------------------------------------------------- chemistry styles

    /** One large ball-and-stick molecule of [n] bonded atoms (plus the central one). */
    private fun molecule(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        sky(c, w, h, pal.soft(if (pal.dark) 0.09f else 0.92f, 0.4f), pal.soft(if (pal.dark) 0.14f else 0.86f, 0.45f))
        val xs = FloatArray(n + 1)
        val ys = FloatArray(n + 1)
        val parent = IntArray(n + 1)
        xs[0] = w * 0.5f
        ys[0] = h * 0.60f
        val start = rnd.nextFloat() * TWO_PI
        for (i in 1..n) {
            val inner = i <= 3
            // the first three surround the center, the others grow outward from them
            parent[i] = if (inner) 0 else i - 3
            val from = parent[i]
            val a = if (inner) start + TWO_PI * (i - 1) / 3f
            else start + TWO_PI * (i - 4) / 3f + if (i % 2 == 0) 0.8f else -0.8f
            val bond = w * (if (inner) 0.23f else 0.19f)
            xs[i] = xs[from] + bond * cos(a)
            ys[i] = ys[from] + bond * sin(a)
        }
        val stick = newPaint().apply {
            strokeWidth = w * 0.03f
            color = pal.soft(if (pal.dark) 0.36f else 0.66f, 0.3f)
        }
        for (i in 1..n) c.drawLine(xs[parent[i]], ys[parent[i]], xs[i], ys[i], stick)
        val ball = newPaint()
        for (i in 0..n) {
            val r = w * (if (i == 0) 0.11f else if (i <= 3) lerp(0.065f, 0.085f, rnd.nextFloat()) else 0.055f)
            val color = if (i == 0) pal.tone(if (pal.dark) 4 else 3) else pal.tone(2 + i % 2, if (i % 3 == 0) 45f else -15f)
            ball.shader = RadialGradient(
                xs[i] - r * 0.3f, ys[i] - r * 0.3f, r * 1.5f,
                ColorUtils.blendARGB(color, pal.rim, 0.3f), color, Shader.TileMode.CLAMP
            )
            c.drawCircle(xs[i], ys[i], r, ball)
        }
    }

    /** [n] fused benzene rings, with two faint ones far behind. */
    private fun benzene(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        sky(c, w, h, pal.soft(if (pal.dark) 0.10f else 0.90f, 0.45f), pal.soft(if (pal.dark) 0.15f else 0.84f, 0.5f))
        val r = w * 0.155f
        val dx = r * sqrt(3f)
        val px = floatArrayOf(0f, dx, dx / 2f, -dx / 2f, dx * 1.5f)
        val py = floatArrayOf(0f, 0f, r * 1.5f, r * 1.5f, r * 1.5f)
        var minX = px[0]
        var maxX = px[0]
        for (i in 0 until n) {
            minX = min(minX, px[i])
            maxX = max(maxX, px[i])
        }
        val ox = w / 2f - (minX + maxX) / 2f
        val oy = h * lerp(0.54f, 0.62f, rnd.nextFloat())
        val bond = newPaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.014f
            strokeJoin = Paint.Join.ROUND
            color = pal.soft(if (pal.dark) 0.68f else 0.34f, 0.45f)
        }
        val circle = newPaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.01f
            color = pal.tone(if (pal.dark) 4 else 3, 35f)
        }
        fun ring(x: Float, y: Float, radius: Float) {
            val path = Path()
            polygon(path, x, y, radius, 6, -PI_F / 2f)
            c.drawPath(path, bond)
        }
        for (i in 0 until n) {
            ring(ox + px[i], oy + py[i], r)
            c.drawCircle(ox + px[i], oy + py[i], r * 0.54f, circle)
        }
        bond.alpha = 70
        ring(w * lerp(0.70f, 0.82f, rnd.nextFloat()), h * 0.27f, r * 0.6f)
        ring(w * lerp(0.16f, 0.28f, rnd.nextFloat()), h * 0.34f, r * 0.4f)
    }

    /** A glowing nucleus with [n] orbits and one electron on each. */
    private fun atom(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        sky(c, w, h, pal.soft(if (pal.dark) 0.08f else 0.91f, 0.5f), pal.soft(if (pal.dark) 0.14f else 0.84f, 0.5f))
        val cx = w * 0.5f
        val cy = h * 0.57f
        val a = w * 0.40f
        val b = w * 0.15f
        val orbit = newPaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.006f
            color = pal.soft(if (pal.dark) 0.62f else 0.45f, 0.45f)
        }
        val dot = newPaint()
        val turn = rnd.nextFloat() * 180f
        for (i in 0 until n) {
            c.save()
            c.rotate(turn + 180f * i / n, cx, cy)
            c.drawOval(RectF(cx - a, cy - b, cx + a, cy + b), orbit)
            val t = rnd.nextFloat() * TWO_PI
            dot.color = pal.tone(if (pal.dark) 4 else 3, -30f + 40f * i)
            c.drawCircle(cx + a * cos(t), cy + b * sin(t), w * 0.028f, dot)
            c.restore()
        }
        val core = pal.tone(if (pal.dark) 4 else 3, 35f)
        dot.color = ColorUtils.setAlphaComponent(core, 45)
        c.drawCircle(cx, cy, w * 0.13f, dot)
        dot.color = core
        c.drawCircle(cx, cy, w * 0.07f, dot)
    }

    // ---------------------------------------------------------------- original styles

    private fun blobs(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, d: Float) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val sizeScale = lerp(1f, 0.6f, d)
        repeat(n) { i ->
            val cx = w * ((if (i % 2 == 0) 0.2f else 0.8f) + (rnd.nextFloat() - 0.5f) * 0.3f)
            val cy = h * ((i + 0.5f) / n + (rnd.nextFloat() - 0.5f) * 0.1f)
            val radius = w * (0.65f + rnd.nextFloat() * 0.45f) * sizeScale
            val color = pal.tone(1 + rnd.nextInt(3), (rnd.nextInt(3) - 1) * 18f)
            paint.shader = RadialGradient(
                cx, cy, radius,
                ColorUtils.setAlphaComponent(color, 235),
                ColorUtils.setAlphaComponent(color, 0),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, radius, paint)
        }
    }

    private fun shapes(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, d: Float, pool: Array<ShapeKind>) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        // One shape per grid cell: never on top of each other, with room to breathe.
        val cw = w / 3f
        val ch = h / 6f
        val cells = (0 until 15).shuffled(rnd).take(n)
        for (cell in cells) {
            val cx = cw * (cell % 3 + 0.5f + (rnd.nextFloat() - 0.5f) * 0.12f)
            val cy = ch * (cell / 3 + 1.5f + (rnd.nextFloat() - 0.5f) * 0.12f)
            val radius = min(cw, ch) * lerp(0.28f, 0.40f, rnd.nextFloat())
            val rotation = rnd.nextFloat() * 360f
            val kind = pool[rnd.nextInt(pool.size)]
            val color = pal.tone(1 + rnd.nextInt(3), (rnd.nextInt(3) - 1) * 16f)
            drawShape(c, paint, kind, cx, cy, radius, rotation, color, ColorUtils.blendARGB(color, pal.bg, 0.3f))
        }
    }

    private val organicKinds = arrayOf(
        ShapeKind.EGG, ShapeKind.DROP, ShapeKind.BLOB, ShapeKind.OVAL, ShapeKind.SQUIRCLE, ShapeKind.EGG
    )

    /** Huge flat organic shapes cropped by the screen edges, one accent color. */
    private fun organic(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        c.drawColor(pal.bg)
        val paint = newPaint()
        val colors = intArrayOf(pal.tone(3), pal.neutral(1), pal.tone(1), pal.neutral(2), pal.tone(2))
        val firstSide = rnd.nextBoolean()
        for (i in 0 until n) {
            val left = if (i % 2 == 0) firstSide else !firstSide
            val cx = if (left) w * (-0.08f + rnd.nextFloat() * 0.18f) else w * (0.9f + rnd.nextFloat() * 0.18f)
            val cy = h * ((i + 0.5f) / n + (rnd.nextFloat() - 0.5f) * 0.12f)
            val radius = w * (0.34f + rnd.nextFloat() * 0.18f) * (if (n > 3) 0.85f else 1f)
            val rotation = (rnd.nextFloat() - 0.5f) * 50f + (if (rnd.nextBoolean()) 180f else 0f)
            val kind = pool[rnd.nextInt(pool.size)]
            val color = colors[i % colors.size]
            flat(c, paint, kind, cx, cy, radius, rotation, color, 1f, 1.05f + rnd.nextFloat() * 0.25f)
        }
    }

    /** Soft diagonal glowing light in a hazy backdrop. */
    private fun aurora(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        c.drawColor(pal.haze)
        val paint = newPaint()
        var firstX = w * 0.4f
        var firstY = h * 0.3f
        for (k in 0 until n) {
            val cx = w * (0.15f + 0.7f * rnd.nextFloat())
            val cy = h * (0.18f + 0.6f * (k + rnd.nextFloat()) / n)
            if (k == 0) {
                firstX = cx
                firstY = cy
            }
            val rad = w * (0.7f + 0.8f * rnd.nextFloat())
            val color = pal.tone(3 + rnd.nextInt(2), (rnd.nextInt(3) - 1) * 24f)
            c.save()
            c.rotate(-35f + (rnd.nextFloat() - 0.5f) * 20f, cx, cy)
            c.scale(1f, 0.45f + 0.25f * rnd.nextFloat(), cx, cy)
            paint.shader = RadialGradient(
                cx, cy, rad,
                ColorUtils.setAlphaComponent(color, 235),
                ColorUtils.setAlphaComponent(color, 0),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, rad, paint)
            c.restore()
        }
        // Bright core on the first glow.
        val core = pal.tone(1)
        paint.shader = RadialGradient(
            firstX, firstY, w * 0.55f,
            ColorUtils.setAlphaComponent(core, if (pal.dark) 150 else 110),
            ColorUtils.setAlphaComponent(core, 0),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(firstX, firstY, w * 0.55f, paint)
        // Fade to the backdrop at the bottom.
        paint.shader = LinearGradient(
            0f, h * 0.55f, 0f, h,
            ColorUtils.setAlphaComponent(pal.haze, 0), pal.haze, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    /** Tilted grid of rounded tiles and pills. */
    private fun tiles(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        c.drawColor(pal.tone(3))
        val paint = newPaint()
        val cell = sqrt(w * h / n)
        val gap = cell * 0.14f
        val diag = hypot(w, h)
        val cells = ceil(diag / cell).toInt() + 1
        val x0 = w / 2f - diag / 2f
        val y0 = h / 2f - diag / 2f
        val rect = RectF()
        val toneIdx = intArrayOf(0, 1, 2, 4)
        c.save()
        c.rotate(-15f, w / 2f, h / 2f)
        for (row in 0 until cells) {
            var col = 0
            while (col < cells) {
                val roll = rnd.nextFloat()
                val span = if (roll < 0.22f) 2 else 1
                val skip = false
                val choice = rnd.nextInt(8)
                val idx = toneIdx[rnd.nextInt(toneIdx.size)]
                val shift = (rnd.nextInt(3) - 1) * 18f
                val neutralIdx = rnd.nextInt(5)
                val cornerJitter = rnd.nextFloat()
                if (!skip) {
                    val x = x0 + col * cell
                    val y = y0 + row * cell
                    rect.set(x + gap / 2f, y + gap / 2f, x + span * cell - gap / 2f, y + cell - gap / 2f)
                    paint.shader = null
                    paint.color = if (choice < 6) pal.tone(idx, shift * 0.4f) else pal.neutral(neutralIdx / 2)
                    val radius = if (span == 2) cell * 0.5f else cell * (0.16f + 0.14f * cornerJitter)
                    c.drawRoundRect(rect, radius, radius, paint)
                }
                col += span
            }
        }
        c.restore()
    }

    private val contourKinds = arrayOf(
        ShapeKind.CIRCLE, ShapeKind.SQUIRCLE, ShapeKind.COOKIE12, ShapeKind.FLOWER, ShapeKind.SOFT_BURST
    )

    /**
     * Two stacks of nested shapes (one group at the top, one at the bottom) with the same calm
     * tone ramp: big outer shape fading to a small strong core. Every wave uses ONE shape and the
     * two groups are kept apart, they never touch each other.
     */
    private fun contour(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val kind = pool[rnd.nextInt(pool.size)]
        val mirror = rnd.nextBoolean()
        val shift = (rnd.nextInt(3) - 1) * 22f
        val ax = floatArrayOf(0.05f, 0.95f)
        val ay = floatArrayOf(0.16f, 0.84f)
        val cxs = FloatArray(2)
        val cys = FloatArray(2)
        val outers = FloatArray(2)
        for (g in 0..1) {
            cxs[g] = (if (mirror) 1f - ax[g] else ax[g]) * w
            cys[g] = (ay[g] + (rnd.nextFloat() - 0.5f) * 0.04f) * h
            outers[g] = w * (if (g == 0) 0.95f else 0.78f) * (0.9f + 0.2f * rnd.nextFloat())
        }
        // Keep a clear gap between the biggest layers of the two groups.
        val dist = hypot(cxs[0] - cxs[1], cys[0] - cys[1])
        val room = (dist - w * 0.08f) / 1.08f
        val total = outers[0] + outers[1]
        if (total > room) {
            val k = room / total
            outers[0] *= k
            outers[1] *= k
        }
        for (g in 0..1) {
            val outer = outers[g]
            val inner = min(w * (0.12f + 0.06f * rnd.nextFloat()), outer * 0.4f)
            for (i in 0 until n) {
                val t = if (n <= 1) 0f else i.toFloat() / (n - 1)
                val radius = lerp(outer, inner, t)
                val color = ColorUtils.blendARGB(pal.tone(1, shift), pal.tone(3, shift), t)
                val lighter = ColorUtils.blendARGB(color, pal.bg, 0.3f)
                c.save()
                c.translate(cxs[g], cys[g])
                paint.shader = LinearGradient(0f, -radius, 0f, radius, lighter, color, Shader.TileMode.CLAMP)
                paint.pathEffect = Shapes.effect(kind, radius)
                c.drawPath(Shapes.path(kind, radius), paint)
                paint.pathEffect = null
                c.restore()
            }
        }
        paint.shader = null
    }

    private val pastelKinds = arrayOf(
        ShapeKind.CIRCLE, ShapeKind.WEDGE, ShapeKind.DROP, ShapeKind.SQUIRCLE, ShapeKind.OVAL, ShapeKind.CIRCLE
    )

    /** Overlapping soft circles, wedges and drops weighted toward the bottom. */
    private fun pastel(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h * 0.6f, pal.tone(1), pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        val radii = FloatArray(n) { w * (0.1f + 0.4f * rnd.nextFloat().pow(1.6f)) }
        radii.sortDescending()
        for (i in 0 until n) {
            val cx = w * ((if (i % 2 == 0) 0.2f else 0.8f) + (rnd.nextFloat() - 0.5f) * 0.3f)
            val cy = h * (0.48f + 0.5f * (i + rnd.nextFloat() * 0.5f) / n)
            val kind = pool[rnd.nextInt(pool.size)]
            val rotation = rnd.nextFloat() * 360f
            val color = when (rnd.nextInt(4)) {
                0 -> ColorUtils.blendARGB(pal.tone(3, 30f), pal.bg, 0.4f)
                1 -> pal.tone(0, (rnd.nextInt(3) - 1) * 40f)
                2 -> pal.tone(2, (rnd.nextInt(3) - 1) * 40f)
                else -> pal.tone(1, (rnd.nextInt(3) - 1) * 30f)
            }
            flat(c, paint, kind, cx, cy, radii[i], rotation, color)
        }
    }

    private val edgeKinds = arrayOf(
        ShapeKind.CIRCLE, ShapeKind.SQUIRCLE, ShapeKind.SCALLOP, ShapeKind.COOKIE9,
        ShapeKind.FLOWER, ShapeKind.PENTAGON, ShapeKind.SUNNY, ShapeKind.BLOB
    )

    /** Big flat Material-style shapes cropped by the left and right edges. */
    private fun edge(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, d: Float, pool: Array<ShapeKind>) {
        c.drawColor(pal.field)
        val paint = newPaint()
        val colors = intArrayOf(
            pal.tone(3), pal.tone(1), ColorUtils.blendARGB(pal.field, pal.ink, 0.10f),
            pal.tone(2), pal.neutral(1), pal.tone(4)
        )
        val firstSide = rnd.nextBoolean()
        val offset = rnd.nextInt(pool.size)
        val base = lerp(0.34f, 0.19f, d)
        for (i in 0 until n) {
            val left = if (i % 2 == 0) firstSide else !firstSide
            val kind = pool[(offset + i) % pool.size]
            val cx = if (left) w * (rnd.nextFloat() * 0.06f) else w * (0.94f + rnd.nextFloat() * 0.06f)
            val cy = h * ((i + 0.5f) / n) + (rnd.nextFloat() - 0.5f) * h * 0.05f
            val radius = w * base * (0.85f + rnd.nextFloat() * 0.35f)
            val rotation = if (kind == ShapeKind.SQUIRCLE) 45f else rnd.nextFloat() * 360f
            flat(c, paint, kind, cx, cy, radius, rotation, colors[i % colors.size])
        }
    }

    private val glassKinds = arrayOf(ShapeKind.CIRCLE, ShapeKind.SQUIRCLE, ShapeKind.DROP, ShapeKind.BLOB, ShapeKind.OVAL)

    /** Very fine light and dark specks, gives flat colors a soft paper / concrete feel. */
    private fun speckle(c: Canvas, w: Float, h: Float, rnd: Random, pal: Palette) {
        val paint = newPaint()
        val stroke = max(1f, w / 700f)
        paint.strokeWidth = stroke
        val total = ((w * h) / (stroke * stroke * 90f)).toInt().coerceIn(1000, 30000)
        for (pass in 0..1) {
            val pts = FloatArray(total * 2)
            for (i in 0 until total) {
                pts[2 * i] = rnd.nextFloat() * w
                pts[2 * i + 1] = rnd.nextFloat() * h
            }
            paint.color = ColorUtils.setAlphaComponent(if (pass == 0) pal.rim else pal.bg, 22)
            c.drawPoints(pts, paint)
        }
    }

    /** A shape lit from the top-left: soft shadow, gradient face and a thin bright rim. */
    private fun drawLit(
        c: Canvas, paint: Paint, kind: ShapeKind,
        cx: Float, cy: Float, r: Float, rot: Float,
        light: Int, deep: Int, rim: Int,
        sx: Float = 1f, sy: Float = 1f
    ) {
        val path = Shapes.path(kind, r)
        c.save()
        c.translate(cx, cy)
        c.rotate(rot)
        if (sx != 1f || sy != 1f) c.scale(sx, sy)
        paint.pathEffect = Shapes.effect(kind, r)
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0x50000000
        paint.maskFilter = BlurMaskFilter(max(1f, r * 0.07f), BlurMaskFilter.Blur.NORMAL)
        c.save()
        c.translate(r * 0.03f, r * 0.05f)
        c.drawPath(path, paint)
        c.restore()
        paint.maskFilter = null
        paint.shader = LinearGradient(-r, -r, r, r, light, deep, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.2f, r * 0.012f)
        paint.color = rim
        c.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.pathEffect = null
        c.restore()
    }

    /** Big translucent frosted-glass shapes over soft colored glows. */
    private fun glass(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.tone(3), pal.tone(1, 40f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        for (k in 0 until 3) {
            val cx = w * rnd.nextFloat()
            val cy = h * rnd.nextFloat()
            val rad = w * (0.6f + 0.5f * rnd.nextFloat())
            val color = pal.tone(4, (k - 1) * 40f)
            paint.shader = RadialGradient(
                cx, cy, rad,
                ColorUtils.setAlphaComponent(color, 210),
                ColorUtils.setAlphaComponent(color, 0),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, rad, paint)
        }
        paint.shader = null
        val shrink = if (n > 6) 0.8f else 1f
        for (i in 0 until n) {
            val r = w * (0.22f + 0.16f * rnd.nextFloat()) * shrink
            val cx = w * ((if (i % 2 == 0) 0.22f else 0.78f) + (rnd.nextFloat() - 0.5f) * 0.2f)
            val cy = h * (0.12f + 0.76f * (i + 0.5f) / n)
            val base = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 35f)
            val kind = pool[rnd.nextInt(pool.size)]
            val path = Shapes.path(kind, r)
            c.save()
            c.translate(cx, cy)
            c.rotate(rnd.nextFloat() * 360f)
            paint.pathEffect = Shapes.effect(kind, r)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                -r, -r, r, r,
                ColorUtils.setAlphaComponent(pal.rim, 120),
                ColorUtils.setAlphaComponent(base, 60),
                Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(1.2f, r * 0.012f)
            paint.color = ColorUtils.setAlphaComponent(pal.rim, 170)
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            paint.pathEffect = null
            c.restore()
        }
    }

    private fun softBackground(c: Canvas, w: Float, h: Float, pal: Palette) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
    }

    /** Flowing ribbons of medium-thick colored lines: one harmonious ramp, with a warm touch at one end. */
    private fun flow(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val density = ((n - 6) / 34f).coerceIn(0f, 1f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = w * lerp(0.0085f, 0.0045f, density)
        val centerY = h * (0.35f + 0.3f * rnd.nextFloat())
        val bandH = h * (0.22f + 0.12f * rnd.nextFloat())
        val amp = h * (0.05f + 0.05f * rnd.nextFloat())
        val freq = 1f + 0.8f * rnd.nextFloat()
        val phase = rnd.nextFloat() * TWO_PI
        val tilt = (rnd.nextFloat() - 0.5f) * h * 0.2f
        val shift = (rnd.nextInt(3) - 1) * 20f
        val steps = 56
        val path = Path()
        for (i in 0 until n) {
            val t = i.toFloat() / (n - 1)
            path.reset()
            for (s in 0..steps) {
                val u = s.toFloat() / steps
                val x = -w * 0.05f + u * w * 1.1f
                val spread = (t - 0.5f) * bandH * (0.6f + 0.8f * u)
                val wave = amp * (0.5f + t) * sin(TWO_PI * freq * u + phase + t * 1.6f)
                val y = centerY + spread + tilt * (u - 0.5f) + wave
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            // neighbouring lines move gently through the hue wheel, so the band reads as one gradient
            val hs = shift + lerp(-28f, 28f, t)
            val mid = sin(PI.toFloat() * t)
            val base = ColorUtils.blendARGB(pal.tone(2, hs), pal.tone(4, hs), 0.3f + 0.5f * mid)
            val left = ColorUtils.blendARGB(base, pal.tone(1, hs - 18f), 0.4f)
            val right = ColorUtils.blendARGB(base, pal.tone(3, hs + 24f), 0.35f)
            val alpha = (150 + 100 * mid).roundToInt().coerceIn(120, 255)
            paint.shader = LinearGradient(
                0f, 0f, w, 0f,
                ColorUtils.setAlphaComponent(left, alpha), ColorUtils.setAlphaComponent(right, alpha),
                Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
        }
        paint.shader = null
        paint.style = Paint.Style.FILL
    }

    // ---------------------------------------------------------------- Islamic ornament

    private fun polygon(path: Path, cx: Float, cy: Float, r: Float, sides: Int, start: Float) {
        path.reset()
        for (k in 0 until sides) {
            val a = start + TWO_PI * k / sides
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun starPolygon(path: Path, cx: Float, cy: Float, rOut: Float, rIn: Float, points: Int, start: Float) {
        path.reset()
        for (k in 0 until points * 2) {
            val a = start + PI_F * k / points
            val r = if (k % 2 == 0) rOut else rIn
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun fillStroke(c: Canvas, paint: Paint, path: Path, fill: Int, line: Int, lineW: Float) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = fill
        c.drawPath(path, paint)
        if (lineW > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = lineW
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = line
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
    }

    /**
     * Islamic geometric ornament as seen on mosques and palaces: the classic eight-pointed star
     * set in regular octagons, with small star-and-cross tiles between them (4.8.8 tiling).
     */
    private fun ornament(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val path = Path()
        val s = w / n
        val oct = s / (2f * cos(PI_F / 8f))
        val tip = s * 0.5f * 0.96f
        val notch = tip * 0.7654f
        val dia = s * 0.2929f
        val rows = ceil(h / s).toInt() + 3
        val oy = h / 2f - (rows - 1) / 2f * s
        val lineW = max(1.2f, s * 0.012f)
        val line = ColorUtils.setAlphaComponent(pal.ink, if (pal.dark) 85 else 75)
        val starMix = if (pal.dark) 0.30f else 0.60f
        val diamondBase = pal.tone(3)

        // the small cross tiles between the octagons
        for (j in -1..rows) {
            for (i in -1..n) {
                val cx = s * (i + 1f)
                val cy = oy + j * s + s / 2f
                polygon(path, cx, cy, dia, 4, 0f)
                fillStroke(c, paint, path, diamondBase, line, lineW)
            }
        }
        // octagons with their eight-pointed star and rosette
        for (j in -1..rows) {
            for (i in -1..n) {
                val cx = s * (i + 0.5f)
                val cy = oy + j * s
                val color = if (((i + j) and 1) == 0) pal.tone(1) else pal.tone(2)
                polygon(path, cx, cy, oct, 8, PI_F / 8f)
                fillStroke(c, paint, path, color, line, lineW)
                starPolygon(path, cx, cy, tip, notch, 8, 0f)
                fillStroke(c, paint, path, ColorUtils.blendARGB(color, pal.rim, starMix), line, lineW)
            }
        }
        paint.style = Paint.Style.FILL
        paint.color = -0x1000000
        paint.shader = LinearGradient(
            0f, h * 0.08f, 0f, h * 0.48f,
            pal.bg, ColorUtils.setAlphaComponent(pal.bg, 0), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h * 0.48f, paint)
        paint.shader = null
    }

    // ---------------------------------------------------------------- Ripples

    private fun waveRing(path: Path, cx: Float, cy: Float, radius: Float, amp: Float, phase: Float) {
        path.reset()
        val steps = 180
        for (i in 0..steps) {
            val th = TWO_PI * i / steps
            val k = 1f + amp * sin(2f * th + phase) + 0.6f * amp * sin(3f * th + phase * 1.7f)
            val x = cx + radius * k * cos(th)
            val y = cy + radius * k * sin(th)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    /**
     * Flowing waves around a far corner: a calm inner field, a light band, a deep band and then
     * many fine ripples in a neighbouring hue.
     */
    private fun ripples(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        val flipX = rnd.nextBoolean()
        val flipY = rnd.nextBoolean()
        val sign = if (rnd.nextBoolean()) 1f else -1f
        val innerShift = 20f * sign
        val outerShift = 32f * sign
        val cx = w * (-0.10f + 0.20f * rnd.nextFloat())
        val cy = h * (-0.08f + 0.08f * rnd.nextFloat())
        val base = h * (0.40f + 0.06f * rnd.nextFloat())
        val t1 = h * (0.050f + 0.015f * rnd.nextFloat())
        val t2 = h * (0.055f + 0.020f * rnd.nextFloat())
        val amp = 0.018f + 0.014f * rnd.nextFloat()
        val phase = rnd.nextFloat() * TWO_PI
        val reach = hypot(w, h) * 1.15f
        val path = Path()

        c.save()
        c.scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f, w / 2f, h / 2f)

        // outer field
        paint.shader = LinearGradient(
            0f, 0f, w, h, pal.tone(0, outerShift), pal.tone(2, outerShift), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // fine ripples, closer together near the deep band
        val start = base + t1 + t2
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (k in 0 until n) {
            val f = (k + 1f) / (n + 1f)
            val radius = start + (reach - start) * f.pow(1.5f)
            waveRing(path, cx, cy, radius, amp * 0.8f, phase + k * 0.07f)
            paint.strokeWidth = max(1.8f, w * 0.006f * (1f - 0.6f * f))
            val light = k % 2 == 0
            val color = if (light) {
                ColorUtils.blendARGB(pal.tone(1, outerShift), pal.rim, 0.7f)
            } else {
                ColorUtils.blendARGB(pal.tone(3, outerShift), pal.bg, 0.2f)
            }
            paint.color = ColorUtils.setAlphaComponent(color, if (light) (if (pal.dark) 120 else 200) else 110)
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL

        // deep band
        val deep = if (pal.dark) {
            ColorUtils.blendARGB(pal.tone(3, innerShift), pal.bg, 0.45f)
        } else {
            ColorUtils.blendARGB(pal.tone(4, innerShift), pal.ink, 0.5f)
        }
        waveRing(path, cx, cy, base + t1 + t2, amp, phase + 0.5f)
        paint.shader = LinearGradient(
            0f, 0f, w, h, deep, ColorUtils.blendARGB(deep, pal.tone(3, innerShift), 0.35f), Shader.TileMode.CLAMP
        )
        c.drawPath(path, paint)

        // light band with a livelier edge
        val lightBand = if (pal.dark) ColorUtils.blendARGB(pal.tone(3, innerShift), pal.rim, 0.3f) else pal.rim
        waveRing(path, cx, cy, base + t1, amp * 1.5f, phase + 1.3f)
        paint.shader = LinearGradient(
            0f, 0f, w, h, lightBand, ColorUtils.blendARGB(lightBand, pal.tone(1, innerShift), 0.4f), Shader.TileMode.CLAMP
        )
        c.drawPath(path, paint)

        // inner field
        waveRing(path, cx, cy, base, amp, phase)
        paint.shader = LinearGradient(
            0f, 0f, w, h, pal.tone(2, innerShift), pal.tone(1, innerShift), Shader.TileMode.CLAMP
        )
        c.drawPath(path, paint)
        paint.shader = null
        c.restore()
    }

    // ---------------------------------------------------------------- Liquid glass

    /** Smooth closed shape: every corner of the polygon [v] (x,y pairs) is rounded away. */
    private fun rounded(v: FloatArray): Path {
        val n = v.size / 2
        val f = 0.46f
        val path = Path()
        for (i in 0 until n) {
            val p = (i + n - 1) % n
            val q = (i + 1) % n
            val x = v[2 * i]
            val y = v[2 * i + 1]
            val ax = lerp(x, v[2 * p], f)
            val ay = lerp(y, v[2 * p + 1], f)
            if (i == 0) path.moveTo(ax, ay) else path.lineTo(ax, ay)
            path.quadTo(x, y, lerp(x, v[2 * q], f), lerp(y, v[2 * q + 1], f))
        }
        path.close()
        return path
    }

    /** Random rounded triangle / square / pentagon around (cx, cy). */
    private fun pebble(rnd: Random, cx: Float, cy: Float, rx: Float, ry: Float, sides: Int): Path {
        val rot = rnd.nextFloat() * TWO_PI
        val v = FloatArray(sides * 2)
        for (k in 0 until sides) {
            val a = rot + TWO_PI * (k + (rnd.nextFloat() - 0.5f) * 0.35f) / sides
            val m = (if (sides == 3) 1.55f else 1.3f) * (0.88f + 0.24f * rnd.nextFloat())
            v[2 * k] = cx + rx * m * cos(a)
            v[2 * k + 1] = cy + ry * m * sin(a)
        }
        return rounded(v)
    }

    /** One sheet of glass: soft shadow, gradient face, inner glow and a rim that catches the light. */
    private fun pane(c: Canvas, w: Float, path: Path, face: Shader, rim: Int, alpha: Int = 255) {
        val paint = newPaint()
        paint.color = 0x500A0A1E
        paint.maskFilter = BlurMaskFilter(w * 0.04f, BlurMaskFilter.Blur.NORMAL)
        c.save()
        c.translate(w * 0.012f, w * 0.025f)
        c.drawPath(path, paint)
        c.restore()
        paint.maskFilter = null

        paint.color = -0x1000000
        paint.alpha = alpha
        paint.shader = face
        c.drawPath(path, paint)

        val b = RectF()
        path.computeBounds(b, true)
        paint.alpha = 255
        paint.style = Paint.Style.STROKE
        paint.shader = LinearGradient(
            b.left, b.top, b.right, b.bottom,
            ColorUtils.setAlphaComponent(rim, 245), ColorUtils.setAlphaComponent(rim, 40),
            Shader.TileMode.CLAMP
        )
        // inner glow, kept inside the pane
        c.save()
        c.clipPath(path)
        paint.strokeWidth = w * 0.03f
        paint.alpha = 110
        paint.maskFilter = BlurMaskFilter(w * 0.012f, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(path, paint)
        c.restore()
        paint.maskFilter = null
        paint.alpha = 255
        paint.strokeWidth = max(1.2f, w * 0.0045f)
        c.drawPath(path, paint)
    }

    /** Glossy 3D glass: two big sheets, a frosted lens between them and [n] drops inside the lens. */
    private fun liquid(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        fun tint(l: Float, s: Float = 0.5f): Int {
            val light = when {
                !pal.dark -> l
                l > 0.6f -> l - 0.42f
                else -> l * 0.6f + 0.04f
            }
            return pal.soft(light, s)
        }
        fun jitter(a: Float) = (rnd.nextFloat() - 0.5f) * a
        fun grad(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int) =
            LinearGradient(x0, y0, x1, y1, a, b, Shader.TileMode.CLAMP)
        fun scaled(vararg p: Float) = rounded(FloatArray(p.size) { p[it] * if (it % 2 == 0) w else h })
        val rim = pal.soft(if (pal.dark) 0.82f else 0.95f, 0.6f)

        val backdrop = newPaint()
        backdrop.shader = grad(0f, 0f, w * 0.6f, h, tint(0.52f, 0.25f), tint(0.86f, 0.2f))
        c.drawRect(0f, 0f, w, h, backdrop)

        c.save()
        if (rnd.nextBoolean()) c.scale(-1f, 1f, w / 2f, h / 2f)

        val top = scaled(
            -0.7f, -0.3f, 0.5f + jitter(0.15f), -0.12f, 0.93f + jitter(0.14f), 0.22f + jitter(0.06f),
            0.78f, 0.36f + jitter(0.06f), -0.2f, 0.55f + jitter(0.08f), -0.8f, 0.5f
        )
        pane(c, w, top, grad(w * 0.1f, 0f, 0f, h * 0.55f, tint(0.66f, 0.45f), tint(0.17f, 0.55f)), rim)

        val bottom = scaled(
            -0.6f, 0.74f + jitter(0.06f), 0.3f + jitter(0.2f), 0.57f + jitter(0.05f),
            0.85f, 0.66f + jitter(0.08f), 1.5f, 0.92f, 1.4f, 1.35f, -0.6f, 1.35f
        )
        pane(c, w, bottom, grad(0f, h * 0.6f, w, h * 0.85f, tint(0.18f), tint(0.7f, 0.55f)), rim)

        val cx = w * (0.6f + jitter(0.16f))
        val cy = h * (0.47f + jitter(0.07f))
        val lens = pebble(rnd, cx, cy, w * 0.5f, w * 0.52f, intArrayOf(3, 4, 4, 5)[rnd.nextInt(4)])
        pane(
            c, w, lens,
            grad(cx - w * 0.5f, cy, cx + w * 0.5f, cy - h * 0.1f, tint(0.68f, 0.45f), tint(0.82f, 0.35f)),
            rim, 225
        )

        c.save()
        c.clipPath(lens)
        val start = -PI_F * 0.65f + jitter(0.5f)
        for (i in 0 until n) {
            val a = start + TWO_PI * i / max(n, 2)
            val x = cx + w * 0.25f * cos(a)
            val y = cy + w * 0.32f * sin(a)
            val size = w * (if (n < 3) 0.29f else 0.23f) * (if (i == 0) 1f else 0.85f)
            val drop = pebble(rnd, x, y, size, size * (0.7f + 0.3f * rnd.nextFloat()), 3 + rnd.nextInt(3) / 2)
            val from = if (i % 2 == 0) tint(0.2f, 0.55f) else tint(0.4f, 0.55f)
            val to = if (i % 2 == 0) tint(0.46f) else tint(0.7f)
            pane(c, w, drop, grad(x - size, y + size, x + size, y - size, from, to), rim)
        }
        c.restore()
        c.restore()
    }
}
