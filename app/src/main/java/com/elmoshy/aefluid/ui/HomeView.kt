package com.elmoshy.aefluid.ui

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.elmoshy.aefluid.R

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Start menu: the title in the middle and three frosted glass cards. onPick gets 0 Fluid, 1 Particles, 2 Silk. */
class HomeView(
    ctx: Context, private val onPick: (Int) -> Unit, private val onWallpaper: () -> Unit
) : FrameLayout(ctx) {
    private val d = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val display: Typeface = context.resources.getFont(R.font.abril_fatface)

    private fun text(t: String, size: Float, alpha: Float = 1f, serif: Boolean = false) = TextView(context).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = if (serif) this@HomeView.display else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun glassBg(r: Float) = LayerDrawable(arrayOf(
        GradientDrawable().apply {
            setColor(Color.parseColor("#A6101018")); cornerRadius = r
            setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
        },
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#1FFFFFFF"), Color.parseColor("#00FFFFFF"))).apply { cornerRadius = r }
    ))

    /** A very soft light behind the glass so the frosted look has something to frost. */
    private fun glow(color: Int, sizeDp: Int) = View(context).apply {
        background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dp(sizeDp) / 2f
            colors = intArrayOf(color, Color.TRANSPARENT)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        addView(glow(Color.parseColor("#267C4DFF"), 560), LayoutParams(dp(560), dp(560), Gravity.TOP or Gravity.START).apply { topMargin = -dp(230); leftMargin = -dp(210) })
        addView(glow(Color.parseColor("#2100B8D4"), 560), LayoutParams(dp(560), dp(560), Gravity.BOTTOM or Gravity.END).apply { bottomMargin = -dp(230); rightMargin = -dp(210) })

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(56), dp(22), dp(32))
        }
        val title = text("\u00C6Fluid", 58f, 1f, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.02f
            setShadowLayer(dp(26).toFloat(), 0f, 0f, Color.parseColor("#667C4DFF"))
        }
        title.addOnLayoutChangeListener { v, l, _, r, _, _, _, _, _ ->
            (v as TextView).paint.shader = LinearGradient(0f, 0f, (r - l).toFloat(), 0f,
                intArrayOf(Color.parseColor("#7FF3FF"), Color.parseColor("#B79CFF"), Color.parseColor("#FF8FB8")), null, Shader.TileMode.CLAMP)
            v.invalidate()
        }
        col.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(text("Three worlds of touch art", 14f, 0.6f).apply { gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(30)) },
            LinearLayout.LayoutParams(MATCH, WRAP))

        col.addView(card(IconView.Kind.WAVE, "Fluid", "Paint with living color that flows, swirls and pulls", 0))
        col.addView(card(IconView.Kind.DOTS, "Particles", "Waves, fountains and gravity that follow your fingers", 1))
        col.addView(card(IconView.Kind.SILK, "Silk", "Mirrored threads of light that spin and weave webs", 2))

        col.addView(text("Live wallpaper", 14f).apply {
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(12), dp(26), dp(12))
            background = glassBg(dp(24).toFloat())
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onWallpaper() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(6); gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(text("Offline. No ads. No tracking.", 12f, 0.35f).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) },
            LinearLayout.LayoutParams(MATCH, WRAP))

        addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        }, LayoutParams(MATCH, MATCH))
    }

    private fun card(icon: IconView.Kind, name: String, tagline: String, index: Int): View =
        FrameLayout(context).apply {
            background = glassBg(dp(28).toFloat())
            addView(FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#1FFFFFFF"))
                    setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
                }
                addView(IconView(context, icon), LayoutParams(dp(24), dp(24), Gravity.CENTER))
            }, LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END).apply { topMargin = dp(18); rightMargin = dp(18) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(name, 28f, 1f, true))
                addView(text(tagline, 13f, 0.7f).apply { setPadding(0, dp(4), dp(40), 0) })
            }, LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { leftMargin = dp(22); bottomMargin = dp(20) })
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onPick(index) }
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(150)).apply { bottomMargin = dp(16) }
        }
}
