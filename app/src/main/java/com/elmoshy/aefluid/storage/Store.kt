package com.elmoshy.aefluid.storage

import android.content.Context
import com.elmoshy.aefluid.engine.FluidSettings
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Preset
import org.json.JSONArray
import org.json.JSONObject

/** Local-only persistence (SharedPreferences): custom presets and the last session. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aefluid", Context.MODE_PRIVATE)

    fun loadCustom(): MutableList<Preset> {
        val array = runCatching { JSONArray(sp.getString("custom", "[]")) }.getOrNull()
            ?: return mutableListOf()
        val result = mutableListOf<Preset>()
        for (index in 0 until array.length()) {
            val preset = runCatching { fromJson(array.getJSONObject(index)) }.getOrNull()
            if (preset != null) result.add(preset)
        }
        return result
    }

    fun saveCustom(list: List<Preset>) {
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        sp.edit().putString("custom", a.toString()).apply()
    }

    fun saveLast(p: Preset) = sp.edit().putString("last", toJson(p).toString()).apply()

    fun loadLast(): Preset? = sp.getString("last", null)?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }

    fun saveMisc(s: FluidSettings) {
        sp.edit().putFloat("tilt", s.tilt).putFloat("toolPower", s.toolPower).putFloat("toolReach", s.toolReach).apply()
    }

    fun loadMisc(s: FluidSettings) {
        s.tilt = sp.getFloat("tilt", 0f).coerceIn(0f, 1.5f)
        s.toolPower = sp.getFloat("toolPower", 1f).coerceIn(0.2f, 3f)
        s.toolReach = sp.getFloat("toolReach", 1f).coerceIn(0.4f, 3f)
    }

    private fun toJson(p: Preset) = JSONObject()
        .put("name", p.name).put("stops", JSONArray(p.palette.stops))
        .put("curl", p.curl.toDouble()).put("visc", p.viscosity.toDouble()).put("fade", p.dyeFade.toDouble())
        .put("size", p.splatSize.toDouble()).put("glow", p.glow.toDouble())
        .put("force", p.force.toDouble()).put("auto", p.auto.toDouble())
        .put("symmetry", p.symmetry.coerceIn(0, 2))

    private fun fromJson(o: JSONObject): Preset {
        val st = o.getJSONArray("stops")
        val name = o.getString("name").trim()
        require(name.isNotEmpty() && st.length() >= 2)
        val values = listOf("curl", "visc", "fade", "size", "glow", "force", "auto")
            .map { o.getDouble(it).toFloat() }
        require(values.all { it.isFinite() })
        return Preset(
            name, Palette(name, List(st.length()) { st.getInt(it) }),
            values[0], values[1], values[2], values[3], values[4], values[5], values[6],
            o.optInt("symmetry", 0).coerceIn(0, 2)
        )
    }
}
