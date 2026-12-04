package com.elmoshy.aefluid.silk

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent

/** GLSurfaceView for the Silk world: every finger draws its own smooth stroke, copied by the symmetry. */
class SilkView(context: Context, settings: SilkSettings) : GLSurfaceView(context) {
    private val renderer = SilkRenderer(settings)
    private val active = HashSet<Int>()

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

    private fun endAll() {
        for (id in active) renderer.pointer(id, 2, 0f, 0f)
        active.clear()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                active.add(id)
                renderer.pointer(id, 0, e.getX(i) / w, 1f - e.getY(i) / h)
                onUserTouch?.invoke()
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                if (id !in active) continue
                for (k in 0 until e.historySize) renderer.pointer(id, 1, e.getHistoricalX(i, k) / w, 1f - e.getHistoricalY(i, k) / h)
                renderer.pointer(id, 1, e.getX(i) / w, 1f - e.getY(i) / h)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                if (active.remove(id)) renderer.pointer(id, 2, 0f, 0f)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { endAll(); onUserTouch?.invoke() }
        }
        return true
    }
}
