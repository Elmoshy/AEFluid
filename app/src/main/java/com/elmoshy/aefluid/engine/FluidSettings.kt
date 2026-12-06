package com.elmoshy.aefluid.engine

class Preset(
    val name: String, val palette: Palette, val curl: Float, val viscosity: Float, val dyeFade: Float,
    val splatSize: Float, val glow: Float, val force: Float, val auto: Float,
    val symmetry: Int = -1      // -1 = keep whatever symmetry is active
)

/** Live simulation settings. Written by the UI thread, read by the GL thread. */
class FluidSettings {
    @Volatile var palette: Palette = Palettes.NEON
    @Volatile var curl = 15f
    @Volatile var viscosity = 1.0f      // velocity dissipation: higher = heavier and calmer
    @Volatile var dyeFade = 0.70f       // how fast color fades
    @Volatile var splatSize = 0.20f     // brush size
    @Volatile var glow = 1.50f
    @Volatile var force = 8000f
    @Volatile var auto = 0f             // ambient auto flow
    @Volatile var paused = false
    /** 0 = off, 1 = mirror across the vertical axis, 2 = four-way symmetry. */
    @Volatile var symmetry = 0

    // Touch tools and tilt (kept outside presets: they describe how you play, not the look).
    /** 0 Flow, 1 Black Hole, 2 Repel, 3 Vortex clockwise, 4 Vortex counterclockwise. */
    @Volatile var tool = 0
    @Volatile var toolPower = 1f
    @Volatile var toolReach = 1f
    @Volatile var tilt = 0f             // 0 = off
    @Volatile var gx = 0f               // smoothed gravity direction in screen space, -1..1
    @Volatile var gy = 0f

    fun load(p: Preset) {
        palette = p.palette; curl = p.curl; viscosity = p.viscosity; dyeFade = p.dyeFade
        splatSize = p.splatSize; glow = p.glow; force = p.force; auto = p.auto
        if (p.symmetry >= 0) symmetry = p.symmetry.coerceIn(0, 2)
    }

    fun toPreset(name: String) = Preset(name, palette, curl, viscosity, dyeFade, splatSize, glow, force, auto, symmetry)
}

object Presets {
    /** The app's factory look: also what "Reset to defaults" restores. */
    val DEFAULT = Preset("Default", Palettes.NEON, 15f, 1.0f, 0.70f, 0.20f, 1.50f, 8000f, 0f, 0)

    val BUILT_IN = listOf(
        Preset("Aurora", Palettes.AURORA, 20f, 0.15f, 0.6f, 0.35f, 1.5f, 3500f, 0.4f),
        Preset("Deep Space", Palettes.SPACE, 10f, 0.1f, 0.35f, 0.3f, 2.0f, 2500f, 0.3f),
        Preset("Inferno", Palettes.INFERNO, 40f, 0.3f, 1.8f, 0.25f, 1.8f, 9000f, 0.5f),
        Preset("Neon Chaos", Palettes.NEON, 45f, 0.1f, 1.2f, 0.2f, 2.2f, 8000f, 1.0f),
        Preset("Calm", Palettes.OCEAN, 8f, 0.6f, 0.5f, 0.4f, 1.3f, 2000f, 0.25f),
        Preset("Vortex", Palettes.CANDY, 60f, 0.05f, 0.9f, 0.22f, 1.9f, 6000f, 0.5f),
        Preset("Ink", Palettes.INK, 15f, 0.8f, 0.25f, 0.15f, 1.2f, 4500f, 0.2f),
        Preset("Liquid Metal", Palettes.METAL, 25f, 0.5f, 0.8f, 0.3f, 1.6f, 5000f, 0.3f)
    )
}
