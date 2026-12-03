package com.elmoshy.aefluid.particles

import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes

/** Live settings of the Particles world. Written by the UI thread, read by the GL thread. */
class ParticleSettings {
    @Volatile var palette: Palette = Palettes.NEON
    @Volatile var mode = 0          // 0 Wave, 1 Particle, 2 Gravity
    @Volatile var effect = 0        // 0..2 inside the mode
    @Volatile var count = 6000
    @Volatile var size = 1f
    @Volatile var trail = 0.9f      // how long the light lingers
    @Volatile var speed = 1f
    @Volatile var power = 1f        // emission rate or gravity strength
    @Volatile var glow = 1.6f
}
