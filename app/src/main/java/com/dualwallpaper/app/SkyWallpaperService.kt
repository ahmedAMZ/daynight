package com.dualwallpaper.app

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * Live wallpaper: the sky follows the sun at the saved location.
 * It draws only while visible: about 5 frames per second at night (twinkling stars) and
 * once a minute during the day. Nothing runs while the screen is off.
 */
class SkyWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var renderer = SkyRenderer(0)
        private var visible = false
        private var width = 0
        private var height = 0
        private var lat = 30.0
        private var lon = 31.0
        private val startTime = SystemClock.elapsedRealtime()
        private val tick = Runnable { drawFrame() }

        private fun reload() {
            val ctx = applicationContext
            renderer = SkyRenderer(SkyStore.preset(ctx))
            val loc = SkyStore.location(ctx)
            lat = loc.first
            lon = loc.second
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            reload()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(tick)
            if (visible) {
                reload()
                drawFrame()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder?) {
            visible = false
            handler.removeCallbacks(tick)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(tick)
            super.onDestroy()
        }

        private fun drawFrame() {
            handler.removeCallbacks(tick)
            if (!visible || width <= 0 || height <= 0) return
            val sun = SkyMath.sunPosition(System.currentTimeMillis(), lat, lon)
            val seconds = (SystemClock.elapsedRealtime() - startTime) / 1000f
            val holder = surfaceHolder
            val canvas = try {
                holder.lockCanvas()
            } catch (e: Exception) {
                null
            }
            if (canvas != null) {
                try {
                    renderer.draw(canvas, width.toFloat(), height.toFloat(), sun, seconds)
                } finally {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                        // surface went away
                    }
                }
            }
            val delay = if (renderer.starAlpha(sun) > 0.01f) 200L else 60_000L
            handler.postDelayed(tick, delay)
        }
    }
}
