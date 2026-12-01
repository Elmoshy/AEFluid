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

    /** Called on every finger down so the UI can come back with a simple tap. */
    var onDown: (() -> Unit)? = null

    fun clear() = renderer.clear()

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val p = Pointer(e.getX(i) / w, 1f - e.getY(i) / h, Random.nextFloat())
                pointers[e.getPointerId(i)] = p
                onDown?.invoke()
                renderer.addSplat(FluidRenderer.Splat(p.x, p.y,
                    (Random.nextFloat() - 0.5f) * 0.004f, (Random.nextFloat() - 0.5f) * 0.004f,
                    settings.palette.at(p.t).map { it * 6f }.toFloatArray()))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val p = pointers[e.getPointerId(i)] ?: continue
                val nx = e.getX(i) / w
                val ny = 1f - e.getY(i) / h
                val dx = nx - p.x
                val dy = ny - p.y
                if (dx != 0f || dy != 0f) {
                    p.t += 0.002f
                    renderer.addSplat(FluidRenderer.Splat(nx, ny, dx, dy, settings.palette.at(p.t)))
                }
                p.x = nx; p.y = ny
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointers.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> pointers.clear()
        }
        return true
    }
}
