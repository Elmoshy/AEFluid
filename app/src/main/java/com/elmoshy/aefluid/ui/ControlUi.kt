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
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.elmoshy.aefluid.engine.FluidSettings
import com.elmoshy.aefluid.engine.FluidView
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes
import com.elmoshy.aefluid.engine.Preset
import com.elmoshy.aefluid.engine.Presets
import com.elmoshy.aefluid.storage.Store
import java.util.Locale
import kotlin.random.Random

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/**
 * Glass UI: round icon buttons that fade away, a status toast, and a draggable bottom sheet
 * with a segmented control (Presets / Colors / Physics). Everything adapts to the active palette.
 */
class ControlUi(
    private val a: Activity, private val s: FluidSettings,
    private val store: Store, private val fluid: FluidView
) {
    private val ui = Handler(Looper.getMainLooper())
    private val custom = store.loadCustom()
    private val tabs = ArrayList<TextView>()
    private lateinit var bar: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var body: FrameLayout
    private lateinit var toast: TextView
    private lateinit var freeze: Btn
    private var open = false
    private var tab = 0
    private var slot = 0
    private var lab: IntArray? = null
    private var activeName: String? = null
    private var scroller: ScrollView? = null
    private val pills = ArrayList<PillSlider>()

    /** Set by the host: shows a small back button that returns to the start menu. */
    var onHome: (() -> Unit)? = null
    private var token = 0
    private var slideId = 0
    private var toastToken = 0
    private val rows = ArrayList<HorizontalScrollView>()
    private val panelH = (a.resources.displayMetrics.heightPixels * 0.54f).toInt()

    // State changes are applied directly and animations are only decoration, so the UI can never get stuck
    // in a half-animated state (this is what made the Studio sheet "not open" on some phones).
    private val hideBar = Runnable {
        if (!open) {
            val id = token
            bar.animate().alpha(0f).setDuration(450).start()
            ui.postDelayed({ if (!open && id == token) { bar.alpha = 0f; bar.visibility = View.INVISIBLE } }, 520)
        }
    }

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun argb(h: String) = Color.parseColor(h)

    private fun shape(color: Int, r: Float, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply { setColor(color); cornerRadius = r; if (stroke > 0) setStroke(stroke, strokeColor) }

    private fun glass(r: Float) = shape(argb("#A6101018"), r, dp(1), argb("#26FFFFFF"))

    private fun label(t: String, size: Float = 13f, alpha: Float = 1f) = TextView(a).apply {
        text = t; setTextColor(Color.WHITE); textSize = size; this.alpha = alpha
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun tap(v: View) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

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

    private fun flash(t: String) {
        toast.text = t
        toast.animate().cancel()
        toast.alpha = 1f
        val id = ++toastToken
        toast.animate().alpha(0f).setStartDelay(1000).setDuration(500).start()
        ui.postDelayed({ if (id == toastToken) toast.alpha = 0f }, 1700)
    }

    /** Round glass button with icon and caption. */
    private inner class Btn(kind: IconView.Kind, name: String, click: () -> Unit) {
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

    fun attach(root: FrameLayout) {
        freeze = Btn(IconView.Kind.PAUSE, "Freeze") {
            s.paused = !s.paused
            freeze.icon.kind = if (s.paused) IconView.Kind.PLAY else IconView.Kind.PAUSE
            freeze.caption.text = if (s.paused) "Resume" else "Freeze"
            freeze.active(s.paused)
            freeze.icon.invalidate()
            flash(if (s.paused) "Frozen" else "Flowing")
        }
        val clear = Btn(IconView.Kind.CLEAR, "Clear") { fluid.clear(); flash("Cleared") }
        val random = Btn(IconView.Kind.DICE, "Random") { randomize() }
        val more = Btn(IconView.Kind.TUNE, "Studio") { openPanel() }

        bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(freeze, clear, random, more).forEach {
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

        Snapshot.attachButton(a, root, fluid) { flash(it) }
        buildPanel(root)
        fluid.onUserTouch = { poke() }   // touching the canvas always brings the buttons back
        poke()
    }

    /** Brings the button bar back (called on resume and on touch). */
    fun wake() = poke()

    /** Back button closes the sheet first. Returns true if it consumed the press. */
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
        listOf("Presets", "Colors", "Physics", "Tools").forEachIndexed { i, t ->
            val tv = label(t, 13f).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { tap(it); if (i == 1) lab = null; showTab(i) }
            }
            tabs.add(tv); seg.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))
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
        store.saveLast(s.toPreset("last"))
        store.saveMisc(s)
        slide(panelH.toFloat(), 200) { if (!open) panel.visibility = View.GONE }
        ui.postDelayed({ if (!open) panel.visibility = View.GONE }, 500)
        poke()
    }

    /** keepScroll = rebuild in place (same tab, same scroll offsets, no fade) so taps never make the sheet jump. */
    private fun showTab(i: Int, keepScroll: Boolean = false) {
        val keepY = if (keepScroll && i == tab) scroller?.scrollY ?: 0 else 0
        val keepX = if (keepScroll && i == tab) rows.map { it.scrollX } else emptyList()
        tab = i
        tabs.forEachIndexed { k, t ->
            val on = k == i
            t.alpha = if (on) 1f else 0.5f
            t.background = if (on) shape(argb("#33FFFFFF"), dp(17).toFloat()) else null
        }
        rows.clear()
        pills.clear()
        val sv = ScrollView(a).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(when (i) { 0 -> presetsTab(); 1 -> colorsTab(); 2 -> physicsTab(); else -> toolsTab() })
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

    // ---- tabs ----
    private fun presetsTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Presets"))
        addView(hRow(Presets.BUILT_IN.map { p ->
            chip(p.name, p.palette.stops.toIntArray(), activeName == p.name, { applyPreset(p) })
        }))
        addView(section("My presets"))
        if (custom.isEmpty()) {
            addView(label("Nothing saved yet. Shape a look in Colors or Physics then save it", 12f, 0.45f))
        } else {
            addView(hRow(custom.map { p ->
                chip(p.name, p.palette.stops.toIntArray(), activeName == p.name, { applyPreset(p) },
                    { custom.remove(p); store.saveCustom(custom); showTab(0, true); flash("Deleted ${p.name}") })
            }))
            addView(label("Long press a saved preset to delete it", 11f, 0.35f).apply { setPadding(0, dp(8), 0, 0) })
        }
        addView(primary("Save current look") { savePresetDialog() }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18); bottomMargin = dp(10) })
    }

    private fun colorsTab(): View {
        val l = lab ?: intArrayOf(s.palette.argb(0f), s.palette.argb(0.34f), s.palette.argb(0.67f)).also { lab = it }
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(section("Palettes"))
            addView(hRow(Palettes.ALL.map { p ->
                chip(p.name, p.stops.toIntArray(), s.palette.name == p.name, { s.palette = p; lab = null; activeName = null; showTab(1, true) })
            }))
            addView(section("Color Lab"))
            val preview = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, l.copyOf()).apply { cornerRadius = dp(7).toFloat() }
            addView(View(a).apply { background = preview }, LinearLayout.LayoutParams(MATCH, dp(14)).apply { bottomMargin = dp(12) })

            val sw = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            val swatches = arrayOfNulls<View>(3)
            for (k in 0..2) {
                val v = View(a).apply {
                    background = shape(l[k], dp(14).toFloat(), if (k == slot) dp(3) else 0, Color.WHITE)
                    setOnClickListener { tap(it); slot = k; showTab(1, true) }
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
                s.palette = Palette("Custom", l.toList())
            }
            addView(slider("Hue", 0f, 359f, hsv[0], { rainbow() }, { it.toInt().toString() }) { hsv[0] = it; upd() })
            addView(slider("Saturation", 0f, 1f, hsv[1], { satColors() }) { hsv[1] = it; upd() })
            addView(slider("Brightness", 0.2f, 1f, hsv[2], { valColors() }) { hsv[2] = it; upd() })
            addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
        }
    }

    private fun physicsTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Motion"))
        addView(slider("Velocity damping", 0f, 2f, s.viscosity) { s.viscosity = it })
        addView(slider("Vorticity", 0f, 80f, s.curl, null, { it.toInt().toString() }) { s.curl = it })
        addView(slider("Flow force", 1000f, 12000f, s.force, null, { it.toInt().toString() }) { s.force = it })
        addView(slider("Auto flow", 0f, 1.5f, s.auto) { s.auto = it })
        addView(section("Symmetry"))
        addView(hRow(listOf(
            choiceChip("Off", s.symmetry == 0) { s.symmetry = 0; showTab(2, true) },
            choiceChip("Mirror", s.symmetry == 1) { s.symmetry = 1; showTab(2, true) },
            choiceChip("Four-way", s.symmetry == 2) { s.symmetry = 2; showTab(2, true) }
        )))
        addView(label("Touch strokes are reflected across the selected axes", 11f, 0.4f).apply { setPadding(dp(2), dp(6), 0, 0) })
        addView(section("Look"))
        addView(slider("Color fade", 0.1f, 4f, s.dyeFade) { s.dyeFade = it })
        addView(slider("Brush size", 0.05f, 1f, s.splatSize) { s.splatSize = it })
        addView(slider("Glow", 0.8f, 3f, s.glow) { s.glow = it })
        addView(primary("Reset to defaults") {
            s.load(Presets.DEFAULT); lab = null; activeName = null
            store.saveLast(s.toPreset("last"))
            flash("Defaults restored"); showTab(2, true)
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18) })
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    private fun toolHint() = when (s.tool) {
        0 -> "Drag to paint flow"
        1 -> "Hold to pull everything into a spiral"
        2 -> "Hold to push the color away"
        3 -> "Hold to spin the color clockwise"
        else -> "Hold to spin the color counterclockwise"
    }

    private fun toolsTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Touch tool"))
        addView(hRow(listOf("Flow", "Black Hole", "Repel", "Vortex CW", "Vortex CCW").mapIndexed { i, n ->
            choiceChip(n, s.tool == i) { s.tool = i; flash(n); showTab(3, true) }
        }))
        addView(label(toolHint(), 11f, 0.45f).apply { setPadding(dp(2), dp(6), 0, 0) })
        addView(slider("Tool strength", 0.2f, 3f, s.toolPower) { s.toolPower = it })
        addView(slider("Tool reach", 0.4f, 3f, s.toolReach) { s.toolReach = it })
        addView(section("Tilt"))
        addView(slider("Tilt gravity", 0f, 1.5f, s.tilt) { s.tilt = it })
        addView(label("Tilt the phone and the color flows downhill. Zero turns it off", 11f, 0.4f).apply { setPadding(dp(2), dp(6), 0, 0) })
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    // ---- building blocks ----
    private fun section(t: String) = label(t.uppercase(), 11f, 0.5f).apply {
        letterSpacing = 0.12f
        setPadding(dp(2), dp(16), 0, dp(8))
    }

    private fun hRow(items: List<View>): View = HorizontalScrollView(a).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        rows.add(this)
        addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; items.forEach { addView(it) } })
    }

    private fun choiceChip(name: String, selected: Boolean, click: () -> Unit): View = label(name, 12f, if (selected) 1f else 0.65f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(11), dp(18), dp(11))
        background = shape(argb(if (selected) "#40FFFFFF" else "#18FFFFFF"), dp(18).toFloat(), if (selected) dp(1) else 0, Color.WHITE)
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(8) }
        setOnClickListener { tap(it); click() }
    }

    private fun primary(t: String, click: () -> Unit) = label(t, 14f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(13), dp(18), dp(13))
        val c = s.palette.stops
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c.first(), c.last())).apply {
            cornerRadius = dp(22).toFloat(); alpha = 200
        }
        setOnClickListener { tap(it); click() }
    }

    private fun chip(name: String, colors: IntArray, selected: Boolean, click: () -> Unit, long: (() -> Unit)? = null): View =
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
    private fun slider(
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
            this.colors = colors ?: { s.palette.stops.toIntArray() }
            progress = (value - min) / (max - min)
            onChange = { p ->
                val v = min + (max - min) * p
                readout.text = fmt(v)
                activeName = null
                change(v)
            }
        }
        pills.add(pill)
        addView(pill, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    // ---- actions ----
    private fun applyPreset(p: Preset) {
        s.load(p); lab = null; activeName = p.name
        store.saveLast(s.toPreset("last"))
        flash(p.name)
        showTab(tab, true)
    }

    private fun savePresetDialog() {
        val input = EditText(a).apply { hint = "Preset name"; setSingleLine() }
        AlertDialog.Builder(a).setTitle("Save preset").setView(input)
            .setPositiveButton("Save") { _, _ ->
                val requested = input.text.toString().trim().ifEmpty { "My preset ${custom.size + 1}" }
                val base = requested
                var n = base
                var suffix = 2
                while (custom.any { it.name.equals(n, ignoreCase = true) }) {
                    n = "$base ($suffix)"
                    suffix++
                }
                custom.add(s.toPreset(n)); store.saveCustom(custom); activeName = n
                showTab(0, true); flash("Saved $n")
            }.setNegativeButton("Cancel", null).show()
    }

    /** Coherent random: analogous colors plus parameters picked inside pleasant ranges. */
    private fun randomize() {
        val r = Random
        val h = r.nextFloat() * 360f
        val stops = listOf(0f, 28f, 70f, 125f).map { Color.HSVToColor(floatArrayOf((h + it) % 360f, 0.8f + 0.2f * r.nextFloat(), 1f)) }
        s.palette = Palette("Random", stops)
        s.curl = 10f + 50f * r.nextFloat()
        s.viscosity = 0.05f + 0.5f * r.nextFloat()
        s.dyeFade = 0.4f + 1.4f * r.nextFloat()
        s.splatSize = 0.18f + 0.25f * r.nextFloat()
        s.glow = 1.4f + 0.9f * r.nextFloat()
        s.force = 2500f + 6500f * r.nextFloat()
        s.auto = 0.2f + 0.8f * r.nextFloat()
        lab = null; activeName = null
        flash("New random look")
    }
}
