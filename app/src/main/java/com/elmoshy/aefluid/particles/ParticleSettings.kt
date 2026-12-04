package com.elmoshy.aefluid.particles

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes

/** The pinned factory look of the Particles world. Reset to defaults always returns to exactly these values. */
object ParticleDefaults {
    val palette: Palette get() = Palettes.NEON
    const val MODE = 0
    const val EFFECT = 0
    const val SYMMETRY = 0
    const val COUNT = 8000
    const val SIZE = 1.0f
    const val TRAIL = 0.91f
    const val SPEED = 1.0f
    const val POWER = 1.0f
    const val GLOW = 1.75f
}

/** Live settings of the Particles world. Written by the UI thread, read by the GL thread. */
class ParticleSettings {
    @Volatile var palette: Palette = ParticleDefaults.palette
    @Volatile var mode = ParticleDefaults.MODE            // 0 Wave, 1 Particle, 2 Gravity, 3 Linear, 4 Lightning
    @Volatile var effect = ParticleDefaults.EFFECT        // 0..2 inside the mode
    @Volatile var symmetry = ParticleDefaults.SYMMETRY    // 0 Off, 1 Mirror, 2 4-Way, 3 Kaleido (8-way)
    @Volatile var count = ParticleDefaults.COUNT
    @Volatile var size = ParticleDefaults.SIZE
    @Volatile var trail = ParticleDefaults.TRAIL          // how long the light lingers
    @Volatile var speed = ParticleDefaults.SPEED
    @Volatile var power = ParticleDefaults.POWER          // emission rate or force strength
    @Volatile var glow = ParticleDefaults.GLOW
    @Volatile var paused = false

    fun reset() {
        palette = ParticleDefaults.palette; mode = ParticleDefaults.MODE; effect = ParticleDefaults.EFFECT
        symmetry = ParticleDefaults.SYMMETRY; count = ParticleDefaults.COUNT; size = ParticleDefaults.SIZE
        trail = ParticleDefaults.TRAIL; speed = ParticleDefaults.SPEED; power = ParticleDefaults.POWER
        glow = ParticleDefaults.GLOW
    }

    fun save(sp: SharedPreferences) {
        sp.edit().putString("p_palette", palette.name).putString("p_stops", palette.stops.joinToString(","))
            .putInt("p_mode", mode).putInt("p_effect", effect).putInt("p_symmetry", symmetry)
            .putInt("p_count", count).putFloat("p_size", size).putFloat("p_trail", trail)
            .putFloat("p_speed", speed).putFloat("p_power", power).putFloat("p_glow", glow).apply()
    }

    fun load(sp: SharedPreferences) {
        val stops = sp.getString("p_stops", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (stops != null && stops.size >= 2) palette = Palette(sp.getString("p_palette", "Custom") ?: "Custom", stops)
        mode = sp.getInt("p_mode", mode).coerceIn(0, 4)
        effect = sp.getInt("p_effect", effect).coerceIn(0, 2)
        symmetry = sp.getInt("p_symmetry", symmetry).coerceIn(0, 3)
        count = sp.getInt("p_count", count).coerceIn(1000, 15000)
        size = sp.getFloat("p_size", size).coerceIn(0.4f, 3f)
        trail = sp.getFloat("p_trail", trail).coerceIn(0f, 0.98f)
        speed = sp.getFloat("p_speed", speed).coerceIn(0.3f, 2.5f)
        power = sp.getFloat("p_power", power).coerceIn(0.3f, 2.5f)
        glow = sp.getFloat("p_glow", glow).coerceIn(0.8f, 3f)
    }
}
