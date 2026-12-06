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
    enum class Kind { PAUSE, PLAY, CLEAR, DICE, TUNE, DOT, CHEVRON, BACK, WAVE, DOTS, SILK, CAMERA }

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
            Kind.BACK -> { line.strokeWidth = 2.4f; c.drawLine(14.5f, 6.5f, 9f, 12f, line); c.drawLine(9f, 12f, 14.5f, 17.5f, line) }
            Kind.WAVE -> {
                line.strokeWidth = 2.1f
                c.drawPath(Path().apply { moveTo(3f, 12f); cubicTo(6.5f, 3.5f, 10f, 3.5f, 12f, 12f); cubicTo(14f, 20.5f, 17.5f, 20.5f, 21f, 12f) }, line)
            }
            Kind.DOTS -> {
                for (d in listOf(floatArrayOf(7f, 8f, 2.2f), floatArrayOf(16f, 6.5f, 1.7f), floatArrayOf(12.5f, 13f, 2.8f),
                    floatArrayOf(18f, 17.5f, 2f), floatArrayOf(6f, 17f, 1.6f))) c.drawCircle(d[0], d[1], d[2], fill)
            }
            Kind.SILK -> {
                line.strokeWidth = 1.9f
                c.drawPath(Path().apply { moveTo(4f, 20f); cubicTo(3f, 8f, 20f, 16f, 20f, 4f) }, line)
                c.drawPath(Path().apply { moveTo(9f, 21f); cubicTo(10f, 12f, 19f, 13f, 20f, 9f) }, line)
                c.drawPath(Path().apply { moveTo(3f, 12f); cubicTo(6f, 10f, 8f, 6f, 9f, 3f) }, line)
            }
            Kind.CAMERA -> {
                line.strokeWidth = 1.9f
                c.drawRoundRect(RectF(3.5f, 7f, 20.5f, 19.5f), 3f, 3f, line)
                c.drawLine(8.5f, 7f, 9.8f, 4.8f, line); c.drawLine(9.8f, 4.8f, 14.2f, 4.8f, line); c.drawLine(14.2f, 4.8f, 15.5f, 7f, line)
                c.drawCircle(12f, 13.2f, 3.4f, line)
            }
            Kind.DOT -> { line.strokeWidth = 1.6f; c.drawCircle(12f, 12f, 7.5f, line); c.drawCircle(12f, 12f, 2.6f, fill) }
        }
        c.restore()
    }
}
