package com.dualwallpaper.app

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Sun position: [elevation] in degrees above the horizon, [hourAngle] in radians (negative = morning). */
class SunPos(val elevation: Double, val hourAngle: Double)

/** Low-precision solar position (Astronomical Almanac), computed fully on the device. */
object SkyMath {

    private fun mod(a: Double, b: Double): Double {
        val r = a % b
        return if (r < 0) r + b else r
    }

    fun sunPosition(millis: Long, lat: Double, lon: Double): SunPos {
        val jd = millis / 86400000.0 + 2440587.5
        val n = jd - 2451545.0
        val meanLon = mod(280.460 + 0.9856474 * n, 360.0)
        val g = Math.toRadians(mod(357.528 + 0.9856003 * n, 360.0))
        val lambda = Math.toRadians(meanLon + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val eps = Math.toRadians(23.439 - 0.0000004 * n)
        val decl = asin(sin(eps) * sin(lambda))
        val ra = atan2(cos(eps) * sin(lambda), cos(lambda))
        val gmstHours = mod(18.697374558 + 24.06570982441908 * n, 24.0)
        val lst = Math.toRadians(gmstHours * 15.0 + lon)
        val rawHa = lst - ra
        val ha = atan2(sin(rawHa), cos(rawHa))
        val latR = Math.toRadians(lat)
        val sinEl = sin(latR) * sin(decl) + cos(latR) * cos(decl) * cos(ha)
        val el = Math.toDegrees(asin(sinEl.coerceIn(-1.0, 1.0)))
        return SunPos(el, ha)
    }

    /** Sunrise and sunset (epoch millis) of the local day that starts at [dayStart]; null if the sun never crosses. */
    fun sunTimes(dayStart: Long, lat: Double, lon: Double): Pair<Long?, Long?> {
        var rise: Long? = null
        var set: Long? = null
        val step = 5L * 60_000L
        var prev = sunPosition(dayStart, lat, lon).elevation
        var t = dayStart + step
        val end = dayStart + 24L * 3_600_000L
        while (t <= end) {
            val cur = sunPosition(t, lat, lon).elevation
            if (rise == null && prev < -0.833 && cur >= -0.833) rise = t
            if (set == null && prev >= -0.833 && cur < -0.833) set = t
            prev = cur
            t += step
        }
        return Pair(rise, set)
    }

    const val SYNODIC = 29.530588853

    /** Age of the moon in days since the last new moon (0 = new moon, about 14.8 = full moon). */
    fun moonAge(millis: Long): Double {
        val jd = millis / 86400000.0 + 2440587.5
        return mod(jd - 2451550.1, SYNODIC)
    }

    fun dayStart(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}

/** Saved live wallpaper choice and location. */
object SkyStore {
    private const val PREFS = "dualwallpaper"
    const val PRESET_COUNT = 4

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun preset(context: Context): Int =
        prefs(context).getInt("sky_preset", 0).coerceIn(0, PRESET_COUNT - 1)

    fun setPreset(context: Context, value: Int) {
        prefs(context).edit().putInt("sky_preset", value.coerceIn(0, PRESET_COUNT - 1)).apply()
    }

    fun hasLocation(context: Context): Boolean = prefs(context).contains("sky_lat")

    /** Saved location, or an approximation from the time zone when none was saved. */
    fun location(context: Context): Pair<Double, Double> {
        val p = prefs(context)
        if (p.contains("sky_lat") && p.contains("sky_lon")) {
            return Pair(p.getFloat("sky_lat", 30f).toDouble(), p.getFloat("sky_lon", 31f).toDouble())
        }
        val offsetHours = TimeZone.getDefault().rawOffset / 3_600_000.0
        return Pair(30.0, (offsetHours * 15.0).coerceIn(-180.0, 180.0))
    }

    fun setLocation(context: Context, lat: Double, lon: Double) {
        prefs(context).edit()
            .putFloat("sky_lat", lat.toFloat())
            .putFloat("sky_lon", lon.toFloat())
            .putLong("sky_loc_time", System.currentTimeMillis())
            .apply()
    }

    /** Updates the location silently when it is older than [maxAgeMs] and permission is granted. */
    fun refreshIfStale(context: Context, maxAgeMs: Long, onDone: (Boolean) -> Unit = {}) {
        val last = prefs(context).getLong("sky_loc_time", 0L)
        if (!hasLocationPermission(context) || System.currentTimeMillis() - last < maxAgeMs) {
            onDone(false)
            return
        }
        updateLocation(context, onDone)
    }

    fun clearLocation(context: Context) {
        prefs(context).edit().remove("sky_lat").remove("sky_lon").apply()
    }

    /** True while our live wallpaper is the one the system is showing. */
    fun isActive(context: Context): Boolean {
        return try {
            val info = WallpaperManager.getInstance(context.applicationContext).wallpaperInfo
            info != null && info.serviceName == SkyWallpaperService::class.java.name
        } catch (e: Exception) {
            false
        }
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads the coarse location once and stores it. [onDone] runs on the main thread. */
    fun updateLocation(context: Context, onDone: (Boolean) -> Unit) {
        val app = context.applicationContext
        if (!hasLocationPermission(app)) {
            onDone(false)
            return
        }
        try {
            val lm = app.getSystemService(LocationManager::class.java)
            val providers = lm.getProviders(true)
            var best: Location? = null
            for (name in providers) {
                val loc = try {
                    lm.getLastKnownLocation(name)
                } catch (e: SecurityException) {
                    null
                }
                if (loc != null && (best == null || loc.time > best.time)) best = loc
            }
            if (best != null) {
                setLocation(app, best.latitude, best.longitude)
                onDone(true)
                return
            }
            val provider = when {
                providers.contains("fused") -> "fused"
                providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                providers.isNotEmpty() -> providers[0]
                else -> null
            }
            if (provider == null) {
                onDone(false)
                return
            }
            lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(app)) { loc ->
                if (loc != null) {
                    setLocation(app, loc.latitude, loc.longitude)
                    onDone(true)
                } else {
                    onDone(false)
                }
            }
        } catch (e: Exception) {
            onDone(false)
        }
    }
}

/** Colors of the sky for one moment of the day. */
private class SkyColors(
    val top: Int, val horizon: Int, val glow: Int, val ground: Int, val sea: Int
)

/** Draws the whole scene. One instance per surface / preview; it is not thread safe. */
class SkyRenderer(private val preset: Int) {

    private class Star(val x: Float, val y: Float, val size: Float, val phase: Float, val speed: Float)

    private val stars: List<Star> = run {
        val r = Random(20240611)
        List(90) {
            Star(
                r.nextFloat(), r.nextFloat(), 0.5f + r.nextFloat() * 1.1f,
                r.nextFloat() * 6.28f, 0.6f + r.nextFloat() * 1.6f
            )
        }
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private val night = SkyColors(0xFF070B22.toInt(), 0xFF1B2A55.toInt(), 0xFF3A4A8C.toInt(), 0xFF0A1220.toInt(), 0xFF0B1B3A.toInt())
    private val dawn = SkyColors(0xFF5B5F9E.toInt(), 0xFFF6A98B.toInt(), 0xFFFFD2A1.toInt(), 0xFF4A3B5C.toInt(), 0xFF5A6FA0.toInt())
    private val dusk = SkyColors(0xFF3E3A7A.toInt(), 0xFFF0714F.toInt(), 0xFFFFA25C.toInt(), 0xFF3A2748.toInt(), 0xFF5A4A8A.toInt())
    private val day = SkyColors(0xFF6FB5F0.toInt(), 0xFFD7EEFB.toInt(), 0xFFFFFFFF.toInt(), 0xFF3F8F5B.toInt(), 0xFF3C9AD6.toInt())

    private fun mix(a: SkyColors, b: SkyColors, t: Float): SkyColors = SkyColors(
        ColorUtils.blendARGB(a.top, b.top, t),
        ColorUtils.blendARGB(a.horizon, b.horizon, t),
        ColorUtils.blendARGB(a.glow, b.glow, t),
        ColorUtils.blendARGB(a.ground, b.ground, t),
        ColorUtils.blendARGB(a.sea, b.sea, t)
    )

    private fun colorsFor(sun: SunPos): SkyColors {
        val el = sun.elevation.toFloat()
        val warm = if (sun.hourAngle < 0) dawn else dusk
        return when {
            el <= -12f -> night
            el < -2f -> mix(night, warm, (el + 12f) / 10f)
            el < 12f -> mix(warm, day, (el + 2f) / 14f)
            else -> day
        }
    }

    /** 0 = no stars, 1 = full night. */
    fun starAlpha(sun: SunPos): Float = ((-sun.elevation.toFloat() - 1f) / 9f).coerceIn(0f, 1f)

    private fun horizonFraction(): Float = when (preset) {
        0 -> 0.62f
        1 -> 0.70f
        2 -> 0.58f
        else -> 0.50f
    }

    fun render(width: Int, height: Int, sun: SunPos, millis: Long, lat: Double): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), width.toFloat(), height.toFloat(), sun, millis, lat)
        return bmp
    }

