package com.elmoshy.aefluid.engine

/** GLSL ES 3.00 sources. Stable-fluids pipeline: curl, vorticity, divergence, pressure, projection, advection. */
internal object Shaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp sampler2D;\n"
    private const val FRAG_IO = "in vec2 vUv; in vec2 vL; in vec2 vR; in vec2 vT; in vec2 vB;\nuniform vec2 texelSize;\nout vec4 fragColor;\n"

    val VERTEX = HEAD + """
layout(location = 0) in vec2 aPosition;
out vec2 vUv; out vec2 vL; out vec2 vR; out vec2 vT; out vec2 vB;
uniform vec2 texelSize;
void main() {
    vUv = aPosition * 0.5 + 0.5;
    vL = vUv - vec2(texelSize.x, 0.0);
    vR = vUv + vec2(texelSize.x, 0.0);
    vT = vUv + vec2(0.0, texelSize.y);
    vB = vUv - vec2(0.0, texelSize.y);
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

    private fun frag(body: String) = HEAD + FRAG_IO + body

    val CLEAR = frag("""
uniform sampler2D uTexture; uniform float value;
void main() { fragColor = value * texture(uTexture, vUv); }
""")

    // Additive splat: drawn straight into the live texture with GL_ONE/GL_ONE blending inside a small scissor box,
    // so a splat costs a few thousand pixels instead of a full-screen copy.
    val SPLAT = frag("""
uniform float aspectRatio; uniform vec3 color; uniform vec2 point; uniform float radius;
void main() {
    vec2 p = vUv - point; p.x *= aspectRatio;
    fragColor = vec4(exp(-dot(p, p) / radius) * color, 0.0);
}
""")

    val ADVECTION = frag("""
uniform sampler2D uVelocity; uniform sampler2D uSource; uniform float dt; uniform float dissipation;
void main() {
    vec2 coord = vUv - dt * texture(uVelocity, vUv).xy * texelSize;
    coord = clamp(coord, vec2(0.001), vec2(0.999));
    float fade = 1.0 / (1.0 + max(dissipation, 0.0) * dt);
    vec4 r = texture(uSource, coord) * fade;
    if (any(isnan(r)) || any(isinf(r))) r = vec4(0.0);
    fragColor = clamp(r, -1000.0, 1000.0);
}
""")

    // Force fields: held fingers (black hole, repel, vortex) plus tilt gravity. fields[i] = x, y, attract, swirl.
    val FIELD = frag("""
uniform sampler2D uVelocity;
uniform float dt; uniform float aspect; uniform float radius;
uniform vec2 gravity; uniform int count; uniform vec4 fields[4];
void main() {
    vec2 v = texture(uVelocity, vUv).xy + gravity * dt;
    for (int i = 0; i < 4; i++) {
        if (i >= count) break;
        vec2 p = fields[i].xy - vUv; p.x *= aspect;
        float d2 = dot(p, p);
        float g = exp(-d2 / radius);
        vec2 dir = p * inversesqrt(d2 + 0.0004);
        vec2 perp = vec2(-dir.y, dir.x);
        v += (dir * fields[i].z + perp * fields[i].w) * g * dt;
    }
    fragColor = vec4(clamp(v, -1000.0, 1000.0), 0.0, 1.0);
}
""")

    val DIVERGENCE = frag("""
uniform sampler2D uVelocity;
void main() {
    float L = texture(uVelocity, vL).x; float R = texture(uVelocity, vR).x;
    float T = texture(uVelocity, vT).y; float B = texture(uVelocity, vB).y;
    vec2 C = texture(uVelocity, vUv).xy;
    if (vL.x < 0.0) L = -C.x;
    if (vR.x > 1.0) R = -C.x;
    if (vT.y > 1.0) T = -C.y;
    if (vB.y < 0.0) B = -C.y;
    fragColor = vec4(0.5 * (R - L + T - B), 0.0, 0.0, 1.0);
}
""")

    val CURL = frag("""
uniform sampler2D uVelocity;
void main() {
    float L = texture(uVelocity, vL).y; float R = texture(uVelocity, vR).y;
    float T = texture(uVelocity, vT).x; float B = texture(uVelocity, vB).x;
    fragColor = vec4(0.5 * (R - L - T + B), 0.0, 0.0, 1.0);
}
""")

    val VORTICITY = frag("""
uniform sampler2D uVelocity; uniform sampler2D uCurl; uniform float curl; uniform float dt;
void main() {
    float L = texture(uCurl, vL).x; float R = texture(uCurl, vR).x;
    float T = texture(uCurl, vT).x; float B = texture(uCurl, vB).x;
    float C = texture(uCurl, vUv).x;
    vec2 force = 0.5 * vec2(abs(T) - abs(B), abs(R) - abs(L));
    force /= length(force) + 0.0001;
    force *= curl * C; force.y *= -1.0;
    vec2 v = texture(uVelocity, vUv).xy + force * dt;
    fragColor = vec4(clamp(v, -1000.0, 1000.0), 0.0, 1.0);
}
""")

    val PRESSURE = frag("""
uniform sampler2D uPressure; uniform sampler2D uDivergence;
void main() {
    float L = texture(uPressure, vL).x; float R = texture(uPressure, vR).x;
    float T = texture(uPressure, vT).x; float B = texture(uPressure, vB).x;
    float div = texture(uDivergence, vUv).x;
    fragColor = vec4((L + R + B + T - div) * 0.25, 0.0, 0.0, 1.0);
}
""")

    val GRADIENT = frag("""
uniform sampler2D uPressure; uniform sampler2D uVelocity;
void main() {
    float L = texture(uPressure, vL).x; float R = texture(uPressure, vR).x;
    float T = texture(uPressure, vT).x; float B = texture(uPressure, vB).x;
    vec2 v = texture(uVelocity, vUv).xy - vec2(R - L, T - B);
    fragColor = vec4(v, 0.0, 1.0);
}
""")

    // Soft exponential tonemap keeps colors rich instead of burning to white; black stays true black.
    val DISPLAY = frag("""
uniform sampler2D uTexture; uniform float glow;
void main() {
    vec3 c = max(texture(uTexture, vUv).rgb, 0.0);
    c = 1.0 - exp(-c * glow);
    fragColor = vec4(c, 1.0);
}
""")
}
