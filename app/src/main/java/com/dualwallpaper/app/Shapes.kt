package com.dualwallpaper.app

import android.graphics.CornerPathEffect
import android.graphics.Path
import android.graphics.PathEffect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Shapes inspired by the Material 3 Expressive shape library
 * (cookie, clover, sunny, burst, flower, pill, arch, heart, bun ...), drawn procedurally.
 */
enum class ShapeKind {
    CIRCLE, SQUIRCLE, PILL, OVAL, ARCH, SEMICIRCLE,
    TRIANGLE, DIAMOND, PENTAGON, GEM, SLANTED,
    COOKIE4, COOKIE6, COOKIE9, COOKIE12,
    FLOWER, CLOVER4, CLOVER8, SUNNY,
    BURST, SOFT_BURST, HEART, BUN,
    EGG, DROP, WEDGE, SCALLOP, BLOB
}

object Shapes {
    private val TWO_PI: Float = (2.0 * PI).toFloat()

    /** Path centered on (0,0) that fits roughly inside radius [r]. */
    fun path(kind: ShapeKind, r: Float): Path = when (kind) {
        ShapeKind.CIRCLE -> Path().apply { addCircle(0f, 0f, r, Path.Direction.CW) }
        ShapeKind.SQUIRCLE -> polar { t ->
            r / (abs(cos(t)).pow(4f) + abs(sin(t)).pow(4f)).pow(0.25f)
        }
        ShapeKind.PILL -> Path().apply {
            addRoundRect(RectF(-r, -r * 0.55f, r, r * 0.55f), r * 0.55f, r * 0.55f, Path.Direction.CW)
        }
        ShapeKind.OVAL -> Path().apply {
            addOval(RectF(-r, -r * 0.65f, r, r * 0.65f), Path.Direction.CW)
        }
        ShapeKind.ARCH -> Path().apply {
            moveTo(-0.8f * r, r)
            lineTo(-0.8f * r, -0.2f * r)
            arcTo(RectF(-0.8f * r, -r, 0.8f * r, 0.6f * r), 180f, 180f)
            lineTo(0.8f * r, r)
            close()
        }
        ShapeKind.SEMICIRCLE -> Path().apply {
            arcTo(RectF(-r, -r, r, r), 180f, 180f)
            close()
            offset(0f, r * 0.5f)
        }
        ShapeKind.TRIANGLE -> regular(3, r * 1.05f, -90f)
        ShapeKind.DIAMOND -> poly(0f, -r, 0.75f * r, 0f, 0f, r, -0.75f * r, 0f)
        ShapeKind.PENTAGON -> regular(5, r, -90f)
        ShapeKind.GEM -> poly(
            -0.5f * r, -0.8f * r, 0.5f * r, -0.8f * r, r, 0f,
            0.5f * r, 0.8f * r, -0.5f * r, 0.8f * r, -r, 0f
        )
        ShapeKind.SLANTED -> poly(
            -0.55f * r, -0.8f * r, r, -0.8f * r, 0.55f * r, 0.8f * r, -r, 0.8f * r
        )
        ShapeKind.COOKIE4 -> polar { t -> r * (0.92f + 0.08f * cos(4f * t)) }
        ShapeKind.COOKIE6 -> polar { t -> r * (0.92f + 0.08f * cos(6f * t)) }
        ShapeKind.COOKIE9 -> polar { t -> r * (0.93f + 0.07f * cos(9f * t)) }
        ShapeKind.COOKIE12 -> polar { t -> r * (0.94f + 0.06f * cos(12f * t)) }
        ShapeKind.FLOWER -> polar { t -> r * (0.78f + 0.22f * cos(6f * t)) }
        ShapeKind.CLOVER4 -> polar { t -> r * (0.55f + 0.45f * abs(cos(2f * t))) }
        ShapeKind.CLOVER8 -> polar { t -> r * (0.6f + 0.4f * abs(cos(4f * t))) }
        ShapeKind.SUNNY -> polar { t -> r * (0.84f + 0.16f * cos(8f * t)) }
        ShapeKind.BURST -> star(12, r, r * 0.72f)
        ShapeKind.SOFT_BURST -> star(10, r, r * 0.75f)
        ShapeKind.HEART -> heart(r)
        ShapeKind.EGG -> egg(r)
        ShapeKind.DROP -> Path().apply {
            val q = 0.9f * r
            addRoundRect(RectF(-q, -q, q, q), floatArrayOf(q, q, 0f, 0f, q, q, q, q), Path.Direction.CW)
        }
        ShapeKind.WEDGE -> Path().apply {
            moveTo(0f, 0f)
            arcTo(RectF(-r, -r, r, r), -140f, 100f)
            close()
            offset(0f, 0.35f * r)
        }
        ShapeKind.SCALLOP -> polar { t -> r * (0.86f + 0.14f * abs(cos(5.5f * t))) }
        ShapeKind.BLOB -> polar { t ->
            r * (0.8f + 0.09f * cos(2f * t + 0.6f) + 0.07f * cos(3f * t + 2.1f) + 0.04f * cos(5f * t + 1.3f))
        }
        ShapeKind.BUN -> Path().apply {
            addRoundRect(RectF(-r, -0.95f * r, r, 0f), 0.45f * r, 0.45f * r, Path.Direction.CW)
            addRoundRect(RectF(-0.82f * r, -0.15f * r, 0.82f * r, 0.9f * r), 0.4f * r, 0.4f * r, Path.Direction.CW)
        }
    }

