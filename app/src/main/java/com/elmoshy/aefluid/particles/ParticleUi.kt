package com.elmoshy.aefluid.particles

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.elmoshy.aefluid.engine.Palettes
import com.elmoshy.aefluid.ui.IconView
import com.elmoshy.aefluid.ui.PillSlider
import java.util.Locale

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Compact glass UI for the Particles world (Triple-A style: 5 modes x 3 effects + symmetry). */
class ParticleUi(private val a: Activity, private val s: ParticleSettings, private val view: ParticleView) {
    var onHome: (() -> Unit)? = null

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var dock: LinearLayout
    private lateinit var back: View
    private lateinit var sheet: LinearLayout
    private lateinit var sheetBody: FrameLayout
    private var sheetOpen = false

    private val modes = listOf("Wave", "Particle", "Gravity", "Linear", "Lightning")
    private val effects = listOf(
        listOf("Ribbon", "Spiral", "Aurora"),
        listOf("Fountain", "Fireworks", "Galaxy"),
        listOf("Orbit", "Swarm", "Repel"),
        listOf("Grid", "Rays", "Tunnel"),
        listOf("Arcs", "Tesla", "Storm")
    )
    private val symmetries = listOf("Off", "Mirror", "4-Way", "Kaleido")

    private val hide = Runnable {
        if (!sheetOpen) { dock.visibility = View.INVISIBLE; back.visibility = View.INVISIBLE }
    }

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun argb(h: String) = Color.parseColor(h)
    private fun shape(color: Int, r: Float, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply { setColor(color); cornerRadius = r; if (stroke > 0) setStroke(stroke, strokeColor) }
    private fun glass(r: Float) = shape(argb("#A6101018"), r, dp(1), argb("#26FFFFFF"))
    private fun tap(v: View) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    private fun label(t: String, size: Float = 13f, alpha: Float = 1f) = TextView(a).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun wake() {
        ui.removeCallbacks(hide)
        dock.visibility = View.VISIBLE
        back.visibility = View.VISIBLE
        if (!sheetOpen) ui.postDelayed(hide, 6000)
    }

    fun handleBack(): Boolean {
        if (!sheetOpen) return false
        closeSheet()
        return true
    }

    fun attach(root: FrameLayout) {
        view.onUserTouch = { wake() }

        back = FrameLayout(a).apply {
            background = glass(dp(22).toFloat())
            addView(IconView(a, IconView.Kind.BACK).apply { alpha = 0.8f }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { tap(it); onHome?.invoke() }
        }
        root.addView(back, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.START).apply { topMargin = dp(40); leftMargin = dp(14) })

        val handle = FrameLayout(a).apply {
            addView(IconView(a, IconView.Kind.DOT).apply { alpha = 0.55f }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { tap(it); wake() }
        }
        root.addView(handle, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply { topMargin = dp(36); rightMargin = dp(10) })

        dock = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(dp(26).toFloat())
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(dock, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(28); leftMargin = dp(12); rightMargin = dp(12) })

        buildSheet(root)
        rebuildDock()
        wake()
    }

    // ---- dock ----
    private fun row(items: List<View>) = HorizontalScrollView(a).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            items.forEach { addView(it, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(4), 0, dp(4), 0) }) }
        })
    }

    private fun chip(t: String, selected: Boolean, click: () -> Unit) = label(t, 13f, if (selected) 1f else 0.8f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = if (selected) shape(argb("#33FFFFFF"), dp(18).toFloat(), dp(2), Color.WHITE) else shape(argb("#14FFFFFF"), dp(18).toFloat())
        setOnClickListener { tap(it); click() }
    }

    private fun rebuildDock() {
        dock.removeAllViews()
        dock.addView(row(modes.mapIndexed { i, n -> chip(n, s.mode == i) { s.mode = i; s.effect = 0; rebuildDock(); wake() } }),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL })
        dock.addView(row(effects[s.mode].mapIndexed { i, n -> chip(n, s.effect == i) { s.effect = i; rebuildDock(); wake() } }),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
        dock.addView(row(listOf(chip("Tune", false) { openSheet() }, chip("Clear", false) { view.clear(); wake() })),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
    }

    // ---- tune sheet ----
    private fun buildSheet(root: FrameLayout) {
        sheet = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val r = dp(28).toFloat()
            background = GradientDrawable().apply { setColor(argb("#F2090910")); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            setPadding(dp(18), dp(14), dp(18), dp(12))
            visibility = View.GONE
            isClickable = true
        }
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("Tune", 17f), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(chip("Done", false) { closeSheet() })
        }
        sheetBody = FrameLayout(a)
        sheet.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        sheet.addView(sheetBody, LinearLayout.LayoutParams(MATCH, MATCH))
        root.addView(sheet, FrameLayout.LayoutParams(MATCH, (a.resources.displayMetrics.heightPixels * 0.56f).toInt(), Gravity.BOTTOM))
    }

    private fun openSheet() {
        sheetOpen = true
        ui.removeCallbacks(hide)
        dock.visibility = View.INVISIBLE
        sheet.visibility = View.VISIBLE
        sheet.bringToFront()
        refreshSheet()
    }

    private fun closeSheet() {
        sheetOpen = false
        sheet.visibility = View.GONE
        wake()
    }

    private fun refreshSheet() {
        val y = (sheetBody.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        sheetBody.removeAllViews()
        val sv = ScrollView(a).apply {
            isVerticalScrollBarEnabled = false
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                addView(section("Symmetry"))
                addView(row(symmetries.mapIndexed { i, n -> chip(n, s.symmetry == i) { s.symmetry = i; refreshSheet() } }))
                addView(section("Palette"))
                addView(HorizontalScrollView(a).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(LinearLayout(a).apply {
                        orientation = LinearLayout.HORIZONTAL
                        Palettes.ALL.forEach { p ->
                            addView(LinearLayout(a).apply {
                                orientation = LinearLayout.VERTICAL
                                setPadding(dp(6), dp(6), dp(6), dp(8))
                                val on = s.palette.name == p.name
                                background = shape(argb(if (on) "#26FFFFFF" else "#12FFFFFF"), dp(16).toFloat(), if (on) dp(2) else 0, Color.WHITE)
                                addView(View(a).apply {
                                    background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, p.stops.toIntArray()).apply { cornerRadius = dp(11).toFloat() }
                                }, LinearLayout.LayoutParams(dp(96), dp(50)))
                                addView(label(p.name, 12f, if (on) 1f else 0.8f).apply { setPadding(dp(3), dp(6), 0, 0) })
                                setOnClickListener { tap(it); s.palette = p; refreshSheet() }
                                layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(10) }
                            })
                        }
                    })
                })
                addView(section("Look"))
                addView(slider("Particles", 1000f, 15000f, s.count.toFloat(), { it.toInt().toString() }) { s.count = it.toInt() })
                addView(slider("Size", 0.4f, 3f, s.size) { s.size = it })
                addView(slider("Trail", 0f, 0.98f, s.trail) { s.trail = it })
                addView(slider("Glow", 0.8f, 3f, s.glow) { s.glow = it })
                addView(section("Motion"))
                addView(slider("Speed", 0.3f, 2.5f, s.speed) { s.speed = it })
                addView(slider("Power", 0.3f, 2.5f, s.power) { s.power = it })
                addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
            })
        }
        sheetBody.addView(sv)
        sv.post { sv.scrollTo(0, y) }
    }

    private fun section(t: String) = label(t.uppercase(), 11f, 0.5f).apply {
        letterSpacing = 0.12f
        setPadding(dp(2), dp(16), 0, dp(8))
    }

    private fun slider(
        title: String, min: Float, max: Float, value: Float,
        fmt: (Float) -> String = { String.format(Locale.US, "%.2f", it) }, change: (Float) -> Unit
    ): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(4), 0, 0)
        val readout = label(fmt(value), 12f, 0.6f)
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(4), dp(2), 0)
            addView(label(title, 13f, 0.9f), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(readout)
        })
        addView(PillSlider(a).apply {
            colors = { s.palette.stops.toIntArray() }
            progress = (value - min) / (max - min)
            onChange = { p ->
                val v = min + (max - min) * p
                readout.text = fmt(v)
                change(v)
            }
        }, LinearLayout.LayoutParams(MATCH, WRAP))
    }
}
