package com.elmoshy.aefluid.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes
import java.util.Locale

/** One chip in the presets tab. */
class PresetItem(val name: String, val palette: Palette)

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/**
 * The shared Fluid-style chrome used by the Particles and Silk worlds: round glass buttons that fade away,
 * a status toast, a back button, and a draggable bottom sheet with a segmented control, palette chips,
 * Color Lab and pill sliders. A world only supplies its buttons, tab names and tab contents.
 * State changes are applied directly, animations are decoration only.
 */
abstract class WorldUi(protected val a: Activity) {
    var onHome: (() -> Unit)? = null

    protected abstract val tabNames: List<String>
    protected abstract var palette: Palette
    protected abstract fun buildTab(i: Int): View
    protected abstract fun createButtons(): List<Btn>
    protected abstract fun bindTouch(poke: () -> Unit)
    protected abstract fun captureTarget(): SurfaceView
    protected open fun onSheetClosed() {}
    /** Called when a slider or color is changed by hand, so a world can drop its "active preset" highlight. */
    protected open fun onTweak() {}

    private val ui = Handler(Looper.getMainLooper())
    private val tabViews = ArrayList<TextView>()
    private lateinit var bar: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var body: FrameLayout
    private lateinit var toast: TextView
    private var open = false
    private var tab = 0
    private var slot = 0
    private var lab: IntArray? = null
    private var scroller: ScrollView? = null
    private val pills = ArrayList<PillSlider>()
    private val rows = ArrayList<HorizontalScrollView>()
    private var token = 0
    private var slideId = 0
    private var toastToken = 0
    private val panelH = (a.resources.displayMetrics.heightPixels * 0.54f).toInt()

    private val hideBar = Runnable {
        if (!open) {
            val id = token
            bar.animate().alpha(0f).setDuration(450).start()
            ui.postDelayed({ if (!open && id == token) { bar.alpha = 0f; bar.visibility = View.INVISIBLE } }, 520)
        }
    }

    // ---- small helpers, shared with the worlds ----
    protected fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    protected fun argb(h: String) = Color.parseColor(h)

    protected fun shape(color: Int, r: Float, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply { setColor(color); cornerRadius = r; if (stroke > 0) setStroke(stroke, strokeColor) }

    protected fun glass(r: Float) = shape(argb("#A6101018"), r, dp(1), argb("#26FFFFFF"))

    protected fun label(t: String, size: Float = 13f, alpha: Float = 1f) = TextView(a).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    protected fun tap(v: View) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    private fun poke() {
        if (open) return
        token++
        ui.removeCallbacks(hideBar)
        bar.animate().cancel()
        bar.alpha = 1f
        bar.translationY = 0f
        bar.visibility = View.VISIBLE
        ui.postDelayed(hideBar, 5500)
    }

    protected fun flash(t: String) {
        toast.text = t
        toast.animate().cancel()
        toast.alpha = 1f
        val id = ++toastToken
        toast.animate().alpha(0f).setStartDelay(1000).setDuration(500).start()
        ui.postDelayed({ if (id == toastToken) toast.alpha = 0f }, 1700)
    }

    /** Rebuilds the open tab in place, keeping scroll positions. Does nothing while the sheet is closed. */
    protected fun refresh() { if (open) showTab(tab, true) }

    /** Round glass button with icon and caption. */
    protected inner class Btn(kind: IconView.Kind, name: String, click: () -> Unit) {
        val icon = IconView(a, kind)
        val caption = label(name, 10.5f, 0.75f)
        val circle = FrameLayout(a).apply {
            background = glass(dp(27).toFloat())
            addView(icon, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        }
        val root = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(circle, LinearLayout.LayoutParams(dp(54), dp(54)))
            addView(caption, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(6) })
            setOnClickListener { tap(it); click(); poke() }
        }
        fun active(on: Boolean) {
            circle.background = if (on) shape(Color.WHITE, dp(27).toFloat()) else glass(dp(27).toFloat())
            icon.tint = if (on) Color.BLACK else Color.WHITE
        }
    }

