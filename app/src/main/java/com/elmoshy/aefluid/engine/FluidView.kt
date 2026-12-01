package com.elmoshy.aefluid.engine

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.random.Random

/** GLSurfaceView + multi-touch: every finger is an independent fluid source with its own color flow. */
class FluidView(context: Context, private val settings: FluidSettings) : GLSurfaceView(context) {
    private val renderer = FluidRenderer(settings)

    private class Pointer(var x: Float, var y: Float, var t: Float)
    private val pointers = HashMap<Int, Pointer>()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    fun clear() = renderer.clear()

    private fun emitMove(p: Pointer, nx: Float, ny: Float) {
        val dx = nx - p.x
        val dy = ny - p.y
        if (dx != 0f || dy != 0f) {
            p.t += 0.002f
            renderer.addSplat(FluidRenderer.Splat(nx, ny, dx, dy, settings.palette.at(p.t)))
        }
        p.x = nx
        p.y = ny
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val p = Pointer(e.getX(i) / w, 1f - e.getY(i) / h, Random.nextFloat())
                pointers[e.getPointerId(i)] = p
                renderer.addSplat(FluidRenderer.Splat(p.x, p.y,
                    (Random.nextFloat() - 0.5f) * 0.004f, (Random.nextFloat() - 0.5f) * 0.004f,
                    settings.palette.at(p.t).map { it * 6f }.toFloatArray()))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val p = pointers[e.getPointerId(i)] ?: continue
                // Historical samples preserve fast strokes instead of jumping straight to the latest point.
                for (hIndex in 0 until e.historySize) {
                    val hx = e.getHistoricalX(i, hIndex) / w
                    val hy = 1f - e.getHistoricalY(i, hIndex) / h
                    emitMove(p, hx, hy)
                }
                emitMove(p, e.getX(i) / w, 1f - e.getY(i) / h)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointers.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> pointers.clear()
        }
        return true
    }
}
