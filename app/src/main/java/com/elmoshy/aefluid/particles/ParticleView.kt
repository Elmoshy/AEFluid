package com.elmoshy.aefluid.particles

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.view.MotionEvent

/** GLSurfaceView for the Particles world: up to 5 fingers, each one an emitter or gravity well. */
open class ParticleView(context: Context, settings: ParticleSettings) : GLSurfaceView(context) {
    private val renderer = ParticleRenderer(settings, context.resources.displayMetrics.density)

    private class Ptr(var x: Float, var y: Float, var vx: Float, var vy: Float, var t: Long)
    private val ptrs = HashMap<Int, Ptr>()

    /** Called on every finger down and up so the UI can wake up. */
    var onUserTouch: (() -> Unit)? = null

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    fun clear() = renderer.clear()

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val now = SystemClock.uptimeMillis()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                ptrs[e.getPointerId(i)] = Ptr(e.getX(i) / w, 1f - e.getY(i) / h, 0f, 0f, now)
                onUserTouch?.invoke()
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val p = ptrs[e.getPointerId(i)] ?: continue
                val nx = e.getX(i) / w
                val ny = 1f - e.getY(i) / h
                val dtS = (now - p.t).coerceAtLeast(1L) / 1000f
                p.vx = (p.vx * 0.5f + 0.5f * (nx - p.x) / dtS).coerceIn(-6f, 6f)
                p.vy = (p.vy * 0.5f + 0.5f * (ny - p.y) / dtS).coerceIn(-6f, 6f)
                p.x = nx; p.y = ny; p.t = now
            }
            MotionEvent.ACTION_UP -> { ptrs.clear(); onUserTouch?.invoke() }
            MotionEvent.ACTION_POINTER_UP -> ptrs.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> ptrs.clear()
        }
        renderer.emitters = ptrs.values.take(5).map { ParticleRenderer.Emitter(it.x, it.y, it.vx, it.vy, it.t) }.toTypedArray()
        return true
    }
}