    protected fun studioButton() = Btn(IconView.Kind.TUNE, "Studio") { openPanel() }

    // ---- attach ----
    fun attach(root: FrameLayout) {
        bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        createButtons().forEach {
            bar.addView(it.root, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(9), 0, dp(9), 0) })
        }
        root.addView(bar, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(34) })

        toast = label("", 13f).apply {
            alpha = 0f
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = glass(dp(20).toFloat())
        }
        root.addView(toast, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(52) })

        val handle = FrameLayout(a).apply {
            addView(IconView(a, IconView.Kind.DOT).apply { alpha = 0.55f }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { tap(it); if (open) closePanel() else poke() }
        }
        root.addView(handle, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply { topMargin = dp(36); rightMargin = dp(58) })

        onHome?.let { go ->
            val homeBtn = FrameLayout(a).apply {
                addView(IconView(a, IconView.Kind.BACK).apply { alpha = 0.55f }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                setOnClickListener { tap(it); go() }
            }
            root.addView(homeBtn, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply { topMargin = dp(36); leftMargin = dp(10) })
        }

        Snapshot.attachButton(a, root, captureTarget()) { flash(it) }
        buildPanel(root)
        bindTouch { poke() }   // touching the canvas always brings the buttons back
        poke()
    }

    fun wake() = poke()

    /** Back closes the sheet first. Returns true if it consumed the press. */
    fun handleBack(): Boolean {
        if (!open) return false
        closePanel()
        return true
    }

    // ---- bottom sheet ----
    private fun buildPanel(root: FrameLayout) {
        panel = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val r = dp(28).toFloat()
            background = GradientDrawable().apply { setColor(argb("#F2090910")); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            setPadding(dp(18), 0, dp(18), dp(12))
            visibility = View.GONE
            isClickable = true
        }
        val grabber = View(a).apply { background = shape(argb("#4DFFFFFF"), dp(2).toFloat()) }
        val seg = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(argb("#1FFFFFFF"), dp(20).toFloat())
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        tabNames.forEachIndexed { i, t ->
            val tv = label(t, 13f).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { tap(it); lab = null; showTab(i) }
            }
            tabViews.add(tv); seg.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        val header = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(grabber, LinearLayout.LayoutParams(dp(42), dp(4)).apply { topMargin = dp(10); bottomMargin = dp(12) })
            addView(seg, LinearLayout.LayoutParams(MATCH, WRAP))
            setPadding(0, 0, 0, dp(6))
            var y0 = 0f
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { y0 = e.rawY; slideId++ }
                    MotionEvent.ACTION_MOVE -> panel.translationY = maxOf(0f, e.rawY - y0)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        if (panel.translationY > panelH * 0.22f) closePanel() else slide(0f, 160)
                }
                true
            }
        }
        body = FrameLayout(a)
        panel.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))
        panel.addView(body, LinearLayout.LayoutParams(MATCH, MATCH))
        root.addView(panel, FrameLayout.LayoutParams(MATCH, panelH, Gravity.BOTTOM))
    }

    /** Handler-driven slide: always ends exactly on `to`, even if frame callbacks are late. */
    private fun slide(to: Float, ms: Long, done: (() -> Unit)? = null) {
        val id = ++slideId
        val from = panel.translationY
        val t0 = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                if (id != slideId) return
                val k = ((SystemClock.uptimeMillis() - t0) / ms.toFloat()).coerceIn(0f, 1f)
                val e = 1f - (1f - k) * (1f - k) * (1f - k)
                panel.translationY = from + (to - from) * e
                if (k < 1f) ui.postDelayed(this, 16) else done?.invoke()
            }
        }
        ui.post(step)
    }

    private fun openPanel() {
        open = true
        token++
        ui.removeCallbacks(hideBar); bar.animate().cancel(); bar.visibility = View.INVISIBLE
        panel.animate().cancel()
        panel.alpha = 1f
        panel.visibility = View.VISIBLE
        panel.translationY = panelH * 0.25f
        panel.bringToFront()
        showTab(tab)
        slide(0f, 220)
        ui.postDelayed({ if (open) panel.translationY = 0f }, 450)   // guarantee the final position
    }

    private fun closePanel() {
        if (!open) return
        open = false
        onSheetClosed()
        slide(panelH.toFloat(), 200) { if (!open) panel.visibility = View.GONE }
        ui.postDelayed({ if (!open) panel.visibility = View.GONE }, 500)
        poke()
    }

    private fun showTab(i: Int, keepScroll: Boolean = false) {
        val same = keepScroll && i == tab
        val keepY = if (same) scroller?.scrollY ?: 0 else 0
        val keepX = if (same) rows.map { it.scrollX } else emptyList()
        tab = i
        tabViews.forEachIndexed { k, t ->
            val on = k == i
            t.alpha = if (on) 1f else 0.5f
            t.background = if (on) shape(argb("#33FFFFFF"), dp(17).toFloat()) else null
        }
        rows.clear()
        pills.clear()
        val sv = ScrollView(a).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(buildTab(i))
        }
        scroller = sv
        body.removeAllViews()
        body.addView(sv)
        if (keepScroll) {
            sv.post {
                sv.scrollTo(0, keepY)
                rows.forEachIndexed { k, r -> r.scrollTo(keepX.getOrElse(k) { 0 }, 0) }
            }
        } else {
            sv.alpha = 0f
            sv.animate().alpha(1f).setDuration(160).start()
        }
    }

    // ---- shared tab: palettes and Color Lab ----
    protected fun colorsTab(): View {
        val l = lab ?: intArrayOf(palette.argb(0f), palette.argb(0.34f), palette.argb(0.67f)).also { lab = it }
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(section("Palettes"))
            addView(hRow(Palettes.ALL.map { p ->
                chip(p.name, p.stops.toIntArray(), palette.name == p.name, { palette = p; lab = null; onTweak(); showTab(tab, true) })
            }))
            addView(section("Color Lab"))
            val preview = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, l.copyOf()).apply { cornerRadius = dp(7).toFloat() }
            addView(View(a).apply { background = preview }, LinearLayout.LayoutParams(MATCH, dp(14)).apply { bottomMargin = dp(12) })

            val sw = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            val swatches = arrayOfNulls<View>(3)
            for (k in 0..2) {
                val v = View(a).apply {
                    background = shape(l[k], dp(14).toFloat(), if (k == slot) dp(3) else 0, Color.WHITE)
                    setOnClickListener { tap(it); slot = k; showTab(tab, true) }
                }
                swatches[k] = v
                sw.addView(v, LinearLayout.LayoutParams(dp(72), dp(44)).apply { rightMargin = dp(12) })
            }
            addView(sw)

            val hsv = FloatArray(3)
            Color.colorToHSV(l[slot], hsv)
            fun rainbow() = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f % 360f, 1f, 1f)) }
            fun satColors() = intArrayOf(Color.HSVToColor(floatArrayOf(hsv[0], 0f, 1f)), Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)))
            fun valColors() = intArrayOf(Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 0.2f)), Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f)))
            fun upd() {
                l[slot] = Color.HSVToColor(hsv)
                (swatches[slot]?.background as? GradientDrawable)?.setColor(l[slot])
                preview.colors = l.copyOf()
                pills.forEach { it.invalidate() }
                palette = Palette("Custom", l.toList())
                onTweak()
            }
            addView(slider("Hue", 0f, 359f, hsv[0], { rainbow() }, { it.toInt().toString() }) { hsv[0] = it; upd() })
            addView(slider("Saturation", 0f, 1f, hsv[1], { satColors() }) { hsv[1] = it; upd() })
            addView(slider("Brightness", 0.2f, 1f, hsv[2], { valColors() }) { hsv[2] = it; upd() })
            addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
        }
    }

    // ---- shared tab: presets ----
    protected fun presetsTab(
        builtIn: List<PresetItem>, custom: List<PresetItem>, active: String?,
        onApply: (PresetItem) -> Unit, onDelete: (PresetItem) -> Unit, onSave: (String) -> Unit
    ): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Presets"))
        addView(hRow(builtIn.map { p -> chip(p.name, p.palette.stops.toIntArray(), active == p.name, { onApply(p) }) }))
        addView(section("My presets"))
        if (custom.isEmpty()) {
            addView(label("Nothing saved yet. Shape a look then save it below", 12f, 0.45f))
        } else {
            addView(hRow(custom.map { p -> chip(p.name, p.palette.stops.toIntArray(), active == p.name, { onApply(p) }, { onDelete(p) }) }))
            addView(label("Long press a saved preset to delete it", 11f, 0.35f).apply { setPadding(0, dp(8), 0, 0) })
        }
        addView(primary("Save current look") { askName(builtIn, custom, onSave) },
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18); bottomMargin = dp(10) })
    }

    private fun askName(builtIn: List<PresetItem>, custom: List<PresetItem>, onSave: (String) -> Unit) {
        val input = EditText(a).apply { hint = "Preset name"; setSingleLine() }
        AlertDialog.Builder(a).setTitle("Save preset").setView(input)
            .setPositiveButton("Save") { _, _ ->
                val base = input.text.toString().trim().ifEmpty { "My preset ${custom.size + 1}" }
                var n = base
                var k = 2
                while ((builtIn + custom).any { it.name.equals(n, ignoreCase = true) }) { n = "$base ($k)"; k++ }
                onSave(n)
            }.setNegativeButton("Cancel", null).show()
    }

    // ---- building blocks for the worlds ----
    protected fun section(t: String) = label(t.uppercase(), 11f, 0.5f).apply {
        letterSpacing = 0.12f
        setPadding(dp(2), dp(16), 0, dp(8))
    }

    protected fun hRow(items: List<View>): View = HorizontalScrollView(a).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        rows.add(this)
        addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; items.forEach { addView(it) } })
    }

    protected fun hint(t: String) = label(t, 11f, 0.4f).apply { setPadding(dp(2), dp(6), 0, 0) }

    protected fun choiceChip(name: String, selected: Boolean, click: () -> Unit): View = label(name, 12f, if (selected) 1f else 0.65f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(11), dp(18), dp(11))
        background = shape(argb(if (selected) "#40FFFFFF" else "#18FFFFFF"), dp(18).toFloat(), if (selected) dp(1) else 0, Color.WHITE)
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(8) }
        setOnClickListener { tap(it); click() }
    }

    protected fun primary(t: String, click: () -> Unit) = label(t, 14f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(13), dp(18), dp(13))
        val c = palette.stops
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c.first(), c.last())).apply {
            cornerRadius = dp(22).toFloat(); alpha = 200
        }
        setOnClickListener { tap(it); click() }
    }

    protected fun chip(name: String, colors: IntArray, selected: Boolean, click: () -> Unit, long: (() -> Unit)? = null): View =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(8))
            background = shape(argb(if (selected) "#26FFFFFF" else "#12FFFFFF"), dp(16).toFloat(), if (selected) dp(2) else 0, Color.WHITE)
            addView(View(a).apply {
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply { cornerRadius = dp(11).toFloat() }
            }, LinearLayout.LayoutParams(dp(108), dp(58)))
            addView(label(name, 12f, if (selected) 1f else 0.8f).apply { setPadding(dp(3), dp(6), 0, 0) })
            setOnClickListener { tap(it); click() }
            long?.let { f -> setOnLongClickListener { f(); true } }
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(10) }
        }

    /** Pill slider with a live value readout. Plain sliders fill with the palette; `colors` makes a full-track gradient. */
    protected fun slider(
        title: String, min: Float, max: Float, value: Float, colors: (() -> IntArray)? = null,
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
        val pill = PillSlider(a).apply {
            fullTrack = colors != null
            this.colors = colors ?: { palette.stops.toIntArray() }
            progress = (value - min) / (max - min)
            onChange = { p ->
                val v = min + (max - min) * p
                readout.text = fmt(v)
                onTweak()
                change(v)
            }
        }
        pills.add(pill)
        addView(pill, LinearLayout.LayoutParams(MATCH, WRAP))
    }
}
