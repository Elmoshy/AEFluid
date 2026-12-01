package com.elmoshy.aefluid.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Tiny hand-drawn icon set on a 24 unit grid, so the UI needs no image assets. */
class IconView(ctx: Context, var kind: Kind) : View(ctx) {
    enum class Kind { PAUSE, PLAY, CLEAR, DICE, TUNE, DOT, CHEVRON }

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 2f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    var tint: Int = Color.WHITE
        set(v) { field = v; invalidate() }

    fun set(k: Kind, color: Int) { kind = k; tint = color }

    override fun onDraw(c: Canvas) {
        line.color = tint; fill.color = tint
        val u = minOf(width, height) / 24f
        c.save()
        c.translate((width - 24 * u) / 2f, (height - 24 * u) / 2f)
        c.scale(u, u)
        when (kind) {
            Kind.PAUSE -> { line.strokeWidth = 3f; c.drawLine(8.5f, 6.5f, 8.5f, 17.5f, line); c.drawLine(15.5f, 6.5f, 15.5f, 17.5f, line) }
            Kind.PLAY -> {
                val p = Path().apply { moveTo(8.5f, 6f); lineTo(18f, 12f); lineTo(8.5f, 18f); close() }
                line.strokeWidth = 2.4f; c.drawPath(p, line); c.drawPath(p, fill)
            }
            Kind.CLEAR -> { line.strokeWidth = 2.2f; c.drawLine(6.5f, 6.5f, 17.5f, 17.5f, line); c.drawLine(17.5f, 6.5f, 6.5f, 17.5f, line) }
            Kind.DICE -> {
                line.strokeWidth = 1.9f
                c.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 4f, 4f, line)
                for (pt in listOf(9f to 9f, 15f to 9f, 12f to 12f, 9f to 15f, 15f to 15f)) c.drawCircle(pt.first, pt.second, 1.15f, fill)
            }
            Kind.TUNE -> {
                line.strokeWidth = 1.9f
                c.drawLine(4.5f, 8f, 6.8f, 8f, line); c.drawLine(11.4f, 8f, 19.5f, 8f, line); c.drawCircle(9.1f, 8f, 2.3f, line)
                c.drawLine(4.5f, 16f, 12.6f, 16f, line); c.drawLine(17.2f, 16f, 19.5f, 16f, line); c.drawCircle(14.9f, 16f, 2.3f, line)
            }
            Kind.CHEVRON -> { line.strokeWidth = 2.4f; c.drawLine(6.5f, 9.5f, 12f, 15f, line); c.drawLine(12f, 15f, 17.5f, 9.5f, line) }
            Kind.DOT -> { line.strokeWidth = 1.6f; c.drawCircle(12f, 12f, 7.5f, line); c.drawCircle(12f, 12f, 2.6f, fill) }
        }
        c.restore()
    }
}
