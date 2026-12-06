package com.elmoshy.aefluid.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.elmoshy.aefluid.R

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Wallpaper options: which world, battery saver, touch. Also the button that sets the live wallpaper. */
class WallpaperSettingsActivity : Activity() {
    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("wallpaper", MODE_PRIVATE)
        render()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun argb(h: String) = Color.parseColor(h)

    private fun shape(color: Int, r: Float, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply { setColor(color); cornerRadius = r; if (stroke > 0) setStroke(stroke, strokeColor) }

    private fun label(t: String, size: Float = 14f, alpha: Float = 1f, serif: Boolean = false) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = if (serif) resources.getFont(R.font.abril_fatface) else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun section(t: String) = label(t.uppercase(), 11f, 0.5f).apply {
        letterSpacing = 0.12f
        setPadding(dp(2), dp(22), 0, dp(8))
    }

    private fun chips(options: List<String>, selected: Int, pick: (Int) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        options.forEachIndexed { i, name ->
            val on = i == selected
            addView(label(name, 13f, if (on) 1f else 0.65f).apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(12), dp(20), dp(12))
                background = shape(argb(if (on) "#40FFFFFF" else "#18FFFFFF"), dp(18).toFloat(), if (on) dp(1) else 0, Color.WHITE)
                setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); pick(i) }
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(8) })
        }
    }

    private fun render() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(40), dp(22), dp(32))
        }
        col.addView(label("Live wallpaper", 30f, 1f, true))
        col.addView(label("Your wallpaper uses the look you last set inside the app.", 13f, 0.6f).apply { setPadding(0, dp(6), 0, 0) })

        col.addView(section("World"))
        col.addView(chips(listOf("Fluid", "Particles"), prefs.getInt("world", 0)) { prefs.edit().putInt("world", it).apply(); render() })

        col.addView(section("Battery saver"))
        col.addView(chips(listOf("On, 30 fps", "Off, 60 fps"), if (prefs.getBoolean("saver", true)) 0 else 1) {
            prefs.edit().putBoolean("saver", it == 0).apply(); render()
        })

        col.addView(section("Touch"))
        col.addView(chips(listOf("React to touch", "Ignore touch"), if (prefs.getBoolean("touch", true)) 0 else 1) {
            prefs.edit().putBoolean("touch", it == 0).apply(); render()
        })

        col.addView(label("Set as live wallpaper", 15f).apply {
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(15), dp(18), dp(15))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(argb("#00B8D4"), argb("#7C4DFF"), argb("#FF4081"))).apply {
                cornerRadius = dp(24).toFloat(); alpha = 215
            }
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); setWallpaper() }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(34) })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isVerticalScrollBarEnabled = false
            addView(col)
        })
    }

    private fun setWallpaper() {
        val component = ComponentName(this, AEFluidWallpaperService::class.java)
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (_: Exception) { }
        }
    }
}
