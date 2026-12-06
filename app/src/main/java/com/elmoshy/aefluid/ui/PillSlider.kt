package com.elmoshy.aefluid.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View

/**
 * Modern slider: a fat pill track with fully round ends and a white ball that rides inside it.
 * The pill fills with a gradient up to the ball (or shows the whole gradient for color pickers).
 */
class PillSlider(ctx: Context) : View(ctx) {
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    var onChange: ((Float) -> Unit)? = null

    /** Gradient colors, read on every draw so color sliders stay live while other sliders move. */
    var colors: () -> IntArray = { intArrayOf(Color.WHITE, Color.WHITE) }

    /** true = the whole track shows the gradient (color pickers); false = gradient fills up to the ball. */
    var fullTrack = false

    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val fill = RectF()
    private val trackH = 30f * d
    private val pad = 4f * d

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthSpec), (trackH + 2f * pad + 4f * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val top = (height - trackH) / 2f
        val r = trackH / 2f
        rect.set(pad, top, width - pad, top + trackH)
        val raw = colors()
        val cols = if (raw.size >= 2) raw else IntArray(2) { raw.firstOrNull() ?: Color.WHITE }
        val shader = LinearGradient(rect.left, 0f, rect.right, 0f, cols, null, Shader.TileMode.CLAMP)

        val cx = rect.left + r + progress * (rect.width() - 2f * r)
        val cy = top + r

        if (fullTrack) {
            paint.shader = shader
            c.drawRoundRect(rect, r, r, paint)
        } else {
            paint.shader = null
            paint.color = 0x2EFFFFFF
            c.drawRoundRect(rect, r, r, paint)
            fill.set(rect.left, top, cx + r, top + trackH)
            paint.shader = shader
            c.drawRoundRect(fill, r, r, paint)
        }

        paint.shader = null
        val kr = r - 3.5f * d
        paint.color = 0x44000000
        c.drawCircle(cx, cy + 1.2f * d, kr + 1.6f * d, paint)
        paint.color = Color.WHITE
        c.drawCircle(cx, cy, kr, paint)
    }

    private fun move(x: Float) {
        val r = trackH / 2f
        val span = (width - 2f * pad - 2f * r).coerceAtLeast(1f)
        val p = ((x - pad - r) / span).coerceIn(0f, 1f)
        if (p != progress) {
            progress = p
            onChange?.invoke(p)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true); move(e.x) }
            MotionEvent.ACTION_MOVE -> move(e.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }
}
