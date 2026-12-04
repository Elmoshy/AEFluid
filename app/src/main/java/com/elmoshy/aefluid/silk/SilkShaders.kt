package com.elmoshy.aefluid.silk

internal object SilkShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\n"

    // Soft capsule: aLocal = (u along the stroke, v across, stroke length, radius), all in world units.
    val STROKE_VERT = HEAD + """
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec4 aLocal;
layout(location = 2) in vec3 aCol;
out vec4 vLocal;
out vec3 vCol;
void main() {
    gl_Position = vec4(aPos, 0.0, 1.0);
    vLocal = aLocal;
    vCol = aCol;
}
"""

    val STROKE_FRAG = HEAD + """
in vec4 vLocal;
in vec3 vCol;
out vec4 fragColor;
void main() {
    float du = vLocal.x - clamp(vLocal.x, 0.0, vLocal.z);
    float d = length(vec2(du, vLocal.y)) / vLocal.w;
    if (d > 1.0) discard;
    fragColor = vec4(vCol * exp(-d * d * 3.5), 1.0);
}
"""

    // Previous frame, slightly moved by a slow swirl plus waves, then faded. The linear filtering softens it into silk.
    val FLOW = HEAD + """
in vec2 vUv;
uniform sampler2D uTexture;
uniform float aspect; uniform float time; uniform float flow; uniform float keep; uniform float dt;
out vec4 fragColor;
void main() {
    vec2 c = vUv - 0.5;
    c.x *= aspect;
    vec2 swirl = vec2(-c.y, c.x) * 0.9;
    vec2 wave = vec2(sin(vUv.y * 7.0 + time * 0.6), cos(vUv.x * 6.0 - time * 0.5)) * 0.25;
    vec2 v = (swirl + wave) * flow;
    vec2 coord = vUv - vec2(v.x / aspect, v.y) * dt;
    fragColor = texture(uTexture, coord) * keep;
}
"""
}
