package com.elmoshy.aefluid.ui

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Start menu: three worlds as big gradient cards. onPick gets 0 Fluid, 1 Particles, 2 Silk. */
class HomeView(ctx: Context, private val onPick: (Int) -> Unit) : FrameLayout(ctx) {
    private val d = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private fun text(t: String, size: Float, alpha: Float = 1f, bold: Boolean = false) = TextView(context).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
    }

    private fun dim(c: Int, f: Float) = Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    init {
        setBackgroundColor(Color.BLACK)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(64), dp(22), dp(36))
        }
        val title = text("ÆFluid", 40f, 1f, true).apply { letterSpacing = 0.02f }
        title.addOnLayoutChangeListener { v, l, _, r, _, _, _, _, _ ->
            (v as TextView).paint.shader = LinearGradient(0f, 0f, (r - l).toFloat(), 0f,
                intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#7C4DFF"), Color.parseColor("#FF4081")), null, Shader.TileMode.CLAMP)
            v.invalidate()
        }
        col.addView(title)
        col.addView(text("Three worlds of touch art", 14f, 0.6f).apply { setPadding(dp(2), dp(4), 0, dp(26)) })

        col.addView(card(IconView.Kind.WAVE, "Fluid", "Paint with living color that flows, swirls and pulls",
            intArrayOf(Color.parseColor("#00B8D4"), Color.parseColor("#2962FF"), Color.parseColor("#7C4DFF")), true, 0))
        col.addView(card(IconView.Kind.DOTS, "Particles", "Waves, fountains and gravity that follow your fingers",
            intArrayOf(Color.parseColor("#FF6D00"), Color.parseColor("#FF1744"), Color.parseColor("#D500F9")), true, 1))
        col.addView(card(IconView.Kind.SILK, "Silk", "Mirrored ribbons of light that flow like silk",
            intArrayOf(Color.parseColor("#E040FB"), Color.parseColor("#B388FF"), Color.parseColor("#FF80AB")), true, 2))
        col.addView(text("Offline. No ads. No tracking.", 12f, 0.35f).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) },
            LinearLayout.LayoutParams(MATCH, WRAP))

        addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(col) }, LayoutParams(MATCH, MATCH))
    }

    private fun card(icon: IconView.Kind, name: String, tagline: String, colors: IntArray, enabled: Boolean, index: Int): View =
        FrameLayout(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, IntArray(colors.size) { dim(colors[it], 0.62f) }).apply {
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            alpha = if (enabled) 1f else 0.55f
            addView(FrameLayout(context).apply {
                background = GradientDrawable().apply { setColor(Color.parseColor("#33FFFFFF")); cornerRadius = dp(20).toFloat() }
                addView(IconView(context, icon), LayoutParams(dp(26), dp(26), Gravity.CENTER))
            }, LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END).apply { topMargin = dp(18); rightMargin = dp(18) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(name, 26f, 1f, true))
                addView(text(tagline, 13f, 0.82f).apply { setPadding(0, dp(4), dp(40), 0) })
            }, LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { leftMargin = dp(22); bottomMargin = dp(20) })
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onPick(index) }
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(158)).apply { bottomMargin = dp(16) }
        }
}
