package com.elmoshy.aefluid.wallpaper

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.elmoshy.aefluid.engine.FluidSettings
import com.elmoshy.aefluid.engine.FluidView
import com.elmoshy.aefluid.particles.ParticleSettings
import com.elmoshy.aefluid.particles.ParticleView
import com.elmoshy.aefluid.storage.Store

/**
 * Live wallpaper: the Fluid or Particles world drawn straight onto the wallpaper surface, using the look you last
 * saved in the app. It pauses when the screen is off or hidden, and can be capped at 30 fps to save battery.
 */
class AEFluidWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = GLEngine()

    private inner class GLEngine : Engine() {
        private val ui = Handler(Looper.getMainLooper())
        private var view: GLSurfaceView? = null
        private var destroyView: (() -> Unit)? = null
        private var sendTouch: ((MotionEvent) -> Unit)? = null
        private var signature = 0
        private var saver = true
        private var surfaceReady = false
        private var format = 0
        private var width = 0
        private var height = 0

        // Both views draw into the wallpaper's own surface instead of a window of their own.
        private inner class FluidWp(ctx: Context, s: FluidSettings) : FluidView(ctx, s) {
            override fun getHolder(): SurfaceHolder = this@GLEngine.surfaceHolder
            fun destroy() = super.onDetachedFromWindow()
        }

        private inner class ParticleWp(ctx: Context, s: ParticleSettings) : ParticleView(ctx, s) {
            override fun getHolder(): SurfaceHolder = this@GLEngine.surfaceHolder
            fun destroy() = super.onDetachedFromWindow()
        }

        private val tick = object : Runnable {
            override fun run() {
                view?.requestRender()
                ui.postDelayed(this, 33)
            }
        }

        private fun prefs() = getSharedPreferences("wallpaper", MODE_PRIVATE)

        private fun computeSignature(): Int =
            (prefs().all.toString() + getSharedPreferences("aefluid", MODE_PRIVATE).getString("last", "") +
                getSharedPreferences("worlds", MODE_PRIVATE).all.toString()).hashCode()

        private fun teardown() {
            ui.removeCallbacks(tick)
            destroyView?.invoke()
            destroyView = null; sendTouch = null; view = null
        }

        private fun rebuild() {
            teardown()
            val wp = prefs()
            saver = wp.getBoolean("saver", true)
            val ctx = this@AEFluidWallpaperService
            val v: GLSurfaceView
            if (wp.getInt("world", 0) == 1) {
                val s = ParticleSettings()
                s.load(getSharedPreferences("worlds", MODE_PRIVATE))
                val pv = ParticleWp(ctx, s)
                destroyView = { pv.destroy() }
                sendTouch = { e -> pv.onTouchEvent(e) }
                v = pv
            } else {
                val s = FluidSettings()
                val store = Store(ctx)
                store.loadLast()?.let { s.load(it) }
                store.loadMisc(s)
                s.tool = 0
                s.tilt = 0f
                if (s.auto < 0.35f) s.auto = 0.35f   // keep it alive without touch
                val fv = FluidWp(ctx, s)
                destroyView = { fv.destroy() }
                sendTouch = { e -> fv.onTouchEvent(e) }
                v = fv
            }
            if (!wp.getBoolean("touch", true)) sendTouch = null
            if (saver) v.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            if (width > 0) v.layout(0, 0, width, height)
            view = v
            signature = computeSignature()
            if (surfaceReady) {   // the surface already exists, so introduce it to the new view by hand
                v.surfaceCreated(surfaceHolder)
                v.surfaceChanged(surfaceHolder, format, width, height)
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, fmt: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, fmt, w, h)
            format = fmt; width = w; height = h
            if (view == null) rebuild() else view?.layout(0, 0, w, h)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                if (view != null && computeSignature() != signature) rebuild()   // you changed a look or a wallpaper setting
                view?.onResume()
                if (saver) { ui.removeCallbacks(tick); ui.post(tick) }
            } else {
                ui.removeCallbacks(tick)
                view?.onPause()
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            sendTouch?.invoke(event)
            super.onTouchEvent(event)
        }

        override fun onDestroy() {
            teardown()
            super.onDestroy()
        }
    }
}