    fun draw(c: Canvas, w: Float, h: Float, sun: SunPos, millis: Long, lat: Double) {
        val col = colorsFor(sun)
        val hy = horizonFraction() * h
        val elRad = Math.toRadians(sun.elevation)
        val sinEl = sin(elRad).toFloat()
        val sunX = w * (0.5f + 0.42f * sin(sun.hourAngle).toFloat())
        val sunY = hy - sinEl * hy * 0.8f
        val moonX = w - sunX
        val moonY = hy + sinEl * hy * 0.8f
        val sunVisible = ((sun.elevation.toFloat() + 6f) / 8f).coerceIn(0f, 1f)
        val nightAmount = starAlpha(sun)

        // sky
        paint.shader = LinearGradient(0f, 0f, 0f, hy, col.top, col.horizon, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        c.drawRect(0f, 0f, w, h, paint)

        // glow around the sun (strongest near the horizon)
        if (sunVisible > 0f) {
            val strength = (0.35f + 0.45f * (1f - (sun.elevation.toFloat() / 40f).coerceIn(0f, 1f))) * sunVisible
            paint.shader = RadialGradient(
                sunX, sunY, w * 0.75f,
                ColorUtils.setAlphaComponent(col.glow, (strength * 255).toInt().coerceIn(0, 255)),
                ColorUtils.setAlphaComponent(col.glow, 0), Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w, h, paint)
        }
        paint.shader = null

        // stars
        if (nightAmount > 0.01f) {
            val unit = w / 540f
            for (s in stars) {
                val twinkle = 0.6f + 0.4f * sin(s.phase)
                val a = (nightAmount * twinkle * 255f).toInt().coerceIn(0, 255)
                paint.color = ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), a)
                c.drawCircle(s.x * w, s.y * hy * 0.85f, s.size * unit * 1.6f, paint)
            }
        }

