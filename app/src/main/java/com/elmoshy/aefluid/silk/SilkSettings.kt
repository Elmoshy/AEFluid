package com.elmoshy.aefluid.silk

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes

/** Live settings of the Silk world. Written by the UI thread, read by the GL thread. */
class SilkSettings {
    @Volatile var palette: Palette = Palettes.CANDY
    @Volatile var folds = 6            // rotational copies of every stroke
    @Volatile var mirror = true        // also mirror every copy (kaleidoscope)
    @Volatile var brush = 1.0f
    @Volatile var intensity = 0.6f
    @Volatile var glow = 1.8f
    @Volatile var cycle = 0.3f         // colors travel through the palette, 0 = still, 2 = fast
    @Volatile var web = 0f             // threads that come close are joined by fine web lines, 0 = off
    @Volatile var spin = 0f            // the whole drawing turns, negative = the other way, 0 = off
    @Volatile var lightning = 0f       // random bolts jump out of the lines, 0 = off
    @Volatile var paused = false       // freezes the animation (color cycle, spin, lightning)

    fun reset() {
        palette = Palettes.CANDY; folds = 6; mirror = true; brush = 1.0f; intensity = 0.6f; glow = 1.8f
        cycle = 0.3f; web = 0f; spin = 0f; lightning = 0f
    }

    fun use(p: SilkPreset) {
        palette = p.palette; folds = p.folds; mirror = p.mirror; brush = p.brush; intensity = p.intensity
        glow = p.glow; cycle = p.cycle; web = p.web; spin = p.spin; lightning = p.lightning
    }

    fun toPreset(name: String) = SilkPreset(name, palette, folds, mirror, brush, intensity, glow, cycle, web, spin, lightning)

    fun save(sp: SharedPreferences) {
        sp.edit().putInt("s_ver", VERSION).putString("s_palette", palette.name).putString("s_stops", palette.stops.joinToString(","))
            .putInt("s_folds", folds).putBoolean("s_mirror", mirror).putFloat("s_brush", brush)
            .putFloat("s_intensity", intensity).putFloat("s_glow", glow).putFloat("s_cycle", cycle)
            .putFloat("s_web", web).putFloat("s_spin", spin).putFloat("s_lightning", lightning).apply()
    }

    fun load(sp: SharedPreferences) {
        if (sp.getInt("s_ver", 0) < VERSION) return   // the old Silk (flow, fading) saved different values, ignore them once
        val stops = sp.getString("s_stops", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (stops != null && stops.size >= 2) palette = Palette(sp.getString("s_palette", "Custom") ?: "Custom", stops)
        folds = sp.getInt("s_folds", folds).coerceIn(1, 16)
        mirror = sp.getBoolean("s_mirror", mirror)
        brush = sp.getFloat("s_brush", brush).coerceIn(0.3f, 4f)
        intensity = sp.getFloat("s_intensity", intensity).coerceIn(0.1f, 1.5f)
        glow = sp.getFloat("s_glow", glow).coerceIn(0.8f, 3f)
        cycle = sp.getFloat("s_cycle", cycle).coerceIn(0f, 2f)
        web = sp.getFloat("s_web", web).coerceIn(0f, 1f)
        spin = sp.getFloat("s_spin", spin).coerceIn(-2f, 2f)
        lightning = sp.getFloat("s_lightning", lightning).coerceIn(0f, 1f)
    }

    private companion object { const val VERSION = 2 }
}
