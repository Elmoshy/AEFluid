package com.elmoshy.aefluid.particles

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
import kotlin.random.Random

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

/** Particles world UI: same chrome as Fluid. Tabs: Presets, Modes, Colors, Physics. */
class ParticleUi(
    a: Activity, private val s: ParticleSettings, private val view: ParticleView, private val worlds: SharedPreferences
) : WorldUi(a) {

    override val tabNames = listOf("Presets", "Modes", "Colors", "Physics")
    override var palette: Palette
        get() = s.palette
        set(v) { s.palette = v }

    private val modes = listOf("Wave", "Particle", "Gravity", "Linear", "Lightning")
    private val effects = listOf(
        listOf("Ribbon", "Spiral", "Aurora"),
        listOf("Fountain", "Fireworks", "Galaxy"),
        listOf("Orbit", "Swarm", "Repel"),
        listOf("Grid", "Rays", "Tunnel"),
        listOf("Arcs", "Tesla", "Storm")
    )
    private val symmetries = listOf("Off", "Mirror", "4-Way", "Kaleido")
    private lateinit var freeze: Btn
    private val custom = ParticlePresets.load(worlds)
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
        1 -> modesTab()
        2 -> colorsTab()
        else -> physicsTab()
    }

    private fun presetsView(): View = presetsTab(
        ParticlePresets.BUILT_IN.map { PresetItem(it.name, it.palette) },
        custom.map { PresetItem(it.name, it.palette) },
        active,
        onApply = { item ->
            val p = (ParticlePresets.BUILT_IN + custom).first { it.name == item.name }
            s.use(p); active = p.name; s.save(worlds)
            flash(p.name); refresh()
        },
        onDelete = { item ->
            custom.removeAll { it.name == item.name }
            ParticlePresets.saveCustom(worlds, custom)
            flash("Deleted ${item.name}"); refresh()
        },
        onSave = { n ->
            custom.add(s.toPreset(n)); ParticlePresets.saveCustom(worlds, custom)
            active = n; flash("Saved $n"); refresh()
        }
    )

    private fun modesTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Art mode"))
        addView(hRow(modes.mapIndexed { i, n ->
            choiceChip(n, s.mode == i) { s.mode = i; s.effect = 0; flash(n); refresh() }
        }))
        addView(section("Effect"))
        addView(hRow(effects[s.mode].mapIndexed { i, n ->
            choiceChip(n, s.effect == i) { s.effect = i; flash(n); refresh() }
        }))
        addView(section("Symmetry"))
        addView(hRow(symmetries.mapIndexed { i, n ->
            choiceChip(n, s.symmetry == i) { s.symmetry = i; flash(n); refresh() }
        }))
        addView(hint("Symmetry copies every particle across the screen"))
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    private fun physicsTab(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(section("Look"))
        addView(slider("Particles", 1000f, 15000f, s.count.toFloat(), null, { it.toInt().toString() }) { s.count = it.toInt() })
        addView(slider("Size", 0.4f, 3f, s.size) { s.size = it })
        addView(slider("Trail", 0f, 0.98f, s.trail) { s.trail = it })
        addView(slider("Glow", 0.8f, 3f, s.glow) { s.glow = it })
        addView(section("Motion"))
        addView(slider("Speed", 0.3f, 2.5f, s.speed) { s.speed = it })
        addView(slider("Power", 0.3f, 2.5f, s.power) { s.power = it })
        addView(primary("Reset to defaults") {
            s.reset(); s.save(worlds); active = null
            flash("Defaults restored"); refresh()
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18) })
        addView(View(a), LinearLayout.LayoutParams(MATCH, dp(10)))
    }

    /** Coherent random: analogous colors, a random mode and effect, and settings inside pleasant ranges. */
    private fun randomize() {
        val r = Random
        val h = r.nextFloat() * 360f
        val stops = listOf(0f, 28f, 70f, 125f).map { Color.HSVToColor(floatArrayOf((h + it) % 360f, 0.8f + 0.2f * r.nextFloat(), 1f)) }
        s.palette = Palette("Random", stops)
        s.mode = r.nextInt(modes.size)
        s.effect = r.nextInt(3)
        s.symmetry = if (r.nextFloat() < 0.5f) 0 else r.nextInt(1, 4)
        s.trail = 0.85f + 0.11f * r.nextFloat()
        s.glow = 1.4f + 0.9f * r.nextFloat()
        s.speed = 0.7f + 0.8f * r.nextFloat()
        s.power = 0.7f + 0.8f * r.nextFloat()
        active = null
        flash("${modes[s.mode]}  ${effects[s.mode][s.effect]}")
        refresh()
    }
}