        val ringUnit = w / 540f
        val twoPi = (2.0 * PI).toFloat()

        // moon (opposite the sun) with its real phase for today's date
        val moonAlpha = ((-sun.elevation.toFloat() - 3f) / 10f).coerceIn(0f, 1f)
        if (moonAlpha > 0.01f) {
            val r = w * 0.055f
            val f = (SkyMath.moonAge(millis) / SkyMath.SYNODIC).toFloat()
            val phaseCos = cos(twoPi * f)
            val illum = (1f - phaseCos) / 2f
            val moonLight = 0xFFF4F1E4.toInt()
            val ring = 0xFFDDE6FF.toInt()
            paint.shader = RadialGradient(
                moonX, moonY, r * 4f,
                ColorUtils.setAlphaComponent(ring, ((20 + 60 * illum) * moonAlpha).toInt().coerceIn(0, 255)),
                ColorUtils.setAlphaComponent(ring, 0), Shader.TileMode.CLAMP
            )
            c.drawCircle(moonX, moonY, r * 4f, paint)
            paint.shader = null
            // dark side of the disc (faint earthshine), so a new moon is still hinted
            paint.color = ColorUtils.setAlphaComponent(0xFF8C93AD.toInt(), (70 * moonAlpha).toInt())
            c.drawCircle(moonX, moonY, r, paint)
            // lit part: limb arc + terminator arc
            val side = (if (f < 0.5f) 1f else -1f) * (if (lat >= 0) 1f else -1f)
            val steps = 40
            path.reset()
            for (i in 0..steps) {
                val a = (-PI / 2 + PI * i / steps).toFloat()
                val x = moonX + side * r * cos(a)
                val y = moonY + r * sin(a)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (i in steps downTo 0) {
                val a = (-PI / 2 + PI * i / steps).toFloat()
                path.lineTo(moonX + side * phaseCos * r * cos(a), moonY + r * sin(a))
            }
            path.close()
            paint.color = ColorUtils.setAlphaComponent(moonLight, (255 * moonAlpha).toInt())
            c.drawPath(path, paint)
            // thin glowing rings, softer when the moon is thin
            glowRings(c, moonX, moonY, r, ring, moonAlpha * (0.25f + 0.75f * illum), ringUnit)
        }

        // sun disc
        if (sunVisible > 0f) {
            val r = w * 0.07f
            val sunColor = ColorUtils.blendARGB(
                0xFFFFA64D.toInt(), 0xFFFFF6D6.toInt(), (sun.elevation.toFloat() / 25f).coerceIn(0f, 1f)
            )
            paint.shader = RadialGradient(
                sunX, sunY, r * 3f,
                ColorUtils.setAlphaComponent(sunColor, (160 * sunVisible).toInt()),
                ColorUtils.setAlphaComponent(sunColor, 0), Shader.TileMode.CLAMP
            )
            c.drawCircle(sunX, sunY, r * 3f, paint)
            paint.shader = null
            paint.color = ColorUtils.setAlphaComponent(sunColor, (255 * sunVisible).toInt())
            c.drawCircle(sunX, sunY, r, paint)
            glowRings(c, sunX, sunY, r, sunColor, sunVisible, ringUnit)
        }

        when (preset) {
            0 -> horizonScene(c, w, h, hy, col)
            1 -> hillsScene(c, w, h, hy, col)
            2 -> oceanScene(c, w, h, hy, col, sunX, sunVisible, moonX, moonAlpha)
            else -> abstractScene(c, w, h, col, sunX, sunY, nightAmount)
        }
    }

