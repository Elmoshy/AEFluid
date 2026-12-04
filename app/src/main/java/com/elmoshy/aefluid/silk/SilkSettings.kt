package com.elmoshy.aefluid.silk

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes

/** Live settings of the Silk world. Written by the UI thread, read by the GL thread. */
class SilkSettings {
    @Volatile var palette: Palette = Palettes.CANDY
    @Volatile var folds = 6            // rotational copies of every stroke
    @Volatile var mirror = true        // also mirror every copy (kaleidoscope)
    @Volatile var brush = 1.2f
    @Volatile var intensity = 0.55f
    @Volatile var flow = 1f            // how much the silk drifts and swirls
    @Volatile var fade = 0.985f        // closer to 1 = light lingers longer
    @Volatile var glow = 1.6f
    @Volatile var auto = 0.5f          // draws by itself when untouched, 0 = off
    @Volatile var paused = false

    fun reset() {
        palette = Palettes.CANDY; folds = 6; mirror = true; brush = 1.2f; intensity = 0.55f
        flow = 1f; fade = 0.985f; glow = 1.6f; auto = 0.5f
    }

    fun use(p: SilkPreset) {
        palette = p.palette; folds = p.folds; mirror = p.mirror; brush = p.brush
        intensity = p.intensity; flow = p.flow; fade = p.fade; glow = p.glow; auto = p.auto
    }

    fun toPreset(name: String) = SilkPreset(name, palette, folds, mirror, brush, intensity, flow, fade, glow, auto)

    fun save(sp: SharedPreferences) {
        sp.edit().putString("s_palette", palette.name).putString("s_stops", palette.stops.joinToString(","))
            .putInt("s_folds", folds).putBoolean("s_mirror", mirror)
            .putFloat("s_brush", brush).putFloat("s_intensity", intensity).putFloat("s_flow", flow)
            .putFloat("s_fade", fade).putFloat("s_glow", glow).putFloat("s_auto", auto).apply()
    }

    fun load(sp: SharedPreferences) {
        val stops = sp.getString("s_stops", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (stops != null && stops.size >= 2) palette = Palette(sp.getString("s_palette", "Custom") ?: "Custom", stops)
        folds = sp.getInt("s_folds", folds).coerceIn(1, 16)
        mirror = sp.getBoolean("s_mirror", mirror)
        brush = sp.getFloat("s_brush", brush).coerceIn(0.4f, 4f)
        intensity = sp.getFloat("s_intensity", intensity).coerceIn(0.1f, 1.5f)
        flow = sp.getFloat("s_flow", flow).coerceIn(0f, 2.5f)
        fade = sp.getFloat("s_fade", fade).coerceIn(0.9f, 0.999f)
        glow = sp.getFloat("s_glow", glow).coerceIn(0.8f, 3f)
        auto = sp.getFloat("s_auto", auto).coerceIn(0f, 1f)
    }
}