    /** Rounds the corners of polygon-like shapes. Null for shapes that are already smooth. */
    fun effect(kind: ShapeKind, r: Float): PathEffect? {
        val radius = when (kind) {
            ShapeKind.TRIANGLE -> 0.28f * r
            ShapeKind.DIAMOND -> 0.22f * r
            ShapeKind.PENTAGON -> 0.22f * r
            ShapeKind.GEM -> 0.14f * r
            ShapeKind.SLANTED -> 0.2f * r
            ShapeKind.ARCH -> 0.12f * r
            ShapeKind.SEMICIRCLE -> 0.1f * r
            ShapeKind.BURST -> 0.05f * r
            ShapeKind.SOFT_BURST -> 0.16f * r
            ShapeKind.WEDGE -> 0.08f * r
            ShapeKind.DROP -> 0.04f * r
            else -> 0f
        }
        return if (radius > 0f) CornerPathEffect(radius) else null
    }

    private fun egg(r: Float): Path {
        val path = Path()
        val steps = 180
        for (s in 0..steps) {
            val t = TWO_PI * s / steps
            val x = 0.78f * r * cos(t) * (1f - 0.28f * sin(t))
            val y = -r * sin(t)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun polar(fn: (Float) -> Float): Path {
        val path = Path()
        val steps = 240
        for (s in 0..steps) {
            val t = TWO_PI * s / steps
            val rr = fn(t)
            val x = rr * cos(t)
            val y = rr * sin(t)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun poly(vararg v: Float): Path {
        val path = Path()
        var i = 0
        while (i + 1 < v.size) {
            if (i == 0) path.moveTo(v[i], v[i + 1]) else path.lineTo(v[i], v[i + 1])
            i += 2
        }
        path.close()
        return path
    }

    private fun regular(n: Int, r: Float, startDeg: Float): Path {
        val path = Path()
        val start = Math.toRadians(startDeg.toDouble()).toFloat()
        for (i in 0 until n) {
            val a = start + TWO_PI * i / n
            val x = r * cos(a)
            val y = r * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun star(points: Int, outer: Float, inner: Float): Path {
        val path = Path()
        val total = points * 2
        for (i in 0 until total) {
            val rr = if (i % 2 == 0) outer else inner
            val a = -PI.toFloat() / 2f + PI.toFloat() * i / points
            val x = rr * cos(a)
            val y = rr * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun heart(r: Float): Path {
        val path = Path()
        val steps = 180
        val k = r / 16.5f
        for (s in 0..steps) {
            val t = TWO_PI * s / steps
            val x = 16f * sin(t).pow(3)
            val y = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t))
            if (s == 0) path.moveTo(x * k, y * k + 0.05f * r) else path.lineTo(x * k, y * k + 0.05f * r)
        }
        path.close()
        return path
    }
}
