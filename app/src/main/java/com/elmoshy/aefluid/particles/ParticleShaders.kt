package com.elmoshy.aefluid.particles

internal object ParticleShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\n"

    // Instanced motion-streak quad: stretches from previous position to current position,
    // staying a round glowing orb when stationary and becoming a silky light ribbon when moving.
    val STREAK_VERT = HEAD + """
layout(location = 0) in vec2 aCorner;
layout(location = 1) in vec2 aPos;
layout(location = 2) in vec2 aPrev;
layout(location = 3) in vec4 aCol;
layout(location = 4) in float aWidth;
uniform float uAspect;
uniform float uScale;
out vec2 vUv;
out vec4 vCol;
void main() {
    vec2 p1 = vec2(aPos.x * uAspect, aPos.y);
    vec2 p0 = vec2(aPrev.x * uAspect, aPrev.y);
    vec2 d = p1 - p0;
    float len = length(d);
    vec2 dir = len > 1e-5 ? d / len : vec2(1.0, 0.0);
    vec2 perp = vec2(-dir.y, dir.x);
    float w = max(aWidth * uScale, 0.004);
    float halfLen = max(len * 0.5, w);
    vec2 mid = (p1 + p0) * 0.5;
    vec2 world = mid + dir * (aCorner.x * (halfLen + w)) + perp * (aCorner.y * w);
    gl_Position = vec4(world.x / uAspect, world.y, 0.0, 1.0);
    vUv = aCorner;
    vCol = aCol;
}
"""

    val STREAK_FRAG = HEAD + """
in vec2 vUv;
in vec4 vCol;
out vec4 fragColor;
void main() {
    float r2 = dot(vUv, vUv);
    if (r2 > 1.0) discard;
    float falloff = exp(-r2 * 3.8);
    float core = exp(-r2 * 14.0);
    vec3 col = mix(vCol.rgb, vec3(1.0), core * 0.65);
    fragColor = vec4(col * (vCol.a * falloff), 1.0);
}
"""

    // Fade pass: its color is multiplied by zero by the blend function, only the destination factor matters.
    val FADE = HEAD + """
out vec4 fragColor;
void main() { fragColor = vec4(0.0); }
"""
}
