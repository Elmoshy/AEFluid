package com.elmoshy.aefluid.particles

import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Palettes

/** Live settings of the Particles world. Written by the UI thread, read by the GL thread. */
class ParticleSettings {
    @Volatile var palette: Palette = Palettes.NEON
    @Volatile var mode = 0          // 0 Wave, 1 Particle, 2 Gravity, 3 Linear, 4 Lightning
    @Volatile var effect = 0        // 0..2 inside the mode
    @Volatile var symmetry = 0      // 0 Off, 1 Mirror, 2 4-Way, 3 Kaleido (8-way)
    @Volatile var count = 8000
    @Volatile var size = 1.0f
    @Volatile var trail = 0.91f     // how long the light lingers
    @Volatile var speed = 1.0f
    @Volatile var power = 1.0f      // emission rate or force strength
    @Volatile var glow = 1.75f
}
