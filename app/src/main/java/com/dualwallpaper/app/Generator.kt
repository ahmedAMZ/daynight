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
    ORNAMENT, RIPPLES, LAYERS, ARC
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
        GenStyle.BLOBS -> CountSpec(2, 16, 6)
        GenStyle.SHAPES -> CountSpec(2, 40, 10)
        GenStyle.ORGANIC -> CountSpec(1, 8, 4)
        GenStyle.AURORA -> CountSpec(1, 8, 4)
        GenStyle.TILES -> CountSpec(4, 40, 14)
        GenStyle.CONTOUR -> CountSpec(2, 10, 5)
        GenStyle.PASTEL -> CountSpec(3, 16, 8)
        GenStyle.EDGE -> CountSpec(2, 9, 4)
        GenStyle.GLASS -> CountSpec(3, 9, 5)
        GenStyle.FLOW -> CountSpec(6, 40, 18)
        GenStyle.ORNAMENT -> CountSpec(2, 8, 4)
        GenStyle.RIPPLES -> CountSpec(8, 48, 24)
        GenStyle.LAYERS -> CountSpec(3, 8, 5)
        GenStyle.ARC -> CountSpec(1, 10, 4)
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
            GenStyle.LAYERS -> layers(canvas, w, h, palette, rnd, n)
            GenStyle.ARC -> arc(canvas, w, h, palette, rnd, n)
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

    private fun softBackground(c: Canvas, w: Float, h: Float, pal: Palette) {
        val paint = newPaint()
        paint.shader = LinearGradient(0f, 0f, 0f, h, pal.bg, pal.tone(0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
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
        val gold = 0xFFD8B25A.toInt()

        // the small cross tiles between the octagons
        for (j in -1..rows) {
            for (i in -1..n) {
                val cx = s * (i + 1f)
                val cy = oy + j * s + s / 2f
                val warm = rnd.nextInt(3) == 0
                val color = if (warm) ColorUtils.blendARGB(diamondBase, gold, if (pal.dark) 0.65f else 0.55f) else diamondBase
                polygon(path, cx, cy, dia, 4, 0f)
                fillStroke(c, paint, path, color, line, lineW)
                starPolygon(path, cx, cy, dia * 0.72f, dia * 0.30f, 4, PI_F / 4f)
                fillStroke(c, paint, path, ColorUtils.blendARGB(color, pal.rim, 0.45f), line, 0f)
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
                polygon(path, cx, cy, notch * 0.62f, 8, PI_F / 8f)
                fillStroke(c, paint, path, ColorUtils.blendARGB(color, pal.tone(3), 0.5f), line, lineW)
                paint.style = Paint.Style.FILL
                paint.color = ColorUtils.blendARGB(pal.tone(3), gold, 0.7f)
                c.drawCircle(cx, cy, notch * 0.2f, paint)
            }
        }
        paint.style = Paint.Style.FILL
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
        val outerShift = 70f * sign
        val cx = w * (-0.10f + 0.20f * rnd.nextFloat())
        val cy = h * (-0.08f + 0.08f * rnd.nextFloat())
        val base = h * (0.40f + 0.06f * rnd.nextFloat())
        val t1 = h * (0.050f + 0.015f * rnd.nextFloat())
        val t2 = h * (0.055f + 0.020f * rnd.nextFloat())
        val amp = 0.03f + 0.025f * rnd.nextFloat()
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
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.2f, w * 0.0025f)
        for (k in 1..4) {
            waveRing(path, cx, cy, base * (0.5f + 0.12f * k), amp * 0.8f, phase - k * 0.2f)
            paint.color = ColorUtils.setAlphaComponent(pal.rim, 60)
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
        c.restore()
    }

    // ---------------------------------------------------------------- Layers

    /**
     * Big rounded layers that interlock, each with a softly glowing top edge; frosted, with a
     * fine grain. Light and dark variants are pale and deep versions of the same design.
     */
    private fun layers(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        val back = if (pal.dark) {
            ColorUtils.blendARGB(pal.tone(0), pal.bg, 0.5f)
        } else {
            ColorUtils.blendARGB(pal.tone(2), pal.tone(1), 0.4f)
        }
        paint.shader = LinearGradient(0f, 0f, 0f, h, back, ColorUtils.blendARGB(back, pal.bg, 0.3f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val edge = if (pal.dark) ColorUtils.blendARGB(pal.tone(4), 0xFFFFFFFF.toInt(), 0.45f) else 0xFFFFFFFF.toInt()
        val slot = h / n
        val rect = RectF()
        val path = Path()
        val radii = FloatArray(8)
        for (i in 0 until n) {
            val left = i % 2 == 0
            val top = i * slot - slot * 0.35f + (rnd.nextFloat() - 0.5f) * slot * 0.2f
            val bottom = (i + 1) * slot + slot * 0.35f
            val width = w * (0.68f + 0.14f * rnd.nextFloat())
            val big = min(slot * 1.1f, w) * (0.38f + 0.14f * rnd.nextFloat())
            val small = w * 0.03f
            if (left) rect.set(-w * 0.05f, top, -w * 0.05f + width, bottom) else rect.set(w * 1.05f - width, top, w * 1.05f, bottom)
            val a = big
            val b = big * (0.6f + 0.4f * rnd.nextFloat())
            // order: top-left, top-right, bottom-right, bottom-left (x then y)
            if (left) {
                radii[0] = small; radii[1] = small
                radii[2] = a; radii[3] = a
                radii[4] = b; radii[5] = b
                radii[6] = small; radii[7] = small
            } else {
                radii[0] = a; radii[1] = a
                radii[2] = small; radii[3] = small
                radii[4] = small; radii[5] = small
                radii[6] = b; radii[7] = b
            }
            path.reset()
            path.addRoundRect(rect, radii, Path.Direction.CW)

            val bodyMain = if (pal.dark) pal.tone(1) else ColorUtils.blendARGB(pal.tone(0), pal.rim, 0.4f)
            val bodyTop = ColorUtils.blendARGB(bodyMain, edge, if (pal.dark) 0.22f else 0.45f)
            val bodyBottom = ColorUtils.blendARGB(bodyMain, pal.tone(if (pal.dark) 0 else 2), 0.55f)
            paint.shader = LinearGradient(
                0f, top, 0f, bottom, intArrayOf(bodyTop, bodyMain, bodyBottom),
                floatArrayOf(0f, 0.2f, 1f), Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            c.drawPath(path, paint)

            // glowing edge, bright on top and fading downwards
            val strong = ColorUtils.setAlphaComponent(edge, 255)
            val faint = ColorUtils.setAlphaComponent(edge, 50)
            paint.style = Paint.Style.STROKE
            paint.shader = LinearGradient(0f, top, 0f, bottom, strong, faint, Shader.TileMode.CLAMP)
            paint.strokeWidth = max(6f, w * 0.012f)
            paint.maskFilter = BlurMaskFilter(max(8f, w * 0.02f), BlurMaskFilter.Blur.NORMAL)
            c.drawPath(path, paint)
            paint.maskFilter = null
            paint.strokeWidth = max(1.5f, w * 0.0018f)
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            paint.shader = null
        }
        speckle(c, w, h, rnd, pal)
    }

    // ---------------------------------------------------------------- Arc

    /**
     * A huge glowing disc seen through its thick glossy rim: blue to warm light inside,
     * a pale airy backdrop outside, and fine sparkling dust near the rim.
     */
    private fun arc(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        val paint = newPaint()
        val flip = rnd.nextBoolean()
        val unit = w / 1080f
        val cx = w * (1.05f + 0.20f * rnd.nextFloat())
        val cy = h * (0.34f + 0.12f * rnd.nextFloat())
        val radius = w * (1.12f + 0.16f * rnd.nextFloat())
        val ringW = w * (0.075f + 0.02f * rnd.nextFloat())
        val deepRing = if (pal.dark) {
            ColorUtils.blendARGB(pal.tone(4, 25f), pal.bg, 0.2f)
        } else {
            ColorUtils.blendARGB(pal.tone(4, 25f), pal.ink, 0.3f)
        }
        val warm = ColorUtils.blendARGB(pal.accent(0), pal.rim, if (pal.dark) 0.35f else 0.55f)

        c.save()
        if (flip) c.scale(-1f, 1f, w / 2f, h / 2f)

        // backdrop outside the disc
        paint.shader = LinearGradient(
            0f, h * 0.4f, 0f, h, ColorUtils.blendARGB(pal.bg, pal.tone(1, -15f), 0.6f), pal.tone(2, -15f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(
            w * 0.2f, h * 0.84f, w * 0.7f,
            ColorUtils.setAlphaComponent(pal.rim, if (pal.dark) 70 else 200),
            ColorUtils.setAlphaComponent(pal.rim, 0), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)

        // disc: deep blue on the left, light in the middle, warm on the right
        paint.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(
                pal.tone(3, -25f),
                pal.tone(2, 5f),
                warm
            ),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, paint)
        val gx = w * 0.88f
        val gy = h * (0.46f + 0.08f * rnd.nextFloat())
        paint.shader = RadialGradient(
            gx, gy, w * 0.65f,
            ColorUtils.setAlphaComponent(warm, if (pal.dark) 150 else 190),
            ColorUtils.setAlphaComponent(warm, 0), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, paint)

        // pale light hugging the inside of the rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = ringW * 0.9f
        paint.shader = null
        paint.color = ColorUtils.setAlphaComponent(pal.rim, if (pal.dark) 60 else 130)
        paint.maskFilter = BlurMaskFilter(max(8f, ringW * 0.5f), BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(cx, cy, radius - ringW * 0.9f, paint)
        paint.maskFilter = null

        // glossy rim
        paint.strokeWidth = ringW
        paint.shader = LinearGradient(
            0f, h * 0.3f, w, h, deepRing, ColorUtils.blendARGB(deepRing, pal.tone(3, 25f), 0.5f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius + ringW * 0.5f, paint)
        paint.shader = null
        paint.strokeWidth = max(2f, 3.2f * unit)
        paint.color = ColorUtils.setAlphaComponent(pal.rim, 210)
        paint.maskFilter = BlurMaskFilter(max(3f, 5f * unit), BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(cx, cy, radius - 2f * unit, paint)
        paint.maskFilter = null
        paint.strokeWidth = max(1.2f, 1.6f * unit)
        paint.color = ColorUtils.setAlphaComponent(pal.rim, 240)
        c.drawCircle(cx, cy, radius - 2f * unit, paint)
        paint.style = Paint.Style.FILL

        // sparkling dust, thickest next to the rim
        val tries = n * 90
        for (k in 0 until tries) {
            val th = rnd.nextFloat() * TWO_PI
            val depth = rnd.nextFloat().pow(2.2f) * w * 0.45f
            val r = radius - ringW * 0.2f - depth
            val x = cx + r * cos(th)
            val y = cy + r * sin(th)
            val size = (0.7f + 1.7f * rnd.nextFloat().pow(3f)) * unit
            val alpha = (70 + 170 * rnd.nextFloat()).toInt()
            if (x < 0f || x > w || y < 0f || y > h) continue
            paint.color = ColorUtils.setAlphaComponent(pal.rim, alpha)
            c.drawCircle(x, y, max(0.8f, size), paint)
        }
        c.restore()
    }
}