    /** Three thin, small, softly glowing rings around the sun or the moon (static). */
    private fun glowRings(c: Canvas, x: Float, y: Float, r: Float, color: Int, amount: Float, unit: Float) {
        if (amount <= 0.01f) return
        val saved = paint.style
        paint.style = Paint.Style.STROKE
        paint.shader = null
        val radii = floatArrayOf(1.65f, 2.25f, 2.95f)
        val alphas = floatArrayOf(110f, 80f, 55f)
        for (k in 0..2) {
            val rr = r * radii[k]
            // soft glow
            paint.strokeWidth = 5f * unit
            paint.color = ColorUtils.setAlphaComponent(color, (alphas[k] * 0.35f * amount).toInt().coerceIn(0, 255))
            c.drawCircle(x, y, rr, paint)
            // crisp hairline
            paint.strokeWidth = max(1f, 1.1f * unit)
            paint.color = ColorUtils.setAlphaComponent(color, (alphas[k] * amount).toInt().coerceIn(0, 255))
            c.drawCircle(x, y, rr, paint)
        }
        paint.style = saved
    }

    private fun horizonScene(c: Canvas, w: Float, h: Float, hy: Float, col: SkyColors) {
        val top = ColorUtils.blendARGB(col.horizon, col.ground, 0.55f)
        paint.shader = LinearGradient(0f, hy, 0f, h, top, col.ground, Shader.TileMode.CLAMP)
        c.drawRect(0f, hy, w, h, paint)
        // thin haze on the horizon line
        paint.shader = LinearGradient(
            0f, hy - h * 0.03f, 0f, hy,
            ColorUtils.setAlphaComponent(col.horizon, 0), ColorUtils.setAlphaComponent(col.horizon, 150),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, hy - h * 0.03f, w, hy, paint)
        paint.shader = null
    }

