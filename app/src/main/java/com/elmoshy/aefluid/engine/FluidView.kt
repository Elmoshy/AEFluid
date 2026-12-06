package com.elmoshy.aefluid.engine

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.sqrt
import kotlin.random.Random

/** GLSurfaceView + multi-touch: every finger is an independent fluid source with its own color flow. */
open class FluidView(context: Context, private val settings: FluidSettings) : GLSurfaceView(context) {
    private val renderer = FluidRenderer(settings)

    /** Fired on the UI thread when a finger lands or lifts, so the controls can wake up. */
    var onUserTouch: (() -> Unit)? = null

    private class Pointer(var x: Float, var y: Float, var t: Float) {
        var carry = 0f      // distance travelled since the last stamp
        var accDx = 0f      // movement not yet turned into a stamp
        var accDy = 0f
    }

    private companion object {
        const val SPACING = 0.012f          // one stamp per 1.2% of the screen, however fast the touch samples arrive
        const val MAX_STAMPS_PER_MOVE = 8
        const val DYE_BOOST = 1.5f          // keeps the color density close to the old per-event look
        const val HUE_STEP = 0.005f
    }

    private val pointers = HashMap<Int, Pointer>()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    fun clear() = renderer.clear()

    /**
     * Turns raw touch samples into evenly spaced stamps. The old code made one splat per sample
     * (hundreds per second with history), which is what froze the app, especially with symmetry on.
     * The total impulse stays the same because every stamp carries the movement since the previous one.
     */
    private fun emitMove(p: Pointer, nx: Float, ny: Float) {
        val dx = nx - p.x
        val dy = ny - p.y
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-6f) return
        val total = p.carry + len
        var n = (total / SPACING).toInt()
        if (n == 0) {
            p.carry = total
            p.accDx += dx
            p.accDy += dy
        } else {
            n = n.coerceAtMost(MAX_STAMPS_PER_MOVE)
            val impulseX = (p.accDx + dx) / n
            val impulseY = (p.accDy + dy) / n
            val ux = dx / len
            val uy = dy / len
            for (k in 1..n) {
                val d = (k * SPACING - p.carry).coerceIn(0f, len)
                p.t += HUE_STEP
                val c = settings.palette.at(p.t)
                renderer.addSplat(FluidRenderer.Splat(
                    p.x + ux * d, p.y + uy * d, impulseX, impulseY,
                    floatArrayOf(c[0] * DYE_BOOST, c[1] * DYE_BOOST, c[2] * DYE_BOOST)))
            }
            p.carry = (total - n * SPACING).coerceIn(0f, SPACING)
            p.accDx = 0f
            p.accDy = 0f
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
                if (e.actionMasked == MotionEvent.ACTION_DOWN) onUserTouch?.invoke()
                val i = e.actionIndex
                val p = Pointer(e.getX(i) / w, 1f - e.getY(i) / h, Random.nextFloat())
                pointers[e.getPointerId(i)] = p
                if (settings.tool == 0) {
                    val c = settings.palette.at(p.t)
                    renderer.addSplat(FluidRenderer.Splat(p.x, p.y,
                        (Random.nextFloat() - 0.5f) * 0.004f, (Random.nextFloat() - 0.5f) * 0.004f,
                        floatArrayOf(c[0] * 6f, c[1] * 6f, c[2] * 6f)))
                }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val p = pointers[e.getPointerId(i)] ?: continue
                if (settings.tool == 0) {
                    // Historical samples keep fast strokes continuous; emitMove spaces them out.
                    for (hIndex in 0 until e.historySize) {
                        emitMove(p, e.getHistoricalX(i, hIndex) / w, 1f - e.getHistoricalY(i, hIndex) / h)
                    }
                    emitMove(p, e.getX(i) / w, 1f - e.getY(i) / h)
                } else {
                    p.x = e.getX(i) / w; p.y = 1f - e.getY(i) / h; p.t += HUE_STEP
                }
            }
            MotionEvent.ACTION_UP -> {
                pointers.clear()
                onUserTouch?.invoke()
            }
            MotionEvent.ACTION_POINTER_UP -> pointers.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> pointers.clear()
        }
        publishFields()
        return true
    }

    /** Held fingers become force fields when a tool other than Flow is selected. */
    private fun publishFields() {
        val tool = settings.tool
        if (tool == 0 || pointers.isEmpty()) {
            if (renderer.fields.isNotEmpty()) renderer.fields = emptyArray()
            return
        }
        renderer.fields = pointers.values.take(4).map { p ->
            when (tool) {
                1 -> FluidRenderer.Field(p.x, p.y, 1f, 0.5f, false, p.t)       // black hole: pull plus a little spin
                2 -> FluidRenderer.Field(p.x, p.y, -1.2f, 0f, true, p.t)       // repel
                3 -> FluidRenderer.Field(p.x, p.y, 0.15f, -1.6f, true, p.t)    // vortex clockwise
                else -> FluidRenderer.Field(p.x, p.y, 0.15f, 1.6f, true, p.t)  // vortex counterclockwise
            }
        }.toTypedArray()
    }
}
