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
    BLOBS, SHAPES, ORGANIC, AURORA, TILES, CONTOUR, PASTEL, EDGE, GLASS, FLOW, PILLS,
    BENZENE, LABWARE, CRYSTAL, MOLECULE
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
        GenStyle.SHAPES -> CountSpec(2, 40, 10)
        GenStyle.ORGANIC -> CountSpec(1, 8, 4)
        GenStyle.AURORA -> CountSpec(1, 8, 4)
        GenStyle.TILES -> CountSpec(4, 40, 14)
        GenStyle.CONTOUR -> CountSpec(2, 10, 5)
        GenStyle.PASTEL -> CountSpec(3, 16, 8)
        GenStyle.EDGE -> CountSpec(2, 9, 4)
        GenStyle.GLASS -> CountSpec(3, 9, 5)
        GenStyle.FLOW -> CountSpec(6, 40, 18)
        GenStyle.PILLS -> CountSpec(3, 10, 5)
        GenStyle.BENZENE -> CountSpec(3, 30, 12)
        GenStyle.LABWARE -> CountSpec(1, 6, 3)
        GenStyle.CRYSTAL -> CountSpec(8, 125, 27)
        GenStyle.MOLECULE -> CountSpec(2, 10, 5)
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
            GenStyle.PILLS -> pills(canvas, w, h, palette, rnd, n)
            GenStyle.BENZENE -> benzene(canvas, w, h, palette, rnd, n)
            GenStyle.LABWARE -> labware(canvas, w, h, palette, rnd, n)
            GenStyle.CRYSTAL -> crystal(canvas, w, h, palette, rnd, n)
            GenStyle.MOLECULE -> molecule(canvas, w, h, palette, rnd, n)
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
     * Two corner stacks of nested shapes with the same calm tone ramp and vertical
     * gradient as the arches look: big outer shape fading to a small strong core.
     */
    private fun contour(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int, pool: Array<ShapeKind>) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val kind = pool[rnd.nextInt(pool.size)]
        val kind2 = if (rnd.nextInt(3) == 0) pool[rnd.nextInt(pool.size)] else kind
        val mirror = rnd.nextBoolean()
        val ax = floatArrayOf(0.05f, 0.95f)
        val ay = floatArrayOf(0.16f, 0.84f)
        val shift = (rnd.nextInt(3) - 1) * 22f
        for (g in 0..1) {
            val cx = (if (mirror) 1f - ax[g] else ax[g]) * w
            val cy = (ay[g] + (rnd.nextFloat() - 0.5f) * 0.04f) * h
            val outer = w * (if (g == 0) 0.95f else 0.78f) * (0.9f + 0.2f * rnd.nextFloat())
            val inner = w * (0.12f + 0.06f * rnd.nextFloat())
            val layerKind = if (g == 1) kind2 else kind
            for (i in 0 until n) {
                val t = if (n <= 1) 0f else i.toFloat() / (n - 1)
                val radius = lerp(outer, inner, t)
                val color = ColorUtils.blendARGB(pal.tone(1, shift), pal.tone(3, shift), t)
                val lighter = ColorUtils.blendARGB(color, pal.bg, 0.3f)
                c.save()
                c.translate(cx, cy)
                paint.shader = LinearGradient(0f, -radius, 0f, radius, lighter, color, Shader.TileMode.CLAMP)
                paint.pathEffect = Shapes.effect(layerKind, radius)
                c.drawPath(Shapes.path(layerKind, radius), paint)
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

    // ---------------------------------------------------------------- chemistry inspired styles

    /** Honeycomb of fused benzene rings: aromatic circles, Kekule double bonds and a few hetero atoms. */
    private fun benzene(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val s = sqrt(w * h / (2.598f * n))
        val dx = sqrt(3f) * s
        val dy = 1.5f * s
        val diag = hypot(w, h)
        val cols = ceil(diag / dx).toInt() + 2
        val rows = ceil(diag / dy).toInt() + 2
        val total = cols * rows
        val types = IntArray(total) { rnd.nextInt(12) }
        val atomAt = IntArray(total) { if (rnd.nextInt(14) == 0) rnd.nextInt(6) else -1 }
        val rot = if (rnd.nextBoolean()) 0f else (if (rnd.nextBoolean()) 15f else -15f)
        val shift = (rnd.nextInt(3) - 1) * 22f
        val lineW = s * 0.11f
        val line = pal.tone(3, shift)
        val fill = ColorUtils.setAlphaComponent(pal.tone(1, shift), 150)
        val vx = FloatArray(6)
        val vy = FloatArray(6)
        val hex = Path()

        fun place(row: Int, col: Int): FloatArray {
            val cx = w / 2f - diag / 2f + (col - 1) * dx + (row % 2) * dx / 2f
            val cy = h / 2f - diag / 2f + (row - 1) * dy
            return floatArrayOf(cx, cy)
        }

        fun corners(cx: Float, cy: Float, radius: Float) {
            for (k in 0 until 6) {
                val a = Math.toRadians((-90 + 60 * k).toDouble()).toFloat()
                vx[k] = cx + radius * cos(a)
                vy[k] = cy + radius * sin(a)
            }
        }

        c.save()
        c.rotate(rot, w / 2f, h / 2f)
        // pass 1: soft filled rings
        paint.style = Paint.Style.FILL
        paint.color = fill
        for (row in 0 until rows) for (col in 0 until cols) {
            val i = row * cols + col
            if (types[i] > 2) continue
            val p = place(row, col)
            corners(p[0], p[1], s * 0.97f)
            hex.reset()
            hex.moveTo(vx[0], vy[0])
            for (k in 1 until 6) hex.lineTo(vx[k], vy[k])
            hex.close()
            c.drawPath(hex, paint)
        }
        // pass 2: ring outlines
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = lineW
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = line
        for (row in 0 until rows) for (col in 0 until cols) {
            val i = row * cols + col
            if (types[i] >= 10) continue
            val p = place(row, col)
            corners(p[0], p[1], s)
            hex.reset()
            hex.moveTo(vx[0], vy[0])
            for (k in 1 until 6) hex.lineTo(vx[k], vy[k])
            hex.close()
            c.drawPath(hex, paint)
        }
        // pass 3: inner aromatic circle or Kekule double bonds
        paint.strokeWidth = lineW * 0.7f
        paint.color = ColorUtils.setAlphaComponent(line, 220)
        for (row in 0 until rows) for (col in 0 until cols) {
            val i = row * cols + col
            val t = types[i]
            if (t >= 10 || t == 9) continue
            val p = place(row, col)
            if (t <= 5) {
                c.drawCircle(p[0], p[1], s * 0.55f, paint)
            } else {
                corners(p[0], p[1], s * 0.7f)
                for (k in intArrayOf(0, 2, 4)) {
                    val k2 = (k + 1) % 6
                    c.drawLine(vx[k], vy[k], vx[k2], vy[k2], paint)
                }
            }
        }
        // pass 4: hetero atoms on a few corners
        paint.style = Paint.Style.FILL
        for (row in 0 until rows) for (col in 0 until cols) {
            val i = row * cols + col
            if (types[i] >= 10 || atomAt[i] < 0) continue
            val p = place(row, col)
            corners(p[0], p[1], s)
            paint.color = pal.accent(atomAt[i] % 3)
            c.drawCircle(vx[atomAt[i]], vy[atomAt[i]], s * 0.2f, paint)
        }
        c.restore()
    }

    private fun vesselPath(type: Int, s: Float): Path {
        val p = Path()
        when (type) {
            0 -> { // Erlenmeyer flask
                p.moveTo(-0.14f * s, -1.5f * s)
                p.lineTo(0.14f * s, -1.5f * s)
                p.lineTo(0.14f * s, -0.95f * s)
                p.lineTo(0.5f * s, 0f)
                p.lineTo(-0.5f * s, 0f)
                p.lineTo(-0.14f * s, -0.95f * s)
                p.close()
            }
            1 -> { // round bottom flask
                p.addCircle(0f, -0.5f * s, 0.5f * s, Path.Direction.CW)
                val neck = Path()
                neck.addRect(-0.14f * s, -1.4f * s, 0.14f * s, -0.85f * s, Path.Direction.CW)
                p.op(neck, Path.Op.UNION)
            }
            2 -> { // beaker
                p.addRoundRect(
                    RectF(-0.45f * s, -1.1f * s, 0.45f * s, 0f),
                    floatArrayOf(0f, 0f, 0f, 0f, 0.1f * s, 0.1f * s, 0.1f * s, 0.1f * s),
                    Path.Direction.CW
                )
            }
            3 -> { // test tube
                p.addRoundRect(
                    RectF(-0.2f * s, -1.6f * s, 0.2f * s, 0f),
                    floatArrayOf(0f, 0f, 0f, 0f, 0.2f * s, 0.2f * s, 0.2f * s, 0.2f * s),
                    Path.Direction.CW
                )
            }
            else -> { // volumetric flask
                p.addCircle(0f, -0.45f * s, 0.45f * s, Path.Direction.CW)
                val neck = Path()
                neck.addRect(-0.1f * s, -1.9f * s, 0.1f * s, -0.8f * s, Path.Direction.CW)
                p.op(neck, Path.Op.UNION)
            }
        }
        return p
    }

    private val vesselHeight = floatArrayOf(1.5f, 1.4f, 1.1f, 1.6f, 1.9f)
    private val vesselHalf = floatArrayOf(0.5f, 0.5f, 0.45f, 0.2f, 0.45f)

    /** Big simple lab glassware (flasks, beaker, test tube) holding colored liquid. */
    private fun labware(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        // floating bubbles
        paint.color = ColorUtils.setAlphaComponent(if (pal.dark) pal.rim else pal.tone(3), 40)
        repeat(12) {
            c.drawCircle(w * rnd.nextFloat(), h * rnd.nextFloat(), w * (0.01f + 0.03f * rnd.nextFloat()), paint)
        }
        val cols = if (n == 1) 1 else 2
        val rows = ceil(n / 2f).toInt()
        val s = w * (if (n == 1) 0.5f else if (n <= 3) 0.34f else 0.28f)
        val order = (0 until 5).shuffled(rnd)
        val edge = if (pal.dark) ColorUtils.setAlphaComponent(pal.rim, 200)
        else ColorUtils.setAlphaComponent(pal.tone(3), 230)
        val glass = if (pal.dark) ColorUtils.setAlphaComponent(pal.rim, 26)
        else ColorUtils.setAlphaComponent(pal.rim, 150)
        val shadow = ColorUtils.setAlphaComponent(if (pal.dark) 0xFF000000.toInt() else pal.deepShadow, 60)
        for (i in 0 until n) {
            val row = i / 2
            val col = i % 2
            val centered = cols == 1 || (row == rows - 1 && n % 2 == 1)
            val cx = if (centered) w * 0.5f else w * (if (col == 0) 0.28f else 0.72f)
            val baseY = (if (rows == 1) h * 0.62f else h * (0.22f + 0.72f * (row + 1f) / rows)) +
                (if (!centered && col == 1) h * 0.05f else 0f)
            val type = order[i % 5]
            val size = s * (0.92f + 0.16f * rnd.nextFloat())
            val liquid = when (i % 3) {
                0 -> pal.accent(0)
                1 -> pal.tone(3)
                else -> pal.tone(2, 40f)
            }
            val lightLiquid = ColorUtils.blendARGB(liquid, pal.rim, 0.35f)
            val level = 0.35f + 0.35f * rnd.nextFloat()
            val bubbleX = FloatArray(4) { (rnd.nextFloat() - 0.5f) * vesselHalf[type] * 1.2f * size }
            val bubbleY = FloatArray(4) { rnd.nextFloat() }
            val path = vesselPath(type, size)
            val hgt = vesselHeight[type] * size
            c.save()
            c.translate(cx, baseY)
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = shadow
            c.drawOval(RectF(-0.55f * size, -0.04f * size, 0.55f * size, 0.06f * size), paint)
            paint.pathEffect = CornerPathEffect(size * 0.06f)
            paint.color = glass
            c.drawPath(path, paint)
            // liquid, clipped to the vessel
            c.save()
            c.clipPath(path)
            val top = -hgt * level
            paint.shader = LinearGradient(0f, top, 0f, 0f, lightLiquid, liquid, Shader.TileMode.CLAMP)
            c.drawRect(-size, top, size, 0.1f * size, paint)
            paint.shader = null
            paint.color = ColorUtils.setAlphaComponent(pal.rim, 110)
            c.drawOval(RectF(-size, top - 0.03f * size, size, top + 0.03f * size), paint)
            paint.color = ColorUtils.setAlphaComponent(pal.rim, 100)
            for (b in 0 until 4) {
                val by = top + (0.1f * size) + bubbleY[b] * (-top - 0.2f * size)
                c.drawCircle(bubbleX[b], by, size * (0.025f + 0.02f * (b % 2)), paint)
            }
            c.restore()
            // outline and highlight
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(1.5f, size * 0.035f)
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = edge
            c.drawPath(path, paint)
            paint.pathEffect = null
            paint.strokeWidth = max(1.2f, size * 0.03f)
            paint.color = ColorUtils.setAlphaComponent(pal.rim, 150)
            val hx = -vesselHalf[type] * 0.62f * size
            c.drawLine(hx, -hgt * 0.45f, hx, -hgt * 0.14f, paint)
            c.restore()
        }
        paint.style = Paint.Style.FILL
        paint.pathEffect = null
    }

    /** Ionic crystal lattice (like NaCl): shaded ions joined by bonds, drawn back to front. */
    private fun crystal(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        val m = Math.cbrt(n.toDouble()).roundToInt().coerceIn(2, 5)
        val theta = Math.toRadians((28 + rnd.nextInt(34)).toDouble()).toFloat()
        val phi = Math.toRadians(32.0).toFloat()
        val cosT = cos(theta)
        val sinT = sin(theta)
        val cosP = cos(phi)
        val sinP = sin(phi)
        val d = w * 0.78f / ((m - 1) * (cosT + sinT) + 0.7f)
        val mid = (m - 1) / 2f
        val total = m * m * m
        val xs = FloatArray(total)
        val ys = FloatArray(total)
        val depth = FloatArray(total)
        fun index(i: Int, j: Int, k: Int) = (i * m + j) * m + k
        for (i in 0 until m) for (j in 0 until m) for (k in 0 until m) {
            val ci = i - mid
            val cj = j - mid
            val ck = k - mid
            val xr = ci * cosT - cj * sinT
            val zr = ci * sinT + cj * cosT
            val id = index(i, j, k)
            xs[id] = w * 0.5f + xr * d
            ys[id] = h * 0.46f + (zr * sinP - ck * cosP) * d
            depth[id] = zr * cosP + ck * sinP
        }
        val shift = (rnd.nextInt(3) - 1) * 22f
        // bonds
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = max(1.5f, d * 0.07f)
        paint.color = ColorUtils.setAlphaComponent(pal.tone(2, shift), 200)
        for (i in 0 until m) for (j in 0 until m) for (k in 0 until m) {
            val a = index(i, j, k)
            if (i + 1 < m) { val b = index(i + 1, j, k); c.drawLine(xs[a], ys[a], xs[b], ys[b], paint) }
            if (j + 1 < m) { val b = index(i, j + 1, k); c.drawLine(xs[a], ys[a], xs[b], ys[b], paint) }
            if (k + 1 < m) { val b = index(i, j, k + 1); c.drawLine(xs[a], ys[a], xs[b], ys[b], paint) }
        }
        // ions, back to front
        paint.style = Paint.Style.FILL
        val anion = pal.tone(3, shift)
        val cation = pal.accent(0)
        val order = (0 until total).sortedBy { depth[it] }
        for (id in order) {
            val k = id % m
            val j = (id / m) % m
            val i = id / (m * m)
            val big = (i + j + k) % 2 == 0
            val r = d * (if (big) 0.26f else 0.17f)
            val base = if (big) anion else cation
            val lit = ColorUtils.blendARGB(base, pal.rim, 0.45f)
            val deep = ColorUtils.blendARGB(base, if (pal.dark) pal.bg else pal.ink, if (pal.dark) 0.5f else 0.25f)
            paint.shader = RadialGradient(
                xs[id] - 0.3f * r, ys[id] - 0.35f * r, r * 1.4f, lit, deep, Shader.TileMode.CLAMP
            )
            c.drawCircle(xs[id], ys[id], r, paint)
        }
        paint.shader = null
    }

    /** Skeletal formulas: zigzag carbon chains with double bonds, carbonyl branches and hetero atoms. */
    private fun molecule(c: Canvas, w: Float, h: Float, pal: Palette, rnd: Random, n: Int) {
        softBackground(c, w, h, pal)
        val paint = newPaint()
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val bondW = w * 0.013f
        paint.strokeWidth = bondW
        val path = Path()
        for (g in 0 until n) {
            val t = (g + 0.5f) / n
            val cy = h * (0.06f + 0.88f * t) + (rnd.nextFloat() - 0.5f) * h * 0.03f
            val angle = (rnd.nextFloat() - 0.5f) * 36f
            val len = w * (0.13f + 0.04f * rnd.nextFloat())
            val dx = len * 0.866f
            val count = ceil(w * 1.7f / dx).toInt() + 2
            val color = pal.tone(2 + rnd.nextInt(2), (rnd.nextInt(3) - 1) * 22f)
            val x0 = w / 2f - count * dx / 2f
            val px = FloatArray(count)
            val py = FloatArray(count)
            for (i in 0 until count) {
                px[i] = x0 + i * dx
                py[i] = cy + (if (i % 2 == 0) -0.25f else 0.25f) * len
            }
            c.save()
            c.rotate(angle, w / 2f, cy)
            paint.color = color
            path.reset()
            path.moveTo(px[0], py[0])
            for (i in 1 until count) path.lineTo(px[i], py[i])
            c.drawPath(path, paint)
            for (i in 1 until count - 1) {
                val roll = rnd.nextInt(100)
                val up = i % 2 == 0
                if (roll < 22) {
                    // double bond: a shorter parallel line on the inner side of the zigzag
                    val sx = px[i + 1] - px[i]
                    val sy = py[i + 1] - py[i]
                    val l = hypot(sx, sy)
                    val nx = -sy / l
                    val ny = sx / l
                    val off = bondW * 2.4f * (if (up) 1f else -1f)
                    c.drawLine(
                        px[i] + sx * 0.14f + nx * off, py[i] + sy * 0.14f + ny * off,
                        px[i + 1] - sx * 0.14f + nx * off, py[i + 1] - sy * 0.14f + ny * off, paint
                    )
                } else if (roll < 48) {
                    // branch pointing away from the chain, ending in a hetero atom
                    val dir = if (up) -1f else 1f
                    val bx = px[i]
                    val by = py[i] + dir * len * 0.95f
                    c.drawLine(px[i], py[i], bx, by, paint)
                    if (rnd.nextBoolean()) {
                        c.drawLine(px[i] + bondW * 2.4f, py[i], bx + bondW * 2.4f, by, paint)
                    }
                    paint.style = Paint.Style.FILL
                    paint.color = pal.accent(rnd.nextInt(3))
                    c.drawCircle(bx, by, len * 0.17f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = color
                } else if (roll < 56) {
                    // hetero atom inside the chain
                    paint.style = Paint.Style.FILL
                    paint.color = pal.accent(rnd.nextInt(3))
                    c.drawCircle(px[i], py[i], len * 0.16f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = color
                }
            }
            c.restore()
        }
    }
}
