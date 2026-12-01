package com.elmoshy.aefluid.storage

import android.content.Context
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Preset
import org.json.JSONArray
import org.json.JSONObject

/** Local-only persistence (SharedPreferences): custom presets and the last session. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aefluid", Context.MODE_PRIVATE)

    fun loadCustom(): MutableList<Preset> = runCatching {
        val a = JSONArray(sp.getString("custom", "[]"))
        MutableList(a.length()) { fromJson(a.getJSONObject(it)) }
    }.getOrElse { mutableListOf() }

    fun saveCustom(list: List<Preset>) {
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        sp.edit().putString("custom", a.toString()).apply()
    }

    fun saveLast(p: Preset) = sp.edit().putString("last", toJson(p).toString()).apply()

    fun loadLast(): Preset? = sp.getString("last", null)?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }

    private fun toJson(p: Preset) = JSONObject()
        .put("name", p.name).put("stops", JSONArray(p.palette.stops))
        .put("curl", p.curl.toDouble()).put("visc", p.viscosity.toDouble()).put("fade", p.dyeFade.toDouble())
        .put("size", p.splatSize.toDouble()).put("glow", p.glow.toDouble())
        .put("force", p.force.toDouble()).put("auto", p.auto.toDouble())

    private fun fromJson(o: JSONObject): Preset {
        val st = o.getJSONArray("stops")
        val name = o.getString("name")
        return Preset(
            name, Palette(name, List(st.length()) { st.getInt(it) }),
            o.getDouble("curl").toFloat(), o.getDouble("visc").toFloat(), o.getDouble("fade").toFloat(),
            o.getDouble("size").toFloat(), o.getDouble("glow").toFloat(),
            o.getDouble("force").toFloat(), o.getDouble("auto").toFloat()
        )
    }
}
