package com.elmoshy.aefluid.particles

import android.content.SharedPreferences
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes
import org.json.JSONArray
import org.json.JSONObject

class ParticlePreset(
    val name: String, val palette: Palette, val mode: Int, val effect: Int, val symmetry: Int,
    val count: Int, val size: Float, val trail: Float, val speed: Float, val power: Float, val glow: Float
)

object ParticlePresets {
    private fun p(name: String, pal: Palette, mode: Int, eff: Int, sym: Int, count: Int, size: Float, trail: Float, glow: Float, speed: Float, power: Float) =
        ParticlePreset(name, pal, mode, eff, sym, count, size, trail, speed, power, glow)

    val BUILT_IN = listOf(
        p("Neon Swarm", Palettes.NEON, 2, 1, 0, 9000, 1f, 0f, 1f, 1.2f, 1f),            // the factory default
        p("Aurora Ribbon", Palettes.AURORA, 0, 0, 0, 8000, 1f, 0.93f, 1.8f, 1f, 1f),
        p("Spiral Dream", Palettes.CANDY, 0, 1, 0, 8000, 1f, 0.93f, 1.8f, 1f, 1f),
        p("Fire Fountain", Palettes.INFERNO, 1, 0, 0, 9000, 1f, 0.86f, 1.9f, 1.1f, 1.3f),
        p("Gold Fireworks", Palettes.METAL, 1, 1, 0, 10000, 1f, 0.92f, 2.0f, 1f, 1.2f),
        p("Galaxy", Palettes.SPACE, 1, 2, 3, 12000, 0.9f, 0.94f, 1.8f, 0.8f, 1f),
        p("Orbit Ocean", Palettes.OCEAN, 2, 0, 0, 9000, 1f, 0.9f, 1.6f, 1f, 1.1f),
        p("Repel Candy", Palettes.CANDY, 2, 2, 0, 8000, 1f, 0.88f, 1.7f, 1.1f, 1f),
        p("Light Grid", Palettes.NEON, 3, 0, 1, 8000, 1f, 0.9f, 1.8f, 1f, 1f),
        p("Tunnel", Palettes.SPACE, 3, 2, 0, 9000, 1f, 0.93f, 1.9f, 1f, 1f),
        p("Tesla Storm", Palettes.AURORA, 4, 1, 0, 8000, 1f, 0.82f, 2.2f, 1f, 1.1f)
    )

    fun load(sp: SharedPreferences): MutableList<ParticlePreset> = runCatching {
        val a = JSONArray(sp.getString("p_custom", "[]"))
        MutableList(a.length()) { fromJson(a.getJSONObject(it)) }
    }.getOrElse { mutableListOf() }

    fun saveCustom(sp: SharedPreferences, list: List<ParticlePreset>) {
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        sp.edit().putString("p_custom", a.toString()).apply()
    }

    private fun toJson(p: ParticlePreset) = JSONObject()
        .put("name", p.name).put("stops", JSONArray(p.palette.stops))
        .put("mode", p.mode).put("effect", p.effect).put("symmetry", p.symmetry).put("count", p.count)
        .put("size", p.size.toDouble()).put("trail", p.trail.toDouble()).put("speed", p.speed.toDouble())
        .put("power", p.power.toDouble()).put("glow", p.glow.toDouble())

    private fun fromJson(o: JSONObject): ParticlePreset {
        val st = o.getJSONArray("stops")
        val name = o.getString("name")
        return ParticlePreset(
            name, Palette(name, List(st.length()) { st.getInt(it) }),
            o.getInt("mode").coerceIn(0, 4), o.getInt("effect").coerceIn(0, 2), o.getInt("symmetry").coerceIn(0, 3),
            o.getInt("count").coerceIn(1000, 15000), o.getDouble("size").toFloat().coerceIn(0.4f, 3f),
            o.getDouble("trail").toFloat().coerceIn(0f, 0.98f), o.getDouble("speed").toFloat().coerceIn(0.3f, 2.5f),
            o.getDouble("power").toFloat().coerceIn(0.3f, 2.5f), o.getDouble("glow").toFloat().coerceIn(0.8f, 3f)
        )
    }
}
