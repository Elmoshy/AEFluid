package com.elmoshy.aefluid.silk

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes
import org.json.JSONArray
import org.json.JSONObject

class SilkPreset(
    val name: String, val palette: Palette, val folds: Int, val mirror: Boolean, val brush: Float,
    val intensity: Float, val glow: Float, val cycle: Float, val web: Float, val spin: Float, val lightning: Float
)

object SilkPresets {
    val BUILT_IN = listOf(
        SilkPreset("Candy Mandala", Palettes.CANDY, 6, true, 1.0f, 0.6f, 1.8f, 0.30f, 0.0f, 0.0f, 0.0f),   // the factory default
        SilkPreset("Web Lotus", Palettes.NEON, 12, true, 0.8f, 0.6f, 2.0f, 0.25f, 0.7f, 0.0f, 0.0f),
        SilkPreset("Aurora Spin", Palettes.AURORA, 8, true, 1.0f, 0.6f, 1.8f, 0.40f, 0.3f, 0.6f, 0.0f),
        SilkPreset("Storm Silk", Palettes.SPACE, 6, false, 0.9f, 0.7f, 2.0f, 0.30f, 0.4f, 0.0f, 0.7f),
        SilkPreset("Inferno Bloom", Palettes.INFERNO, 16, true, 1.2f, 0.5f, 1.8f, 0.50f, 0.5f, -0.5f, 0.3f),
        SilkPreset("Ocean Web", Palettes.OCEAN, 4, false, 0.9f, 0.6f, 1.8f, 0.20f, 0.9f, 0.0f, 0.0f),
        SilkPreset("Metal Orbit", Palettes.METAL, 6, true, 1.4f, 0.5f, 1.7f, 0.15f, 0.2f, 1.0f, 0.0f),
        SilkPreset("Ink Dream", Palettes.INK, 2, true, 1.6f, 0.6f, 1.7f, 0.35f, 0.0f, 0.0f, 0.2f)
    )

    fun load(sp: SharedPreferences): MutableList<SilkPreset> = runCatching {
        val a = JSONArray(sp.getString("s_custom2", "[]"))
        MutableList(a.length()) { fromJson(a.getJSONObject(it)) }
    }.getOrElse { mutableListOf() }

    fun saveCustom(sp: SharedPreferences, list: List<SilkPreset>) {
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        sp.edit().putString("s_custom2", a.toString()).apply()
    }

    private fun toJson(p: SilkPreset) = JSONObject()
        .put("name", p.name).put("stops", JSONArray(p.palette.stops))
        .put("folds", p.folds).put("mirror", p.mirror).put("brush", p.brush.toDouble())
        .put("intensity", p.intensity.toDouble()).put("glow", p.glow.toDouble()).put("cycle", p.cycle.toDouble())
        .put("web", p.web.toDouble()).put("spin", p.spin.toDouble()).put("lightning", p.lightning.toDouble())

    private fun fromJson(o: JSONObject): SilkPreset {
        val st = o.getJSONArray("stops")
        val name = o.getString("name")
        return SilkPreset(
            name, Palette(name, List(st.length()) { st.getInt(it) }),
            o.getInt("folds").coerceIn(1, 16), o.getBoolean("mirror"), o.getDouble("brush").toFloat().coerceIn(0.3f, 4f),
            o.getDouble("intensity").toFloat().coerceIn(0.1f, 1.5f), o.getDouble("glow").toFloat().coerceIn(0.8f, 3f),
            o.getDouble("cycle").toFloat().coerceIn(0f, 2f), o.getDouble("web").toFloat().coerceIn(0f, 1f),
            o.getDouble("spin").toFloat().coerceIn(-2f, 2f), o.getDouble("lightning").toFloat().coerceIn(0f, 1f)
        )
    }
}
