package com.dualwallpaper.app

import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * Live wallpaper: the sky follows the sun at the saved location.
 * Static scene (no animation): it redraws once a minute while visible so the sky, the moon
 * phase and the location stay current. Nothing runs while the screen is off.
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
                // keep the saved location fresh (silent, only when permission was granted)
                SkyStore.refreshIfStale(applicationContext, 3L * 3_600_000L) { ok ->
                    if (ok) {
                        reload()
                        drawFrame()
                    }
                }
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
            val now = System.currentTimeMillis()
            val holder = surfaceHolder
            val canvas = try {
                holder.lockCanvas()
            } catch (e: Exception) {
                null
            }
            if (canvas != null) {
                try {
                    renderer.draw(canvas, width.toFloat(), height.toFloat(), sun, now, lat)
                } finally {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                        // surface went away
                    }
                }
            }
            handler.postDelayed(tick, 60_000L)
        }
    }
}