    private fun hillsScene(c: Canvas, w: Float, h: Float, hy: Float, col: SkyColors) {
        val amounts = floatArrayOf(0.30f, 0.62f, 1.0f)
        val bases = floatArrayOf(hy - h * 0.03f, hy + h * 0.06f, hy + h * 0.16f)
        val amps = floatArrayOf(h * 0.05f, h * 0.06f, h * 0.05f)
        val phases = floatArrayOf(0.4f, 2.1f, 4.0f)
        val freqs = floatArrayOf(1.3f, 1.0f, 0.8f)
        for (i in 0..2) {
            val color = ColorUtils.blendARGB(col.horizon, col.ground, amounts[i])
            path.reset()
            path.moveTo(0f, h)
            var x = 0f
            val stepX = w / 24f
            while (x <= w + stepX) {
                val t = x / w * 6.28f * freqs[i] + phases[i]
                val y = bases[i] - amps[i] * (0.6f * sin(t) + 0.4f * sin(t * 2.3f + 1f))
                path.lineTo(x, y)
                x += stepX
            }
            path.lineTo(w, h)
            path.close()
            paint.shader = LinearGradient(
                0f, bases[i] - amps[i], 0f, h,
                ColorUtils.blendARGB(color, col.horizon, 0.12f),
                ColorUtils.blendARGB(color, 0xFF000000.toInt(), 0.25f), Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
        }
        paint.shader = null
    }

    private fun oceanScene(
        c: Canvas, w: Float, h: Float, hy: Float, col: SkyColors,
        sunX: Float, sunVisible: Float, moonX: Float, moonAlpha: Float
    ) {
        val top = ColorUtils.blendARGB(col.horizon, col.sea, 0.45f)
        paint.shader = LinearGradient(
            0f, hy, 0f, h, top, ColorUtils.blendARGB(col.sea, 0xFF000000.toInt(), 0.35f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, hy, w, h, paint)
        paint.shader = null

        // light reflection under the sun or the moon
        val lightX = if (sunVisible >= moonAlpha) sunX else moonX
        val lightA = max(sunVisible, moonAlpha)
        if (lightA > 0.02f) {
            val lightColor = if (sunVisible >= moonAlpha) col.glow else 0xFFDDE6FF.toInt()
            var y = hy + h * 0.004f
            var i = 0
            while (y < h) {
                val k = (y - hy) / (h - hy)
                val half = w * (0.02f + 0.16f * k) * (0.6f + 0.4f * sin(i * 1.7f))
                val a = (200f * lightA * (1f - k)).toInt().coerceIn(0, 255)
                paint.color = ColorUtils.setAlphaComponent(lightColor, a)
                c.drawRoundRect(lightX - half, y, lightX + half, y + h * 0.004f + k * h * 0.004f, 6f, 6f, paint)
                y += h * 0.012f + k * h * 0.018f
                i++
            }
        }

        // quiet wave lines
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f, w / 400f)
        paint.strokeCap = Paint.Cap.ROUND
        for (row in 0 until 6) {
            val k = (row + 1) / 7f
            val y = hy + (h - hy) * k * k
            paint.color = ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), (20 + 18 * k).toInt())
            path.reset()
            var x = -w * 0.05f
            path.moveTo(x, y)
            while (x < w * 1.05f) {
                val wave = h * 0.004f * (1f + k) * sin(x / w * 18f + row * 1.3f)
                path.lineTo(x, y + wave)
                x += w / 40f
            }
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun abstractScene(c: Canvas, w: Float, h: Float, col: SkyColors, sunX: Float, sunY: Float, night: Float) {
        val blobA = ColorUtils.blendARGB(col.horizon, col.top, 0.5f)
        val blobB = ColorUtils.blendARGB(col.glow, col.horizon, 0.5f)
        val blobC = ColorUtils.blendARGB(col.top, col.ground, 0.4f)
        val spots = arrayOf(
            floatArrayOf(0.15f, 0.78f, 0.75f),
            floatArrayOf(0.90f, 0.62f, 0.65f),
            floatArrayOf(0.35f, 0.95f, 0.55f)
        )
        val colors = intArrayOf(blobA, blobB, blobC)
        for (i in 0..2) {
            val cx = w * spots[i][0]
            val cy = h * spots[i][1]
            val rad = w * spots[i][2]
            val alpha = (150 * (1f - 0.35f * night)).toInt()
            paint.shader = RadialGradient(
                cx, cy, rad,
                ColorUtils.setAlphaComponent(colors[i], alpha),
                ColorUtils.setAlphaComponent(colors[i], 0), Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w, h, paint)
        }
        // big soft halo that follows the sun
        paint.shader = RadialGradient(
            sunX, min(sunY, h * 0.9f), w * 0.55f,
            ColorUtils.setAlphaComponent(col.glow, 90), ColorUtils.setAlphaComponent(col.glow, 0),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }
}
