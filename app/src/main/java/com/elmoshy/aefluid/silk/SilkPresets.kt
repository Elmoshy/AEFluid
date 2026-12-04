package com.elmoshy.aefluid.silk

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes
import org.json.JSONArray
import org.json.JSONObject

class SilkPreset(
    val name: String, val palette: Palette, val folds: Int, val mirror: Boolean, val brush: Float,
    val intensity: Float, val flow: Float, val fade: Float, val glow: Float, val auto: Float
)

object SilkPresets {
    val BUILT_IN = listOf(
        SilkPreset("Candy Mandala", Palettes.CANDY, 6, true, 1.2f, 0.55f, 1f, 0.985f, 1.6f, 0.5f),   // the factory default
        SilkPreset("Aurora Silk", Palettes.AURORA, 8, true, 1.0f, 0.60f, 1.2f, 0.990f, 1.7f, 0.5f),
        SilkPreset("Inferno Lotus", Palettes.INFERNO, 12, true, 1.4f, 0.50f, 0.8f, 0.980f, 1.8f, 0.6f),
        SilkPreset("Deep Ocean", Palettes.OCEAN, 4, false, 1.0f, 0.60f, 1.5f, 0.992f, 1.6f, 0.4f),
        SilkPreset("Neon Web", Palettes.NEON, 16, true, 0.7f, 0.70f, 0.6f, 0.975f, 2.0f, 0.6f),
        SilkPreset("Metal Bloom", Palettes.METAL, 6, true, 1.6f, 0.50f, 1.0f, 0.988f, 1.5f, 0.5f),
        SilkPreset("Space Drift", Palettes.SPACE, 3, false, 1.2f, 0.80f, 2.0f, 0.993f, 1.9f, 0.7f),
        SilkPreset("Ink Wave", Palettes.INK, 2, true, 1.8f, 0.60f, 1.8f, 0.990f, 1.5f, 0.5f)
    )

    fun load(sp: SharedPreferences): MutableList<SilkPreset> = runCatching {
        val a = JSONArray(sp.getString("s_custom", "[]"))
        MutableList(a.length()) { fromJson(a.getJSONObject(it)) }
    }.getOrElse { mutableListOf() }

    fun saveCustom(sp: SharedPreferences, list: List<SilkPreset>) {
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        sp.edit().putString("s_custom", a.toString()).apply()
    }

    private fun toJson(p: SilkPreset) = JSONObject()
        .put("name", p.name).put("stops", JSONArray(p.palette.stops))
        .put("folds", p.folds).put("mirror", p.mirror).put("brush", p.brush.toDouble())
        .put("intensity", p.intensity.toDouble()).put("flow", p.flow.toDouble()).put("fade", p.fade.toDouble())
        .put("glow", p.glow.toDouble()).put("auto", p.auto.toDouble())

    private fun fromJson(o: JSONObject): SilkPreset {
        val st = o.getJSONArray("stops")
        val name = o.getString("name")
        return SilkPreset(
            name, Palette(name, List(st.length()) { st.getInt(it) }),
            o.getInt("folds").coerceIn(1, 16), o.getBoolean("mirror"), o.getDouble("brush").toFloat().coerceIn(0.4f, 4f),
            o.getDouble("intensity").toFloat().coerceIn(0.1f, 1.5f), o.getDouble("flow").toFloat().coerceIn(0f, 2.5f),
            o.getDouble("fade").toFloat().coerceIn(0.9f, 0.999f), o.getDouble("glow").toFloat().coerceIn(0.8f, 3f),
            o.getDouble("auto").toFloat().coerceIn(0f, 1f)
        )
    }
}
