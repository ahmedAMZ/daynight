package com.dualwallpaper.app

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class GenStyle {
    BLOBS, RINGS, SHAPES, BANDS,
    ORGANIC, AURORA, TILES, CONTOUR, PASTEL, GRAIN, EDGE,
    DISCS, GLASS, RIBBONS,
    ARCHES, DOTS, FLOW, PILLS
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
    private val kinds: Array<ShapeKind> = ShapeKind.values()

    fun spec(style: GenStyle): CountSpec = when (style) {
        GenStyle.BLOBS -> CountSpec(2, 16, 6)
        GenStyle.RINGS -> CountSpec(3, 28, 10)
        GenStyle.SHAPES -> CountSpec(2, 40, 10)
        GenStyle.BANDS -> CountSpec(3, 24, 9)
        GenStyle.ORGANIC -> CountSpec(1, 8, 4)
        GenStyle.AURORA -> CountSpec(1, 8, 4)
        GenStyle.TILES -> CountSpec(4, 40, 14)
        GenStyle.CONTOUR -> CountSpec(2, 10, 5)
        GenStyle.PASTEL -> CountSpec(3, 16, 8)
        GenStyle.GRAIN -> CountSpec(1, 5, 2)
        GenStyle.EDGE -> CountSpec(2, 9, 4)
        GenStyle.DISCS -> CountSpec(2, 6, 3)
        GenStyle.GLASS -> CountSpec(3, 9, 5)
        GenStyle.RIBBONS -> CountSpec(2, 7, 4)
        GenStyle.ARCHES -> CountSpec(2, 8, 5)
        GenStyle.DOTS -> CountSpec(6, 28, 14)
        GenStyle.FLOW -> CountSpec(6, 40, 18)
        GenStyle.PILLS -> CountSpec(3, 10, 5)
    }

    /** Shapes a style draws by default (empty = the style does not use shape types). */
    fun defaultKinds(style: GenStyle): List<ShapeKind> = when (style) {
        GenStyle.SHAPES -> kinds.toList()
        GenStyle.ORGANIC -> organicKinds.toList()
        GenStyle.CONTOUR -> contourKinds.toList()
        GenStyle.PASTEL -> pastelKinds.toList().distinct()
        GenStyle.EDGE -> edgeKinds.toList()
        GenStyle.DISCS -> discKinds.toList()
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
            GenStyle.RINGS -> rings(canvas, w, h, palette, rnd, n)
            GenStyle.SHAPES -> shapes(canvas, w, h, palette, rnd, n, d, pool)
            GenStyle.BANDS -> bands(canvas, w, h, palette, rnd, n)
            GenStyle.ORGANIC -> organic(canvas, w, h, palette, rnd, n, pool)
            GenStyle.AURORA -> aurora(canvas, w, h, palette, rnd, n)
            GenStyle.TILES -> tiles(canvas, w, h, palette, rnd, n)
            GenStyle.CONTOUR -> contour(canvas, w, h, palette, rnd, n, pool)
            GenStyle.PASTEL -> pastel(canvas, w, h, palette, rnd, n, pool)
            GenStyle.GRAIN -> grain(canvas, w, h, palette, rnd, n)
            GenStyle.EDGE -> edge(canvas, w, h, palette, rnd, n, d, pool)
            GenStyle.DISCS -> discs(canvas, w, h, palette, rnd, n, pool)
            GenStyle.GLASS -> glass(canvas, w, h, palette, rnd, n, pool)
            GenStyle.RIBBONS -> ribbons(canvas, w, h, palette, rnd, n)
            GenStyle.ARCHES -> arches(canvas, w, h, palette, rnd, n)
            GenStyle.DOTS -> dots(canvas, w, h, palette, rnd, n)
            GenStyle.FLOW -> flow(canvas, w, h, palette, rnd, n)
            GenStyle.PILLS -> pills(canvas, w, h, palette, rnd, n)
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

    // ---------------------------------------------------------------- original styles

    private fun blobs(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, d: Float) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val sizeScale = lerp(1f, 0.6f, d)
        repeat(n) {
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

    private fun rings(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        c.drawColor(pal.bg)
        val paint = newPaint()
        val cx = w * (0.2f + rnd.nextFloat() * 0.6f)
        val cy = h * (0.15f + rnd.nextFloat() * 0.55f)
        val maxRadius = hypot(max(cx, w - cx), max(cy, h - cy))
        for (k in n downTo 1) {
            val f = k.toFloat() / n
            val radius = maxRadius * f.pow(1.25f)
            val index = ((1f - f) * 4.99f).toInt()
            paint.color = pal.tone(index, if (k % 2 == 0) 14f else -14f)
            c.drawCircle(cx, cy, radius, paint)
        }
    }

    private fun shapes(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, d: Float, pool: Array<ShapeKind>) {
        background(c, w, h, pal, false)
        val paint = newPaint()
        val base = lerp(0.34f, 0.11f, d)
        repeat(n) {
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val radius = w * base * (0.6f + rnd.nextFloat() * 0.7f)
            val rotation = rnd.nextFloat() * 360f
            val kind = pool[rnd.nextInt(pool.size)]
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 30f)
            drawShape(c, paint, kind, cx, cy, radius, rotation, color, ColorUtils.blendARGB(color, pal.bg, 0.3f))
        }
    }

    private fun bands(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        val diag = hypot(w, h)
        val rect = RectF()
        val angle = 18f + rnd.nextFloat() * 24f
        val rad = Math.toRadians(angle.toDouble()).toFloat()
        // Vertical extent of the screen once rotated, so about n bands are visible.
        val span = h * cos(rad) + w * sin(rad)
        val stepAvg = span / n
        c.save()
        c.rotate(-angle, w / 2f, h / 2f)
        val start = h / 2f - span / 2f
        for (i in 0 until n) {
            val thickness = stepAvg * (1.1f + rnd.nextFloat() * 0.9f)
            val y = start + i * stepAvg
            val color = pal.tone(1 + rnd.nextInt(4), (rnd.nextInt(3) - 1) * 26f)
            val color2 = ColorUtils.blendARGB(color, pal.tone(rnd.nextInt(5)), 0.5f)
            rect.set(w / 2f - diag * 0.6f, y, w / 2f + diag * 0.6f, y + thickness)
            paint.shader = LinearGradient(rect.left, 0f, rect.right, 0f, color, color2, Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, thickness / 2f, thickness / 2f, paint)
        }
        c.restore()
    }

    // ---------------------------------------------------------------- new styles

    private val organicKinds = arrayOf(
        ShapeKind.EGG, ShapeKind.DROP, ShapeKind.BLOB, ShapeKind.OVAL, ShapeKind.SQUIRCLE, ShapeKind.EGG
    )

    /** Huge flat organic shapes cropped by the screen edges, one accent color. */
    private fun organic(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        c.drawColor(pal.bg)
        val paint = newPaint()
        val colors = intArrayOf(pal.accent(0), pal.neutral(3), pal.neutral(1), pal.ink, pal.tone(2))
        val firstSide = rnd.nextBoolean()
        for (i in 0 until n) {
            val left = if (i % 2 == 0) firstSide else !firstSide
            val cx = if (left) w * (-0.08f + rnd.nextFloat() * 0.18f) else w * (0.9f + rnd.nextFloat() * 0.18f)
            val cy = h * ((i + 0.5f) / n + (rnd.nextFloat() - 0.5f) * 0.12f)
            val radius = w * (0.42f + rnd.nextFloat() * 0.35f) * (if (n > 4) 0.8f else 1f)
            val rotation = (rnd.nextFloat() - 0.5f) * 50f + (if (rnd.nextBoolean()) 180f else 0f)
            val kind = pool[rnd.nextInt(pool.size)]
            val color = colors[i % colors.size]
            flat(c, paint, kind, cx, cy, radius, rotation, color, 1f, 1.15f + rnd.nextFloat() * 0.5f)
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
            val cy = h * (0.15f + 0.6f * rnd.nextFloat())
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
        val gap = cell * 0.10f
        val diag = hypot(w, h)
        val cells = ceil(diag / cell).toInt() + 1
        val x0 = w / 2f - diag / 2f
        val y0 = h / 2f - diag / 2f
        val rect = RectF()
        val toneIdx = intArrayOf(0, 1, 2, 4)
        c.save()
        c.rotate(-30f, w / 2f, h / 2f)
        for (row in 0 until cells) {
            var col = 0
            while (col < cells) {
                val roll = rnd.nextFloat()
                val span = if (roll < 0.22f) 2 else 1
                val skip = roll > 0.92f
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
                    paint.color = if (choice < 5) pal.tone(idx, shift) else pal.neutral(neutralIdx)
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
     * Two corner shapes surrounded by stepped, slightly twisted contour layers.
     * Outer layers fade into a tinted (never white) backdrop, every layer has a hairline edge.
     */
    private fun contour(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        val top = if (pal.dark) pal.bg else pal.tone(0)
        val bottom = if (pal.dark) pal.tone(0) else ColorUtils.blendARGB(pal.tone(1), pal.bg, 0.3f)
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w * 0.35f, h, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        // soft colored glow in the middle so the backdrop is never flat
        val glow = ColorUtils.blendARGB(pal.tone(2, 20f), top, 0.4f)
        paint.shader = RadialGradient(
            w * 0.5f, h * 0.5f, h * 0.55f,
            ColorUtils.setAlphaComponent(glow, if (pal.dark) 120 else 150),
            ColorUtils.setAlphaComponent(glow, 0), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val kind = pool[rnd.nextInt(pool.size)]
        val kind2 = if (rnd.nextInt(3) == 0) pool[rnd.nextInt(pool.size)] else kind
        val mirror = rnd.nextBoolean()
        val ax = floatArrayOf(0.02f, 0.98f)
        val ay = floatArrayOf(0.17f, 0.83f)
        val edge = ColorUtils.setAlphaComponent(if (pal.dark) pal.rim else pal.ink, if (pal.dark) 34 else 26)
        val edgeWidth = max(1f, w / 540f)
        for (g in 0..1) {
            val cx = ((if (mirror) 1f - ax[g] else ax[g]) + (rnd.nextFloat() - 0.5f) * 0.04f) * w
            val cy = (ay[g] + (rnd.nextFloat() - 0.5f) * 0.04f) * h
            val base = w * (0.40f + rnd.nextFloat() * 0.15f)
            val step = base * 0.11f
            val twist = (if (g == 0) 1f else -1f) * (2.5f + rnd.nextFloat() * 1.5f)
            val shift = if (g == 0) 0f else 26f
            val layerKind = if (g == 1) kind2 else kind
            val inner = pal.tone(3, shift)
            val outer = ColorUtils.blendARGB(pal.tone(1, shift), top, 0.35f)
            for (k in n downTo 0) {
                val f = (k.toFloat() / n).pow(0.8f)
                var color = ColorUtils.blendARGB(inner, outer, f)
                if (k == 0) color = ColorUtils.blendARGB(color, pal.accent(g), 0.35f)
                // diagonal gradient inside every layer: lit corner -> deeper corner
                val lit = ColorUtils.blendARGB(color, pal.rim, if (pal.dark) 0.10f else 0.22f)
                val deep = ColorUtils.blendARGB(color, if (pal.dark) pal.bg else pal.ink, if (pal.dark) 0.35f else 0.14f)
                val radius = base + k * step
                drawShape(
                    c, paint, layerKind, cx, cy, radius, k * twist,
                    lit, deep,
                    1f, 1f, edge, edgeWidth,
                    radius * 0.05f + step * 0.5f, step * 0.35f,
                    ColorUtils.setAlphaComponent(if (pal.dark) 0xFF000000.toInt() else pal.deepShadow, if (pal.dark) 150 else 90)
                )
            }
        }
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
            val cx = w * (-0.05f + 1.1f * rnd.nextFloat())
            val cy = h * (0.35f + 0.65f * rnd.nextFloat().pow(0.8f))
            val kind = pool[rnd.nextInt(pool.size)]
            val rotation = rnd.nextFloat() * 360f
            val color = when (rnd.nextInt(4)) {
                0 -> ColorUtils.blendARGB(pal.accent(rnd.nextInt(3)), pal.bg, 0.55f)
                1 -> pal.tone(0, (rnd.nextInt(3) - 1) * 40f)
                2 -> pal.tone(2, (rnd.nextInt(3) - 1) * 40f)
                else -> pal.tone(1, (rnd.nextInt(3) - 1) * 30f)
            }
            flat(c, paint, kind, cx, cy, radii[i], rotation, color)
        }
    }

    /** Tilted rounded squares leaving a stippled (grainy) motion trail. */
    private fun grain(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        c.drawColor(pal.slate)
        val paint = newPaint()
        val stroke = max(0.8f, w / 540f)
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.SQUARE
        val dots = ((0.06f * w * h / (stroke * stroke)) / n).toInt().coerceIn(2000, 40000)
        val buckets = Array(4) { FloatArray(dots * 2) }
        val sizes = IntArray(4)
        val alphas = intArrayOf(70, 130, 190, 240)
        val trailColor = pal.tone(4)
        val faceColor = pal.tone(if (pal.dark) 2 else 3)
        val rect = RectF()
        for (i in 0 until n) {
            val half = w * (0.18f + rnd.nextFloat() * 0.1f)
            val cx = w * (0.3f + rnd.nextFloat() * 0.45f)
            val cy = h * (0.15f + 0.7f * (i + 0.5f) / n) + (rnd.nextFloat() - 0.5f) * h * 0.05f
            val rot = -25f + rnd.nextFloat() * 50f
            val rotRad = Math.toRadians(rot.toDouble()).toFloat()
            val cosR = cos(rotRad)
            val sinR = sin(rotRad)
            val trailAng = rnd.nextFloat() * TWO_PI
            val dx = cos(trailAng)
            val dy = sin(trailAng)
            val trail = half * (1.2f + rnd.nextFloat())
            for (b in 0 until 4) sizes[b] = 0
            for (k in 0 until dots) {
                val u = (rnd.nextFloat() * 2f - 1f) * half
                val v = (rnd.nextFloat() * 2f - 1f) * half
                val s = rnd.nextFloat().pow(2f) * trail
                val bucket = ((1f - s / trail) * 3.99f).toInt().coerceIn(0, 3)
                val x = cx + u * cosR - v * sinR + dx * s
                val y = cy + u * sinR + v * cosR + dy * s
                val arr = buckets[bucket]
                val pos = sizes[bucket]
                arr[pos] = x
                arr[pos + 1] = y
                sizes[bucket] = pos + 2
            }
            for (b in 0 until 4) {
                paint.color = ColorUtils.setAlphaComponent(trailColor, alphas[b])
                c.drawPoints(buckets[b], 0, sizes[b], paint)
            }
            c.save()
            c.translate(cx, cy)
            c.rotate(rot)
            rect.set(-half, -half, half, half)
            paint.shader = LinearGradient(
                -half, -half, half, half, faceColor, ColorUtils.blendARGB(faceColor, pal.slate, 0.2f),
                Shader.TileMode.CLAMP
            )
            c.drawRoundRect(rect, half * 0.42f, half * 0.42f, paint)
            paint.shader = null
            c.restore()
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
            pal.accent(0), pal.tone(2), ColorUtils.blendARGB(pal.field, pal.ink, 0.14f),
            pal.accent(1), pal.neutral(3), pal.tone(4)
        )
        val firstSide = rnd.nextBoolean()
        val offset = rnd.nextInt(pool.size)
        val base = lerp(0.42f, 0.22f, d)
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

    private val discKinds = arrayOf(ShapeKind.CIRCLE, ShapeKind.OVAL, ShapeKind.EGG, ShapeKind.SQUIRCLE)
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

    /** Few huge overlapping discs with soft light and shadow, like paper cut-outs. */
    private fun discs(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.tone(0), pal.tone(1), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        val ax = floatArrayOf(0.25f, 0.85f, 0.1f, 0.9f, 0.5f, 0.5f)
        val ay = floatArrayOf(0.22f, 0.68f, 0.82f, 0.12f, 0.48f, 1.0f)
        val shifts = floatArrayOf(0f, 55f, -45f, 25f, -20f, 80f)
        val mirror = rnd.nextBoolean()
        val shrink = if (n > 4) 0.8f else 1f
        for (i in 0 until n) {
            val k = i % ax.size
            val cx = w * (if (mirror) 1f - ax[k] else ax[k]) + (rnd.nextFloat() - 0.5f) * w * 0.1f
            val cy = h * ay[k] + (rnd.nextFloat() - 0.5f) * h * 0.06f
            val r = w * (if (i == 0) 0.85f else 0.58f) * (0.9f + 0.25f * rnd.nextFloat()) * shrink
            val color = pal.tone(2 + (i % 3), shifts[k])
            val light = ColorUtils.blendARGB(color, pal.rim, 0.22f)
            val deep = if (pal.dark) ColorUtils.blendARGB(color, pal.bg, 0.5f)
            else ColorUtils.blendARGB(color, pal.tone(4), 0.35f)
            val rim = ColorUtils.setAlphaComponent(pal.rim, 170)
            drawLit(
                c, paint, pool[i % pool.size], cx, cy, r, rnd.nextFloat() * 360f,
                light, deep, rim, 1f, if (i == 0) 1f else 0.7f + 0.3f * rnd.nextFloat()
            )
        }
        speckle(c, w, h, rnd, pal)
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
            val r = w * (0.22f + 0.3f * rnd.nextFloat()) * shrink
            val cx = w * rnd.nextFloat()
            val cy = h * (0.08f + 0.84f * rnd.nextFloat())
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

    /** Thick flowing ribbons crossing the screen. */
    private fun ribbons(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val path = Path()
        for (i in 0 until n) {
            val t = (i + 0.5f) / n
            val y0 = h * (t + (rnd.nextFloat() - 0.5f) * 0.25f)
            val y1 = h * (t + (rnd.nextFloat() - 0.5f) * 0.45f)
            path.reset()
            path.moveTo(-w * 0.15f, y0)
            path.cubicTo(
                w * (0.25f + 0.2f * rnd.nextFloat()), y0 - h * (0.1f + 0.2f * rnd.nextFloat()),
                w * (0.55f + 0.2f * rnd.nextFloat()), y1 + h * (0.1f + 0.2f * rnd.nextFloat()),
                w * 1.15f, y1
            )
            paint.strokeWidth = w * (0.2f + 0.25f * rnd.nextFloat()) * (if (n > 5) 0.7f else 1f)
            val color = if (n > 2 && i == n - 1) pal.accent(0)
            else pal.tone(1 + (i * 3) / n, (rnd.nextInt(3) - 1) * 26f)
            val color2 = ColorUtils.blendARGB(color, pal.tone(rnd.nextInt(5)), 0.5f)
            paint.shader = LinearGradient(0f, y0, w, y1, color, color2, Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
        paint.shader = null
    }

    // ---------------------------------------------------------------- calm, simple styles

    private fun softBackground(c: Canvas, w: Float, h: Float, pal: Palette) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
    }

    /** Nested arches rising from the bottom (or hanging from the top), one calm tone ramp. */
    private fun arches(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val flip = rnd.nextBoolean()
        val cx = w * (0.5f + (rnd.nextFloat() - 0.5f) * 0.24f)
        val shift = (rnd.nextInt(3) - 1) * 22f
        val topOuter = h * (0.22f + 0.12f * rnd.nextFloat())
        val topInner = h * (0.58f + 0.10f * rnd.nextFloat())
        val widthOuter = w * 1.15f
        val widthInner = w * (0.20f + 0.08f * rnd.nextFloat())
        val rect = RectF()
        val path = Path()
        c.save()
        if (flip) c.scale(1f, -1f, w / 2f, h / 2f)
        for (i in 0 until n) {
            val t = i.toFloat() / (n - 1)
            val archW = lerp(widthOuter, widthInner, t)
            val top = lerp(topOuter, topInner, t)
            val color = ColorUtils.blendARGB(pal.tone(1, shift), pal.tone(3, shift), t)
            val lighter = ColorUtils.blendARGB(color, pal.bg, 0.3f)
            paint.shader = LinearGradient(0f, top, 0f, h, lighter, color, Shader.TileMode.CLAMP)
            val r = archW / 2f
            rect.set(cx - r, top, cx + r, h + archW)
            path.reset()
            path.addRoundRect(rect, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
            c.drawPath(path, paint)
        }
        c.restore()
        paint.shader = null
    }

    /** A grid of soft dots that shrink and fade away from one corner (calm halftone). */
    private fun dots(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val cell = w / n
        val rows = ceil(h / cell).toInt() + 1
        val offsetY = (h - rows * cell) / 2f
        val fx = if (rnd.nextBoolean()) 0f else w
        val fy = if (rnd.nextBoolean()) 0f else h
        val reach = hypot(w, h) * (0.75f + 0.3f * rnd.nextFloat())
        paint.color = pal.tone(3, (rnd.nextInt(3) - 1) * 24f)
        for (row in 0 until rows) {
            for (col in 0 until n) {
                val x = (col + 0.5f) * cell
                val y = offsetY + (row + 0.5f) * cell
                val f = (1f - hypot(x - fx, y - fy) / reach).coerceIn(0f, 1f)
                val eased = f * f * (3f - 2f * f)
                val radius = cell * 0.46f * eased
                if (radius > 1.2f) c.drawCircle(x, y, radius, paint)
            }
        }
    }

    /** Many thin lines drifting like silk threads. */
    private fun flow(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, w, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = max(1.4f, w * 0.0026f)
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
            val color = ColorUtils.blendARGB(pal.tone(2, shift), pal.tone(4, shift), t)
            val alpha = (70 + 150 * sin(PI.toFloat() * t)).roundToInt().coerceIn(40, 255)
            paint.color = ColorUtils.setAlphaComponent(color, alpha)
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
    }

    /** Even columns of soft vertical pills, one or two per column. */
    private fun pills(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val colW = w / n
        val gap = colW * 0.16f
        val pillW = colW - gap
        val rect = RectF()
        for (col in 0 until n) {
            val x = col * colW + gap / 2f
            val pieces = 1 + rnd.nextInt(2)
            var y = h * (-0.1f + 0.5f * rnd.nextFloat())
            for (p in 0 until pieces) {
                val len = max(h * (0.22f + 0.38f * rnd.nextFloat()), pillW * 1.2f)
                val roll = rnd.nextInt(6)
                val shift = (rnd.nextInt(3) - 1) * 22f
                val base = pal.tone(1 + rnd.nextInt(3), shift)
                val color = if (roll == 5) ColorUtils.blendARGB(pal.accent(col % 3), pal.bg, 0.5f) else base
                paint.shader = LinearGradient(
                    x, y, x, y + len, ColorUtils.blendARGB(color, pal.rim, 0.18f), color, Shader.TileMode.CLAMP
                )
                rect.set(x, y, x + pillW, y + len)
                c.drawRoundRect(rect, pillW / 2f, pillW / 2f, paint)
                y += len + gap * 1.5f + h * 0.12f * rnd.nextFloat()
                if (y > h) break
            }
        }
        paint.shader = null
    }
}
