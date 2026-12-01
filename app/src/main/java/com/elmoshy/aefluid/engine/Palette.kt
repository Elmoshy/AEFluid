package com.elmoshy.aefluid.engine

import android.graphics.Color
import kotlin.math.floor

/** Cyclic color ramp: at(t) smoothly walks through the stops and loops. */
class Palette(val name: String, val stops: List<Int>) {
    fun at(t: Float): FloatArray {
        val n = stops.size
        val pos = (t - floor(t)) * n
        val i = pos.toInt() % n
        val k = pos - pos.toInt()
        val m = k * k * (3f - 2f * k)
        val a = stops[i]; val b = stops[(i + 1) % n]
        fun mix(x: Int, y: Int) = (x + (y - x) * m) / 255f
        return floatArrayOf(mix(Color.red(a), Color.red(b)), mix(Color.green(a), Color.green(b)), mix(Color.blue(a), Color.blue(b)))
    }

    fun argb(t: Float): Int {
        val c = at(t)
        return Color.rgb((c[0] * 255).toInt(), (c[1] * 255).toInt(), (c[2] * 255).toInt())
    }
}

object Palettes {
    private fun c(h: String) = Color.parseColor("#$h")
    val NEON = Palette("Neon", listOf(c("00E5FF"), c("2979FF"), c("7C4DFF"), c("D500F9"), c("FF4081")))
    val INFERNO = Palette("Inferno", listOf(c("FF1744"), c("FF6D00"), c("FFC400"), c("FF3D00")))
    val OCEAN = Palette("Deep Ocean", listOf(c("00B8D4"), c("0091EA"), c("1A237E"), c("00E5FF")))
    val AURORA = Palette("Aurora", listOf(c("00E676"), c("1DE9B6"), c("00B0FF"), c("7C4DFF")))
    val CANDY = Palette("Candy", listOf(c("FF80AB"), c("E040FB"), c("FF4081"), c("B388FF")))
    val METAL = Palette("Metallic", listOf(c("FFD54F"), c("ECEFF1"), c("B0BEC5"), c("FFB300")))
    val SPACE = Palette("Space", listOf(c("1A237E"), c("4A148C"), c("304FFE"), c("651FFF")))
    val INK = Palette("Ink", listOf(c("311B92"), c("1565C0"), c("00ACC1")))
    val ALL = listOf(NEON, INFERNO, OCEAN, AURORA, CANDY, METAL, SPACE, INK)
}
