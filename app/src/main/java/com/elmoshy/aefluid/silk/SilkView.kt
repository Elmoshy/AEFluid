package com.elmoshy.aefluid.silk

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.hypot
import kotlin.random.Random

/** GLSurfaceView for the Silk world: every finger draws its own stroke, copied by the symmetry. */
class SilkView(context: Context, settings: SilkSettings) : GLSurfaceView(context) {
    private val renderer = SilkRenderer(settings)

    private class Ptr(var x: Float, var y: Float, var t: Float)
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

    private fun piece(p: Ptr, nx: Float, ny: Float) {
        p.t += hypot(nx - p.x, ny - p.y) * 1.5f
        renderer.add(SilkRenderer.Seg(p.x, p.y, nx, ny, p.t))
        p.x = nx; p.y = ny
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val p = Ptr(e.getX(i) / w, 1f - e.getY(i) / h, Random.nextFloat())
                ptrs[e.getPointerId(i)] = p
                renderer.add(SilkRenderer.Seg(p.x, p.y, p.x, p.y, p.t))   // a dot, so a tap leaves a mark
                onUserTouch?.invoke()
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val p = ptrs[e.getPointerId(i)] ?: continue
                for (k in 0 until e.historySize) piece(p, e.getHistoricalX(i, k) / w, 1f - e.getHistoricalY(i, k) / h)
                piece(p, e.getX(i) / w, 1f - e.getY(i) / h)
            }
            MotionEvent.ACTION_UP -> { ptrs.clear(); onUserTouch?.invoke() }
            MotionEvent.ACTION_POINTER_UP -> ptrs.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> ptrs.clear()
        }
        renderer.touching = ptrs.isNotEmpty()
        return true
    }
}
