package com.elmoshy.aefluid.silk

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.ui.IconView
import com.elmoshy.aefluid.ui.PresetItem
import com.elmoshy.aefluid.ui.WorldUi
import java.util.Locale
import kotlin.random.Random

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Silk world UI: same chrome as Fluid. Tabs: Presets, Symmetry, Colors, Physics. */
class SilkUi(
    a: Activity, private val s: SilkSettings, private val view: SilkView, private val worlds: SharedPreferences
) : WorldUi(a) {

    override val tabNames = listOf("Presets", "Symmetry", "Colors", "Physics")
    override var palette: Palette
        get() = s.palette
        set(v) { s.palette = v }

    private val folds = listOf(1, 2, 3, 4, 6, 8, 12, 16)
    private lateinit var freeze: Btn
    private val custom = SilkPresets.load(worlds)
    private var active: String? = null

    override fun captureTarget(): SurfaceView = view
    override fun onTweak() { active = null }

    override fun bindTouch(poke: () -> Unit) { view.onUserTouch = poke }
    override fun onSheetClosed() { s.save(worlds) }

    override fun createButtons(): List<Btn> {
        freeze = Btn(IconView.Kind.PAUSE, "Freeze") {
            s.paused = !s.paused
            freeze.icon.kind = if (s.paused) IconView.Kind.PLAY else IconView.Kind.PAUSE
            freeze.caption.text = if (s.paused) "Resume" else "Freeze"
            freeze.active(s.paused)
            freeze.icon.invalidate()
            flash(if (s.paused) "Frozen" else "Flowing")
        }
        return listOf(
            freeze,
            Btn(IconView.Kind.CLEAR, "Clear") { view.clear(); flash("Cleared") },
            Btn(IconView.Kind.DICE, "Random") { randomize() },
            studioButton()
        )
    }

    override fun buildTab(i: Int): View = when (i) {
        0 -> presetsView()
        1 -> symmetryTab()
        2 -> colorsTab()
        else -> physicsTab()
    }

    private fun presetsView(): View = presetsTab(
        SilkPresets.BUILT_IN.map { PresetItem(it.name, it.palette) },
        custom.map { PresetItem(it.name, it.palette) },
        active,
        onApply = { item ->
            val p = (SilkPresets.BUILT_IN + custom).first { it.name == item.name }
            s.use(p); active = p.name; s.save(worlds)
            flash(p.name); refresh()
        },
        onDelete = { item ->
            custom.removeAll { it.name == item.name }
            SilkPresets.saveCustom(worlds, custom)
            flash("Deleted ${item.name}"); refresh()
        },
        onSave = { n ->
            custom.add(s.toPreset(n)); SilkPresets.saveCustom(worlds, custom)
            active = n; flash("Saved $n"); refresh()
        }
    )

    private fun symmetryTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Folds"))
        addView(hRow(folds.map { n -> choiceChip("\u00D7$n", s.folds == n) { s.folds = n; flash("\u00D7$n folds"); refresh() } }))
        addView(section("Mirror"))
        addView(hRow(listOf(
            choiceChip("On", s.mirror) { s.mirror = true; flash("Mirror on"); refresh() },
            choiceChip("Off", !s.mirror) { s.mirror = false; flash("Mirror off"); refresh() }
        )))
        addView(hint("Every stroke is copied around the center. Mirror adds a reflection of each copy"))
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    private fun physicsTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Look"))
        addView(slider("Brush", 0.4f, 4f, s.brush) { s.brush = it })
        addView(slider("Intensity", 0.1f, 1.5f, s.intensity) { s.intensity = it })
        addView(slider("Glow", 0.8f, 3f, s.glow) { s.glow = it })
        addView(section("Motion"))
        addView(slider("Flow", 0f, 2.5f, s.flow) { s.flow = it })
        addView(slider("Lingering", 0.9f, 0.999f, s.fade, null, { String.format(Locale.US, "%.3f", it) }) { s.fade = it })
        addView(slider("Auto draw", 0f, 1f, s.auto) { s.auto = it })
        addView(primary("Reset to defaults") {
            s.reset(); s.save(worlds); active = null
            flash("Defaults restored"); refresh()
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18) })
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    /** Coherent random: analogous colors, a random symmetry and settings inside pleasant ranges. */
    private fun randomize() {
        val r = Random
        val h = r.nextFloat() * 360f
        val stops = listOf(0f, 28f, 70f, 125f).map { Color.HSVToColor(floatArrayOf((h + it) % 360f, 0.8f + 0.2f * r.nextFloat(), 1f)) }
        s.palette = Palette("Random", stops)
        s.folds = folds[r.nextInt(folds.size)]
        s.mirror = r.nextBoolean()
        s.flow = 0.5f + 1.5f * r.nextFloat()
        s.fade = 0.97f + 0.025f * r.nextFloat()
        s.glow = 1.4f + 0.9f * r.nextFloat()
        active = null
        flash("\u00D7${s.folds} folds")
        refresh()
    }
}
