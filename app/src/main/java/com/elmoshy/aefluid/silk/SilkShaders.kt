package com.elmoshy.aefluid.silk

internal object SilkShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\n"

    // Cyclic palette lookup, same smooth blend as Palette.at on the CPU. Up to 8 stops.
    private const val PALETTE = """
uniform vec3 uPal[8];
uniform int uPalN;
vec3 palette(float t) {
    float pos = fract(t) * float(uPalN);
    int i = int(floor(pos));
    float k = pos - float(i);
    float m = k * k * (3.0 - 2.0 * k);
    return mix(uPal[i], uPal[(i + 1) % uPalN], m);
}
"""

    // The ink buffer is a square that covers the screen diagonal, so spinning never shows an edge.
    // One soft round stamp per vertex, drawn once per symmetry copy (gl_InstanceID picks the copy).
    // aStamp = x, y (world units), color phase, amplitude. uRot undoes the display rotation so ink lands under the finger.
    val STAMP_VERT = HEAD + """
layout(location = 0) in vec4 aStamp;
uniform vec2 uCenter;
uniform vec2 uHalf;
uniform float uSizePx;
uniform vec2 uRot;
uniform vec3 uCopy[32];
out float vT;
out float vAmp;
void main() {
    vec3 c = uCopy[gl_InstanceID];
    vec2 p = aStamp.xy - uCenter;
    if (c.z > 0.5) p.y = -p.y;
    p = vec2(p.x * c.x - p.y * c.y, p.x * c.y + p.y * c.x);
    p = vec2(p.x * uRot.x + p.y * uRot.y, -p.x * uRot.y + p.y * uRot.x);
    vec2 q = p + uCenter;
    gl_Position = vec4((q - uCenter) / uHalf, 0.0, 1.0);
    gl_PointSize = uSizePx;
    vT = aStamp.z;
    vAmp = aStamp.w;
}
"""

    // Ink is stored as (cos phase, sin phase, amount, core) so colors can be re-mapped to the palette every frame.
    val STAMP_FRAG = HEAD + """
in float vT;
in float vAmp;
out vec4 fragColor;
void main() {
    vec2 d = gl_PointCoord * 2.0 - 1.0;
    float r2 = dot(d, d);
    if (r2 > 1.0) discard;
    float halo = exp(-r2 * 3.0) * vAmp;
    float core = exp(-r2 * 16.0) * vAmp;
    float ph = vT * 6.2831853;
    fragColor = vec4(cos(ph) * halo, sin(ph) * halo, halo, core);
}
"""

    val BOLT_FRAG = HEAD + PALETTE + """
in float vT;
in float vAmp;
uniform float uPhase;
out vec4 fragColor;
void main() {
    vec2 d = gl_PointCoord * 2.0 - 1.0;
    float r2 = dot(d, d);
    if (r2 > 1.0) discard;
    float halo = exp(-r2 * 3.0) * vAmp;
    float core = exp(-r2 * 14.0) * vAmp;
    fragColor = vec4(palette(vT + uPhase) * halo + vec3(core * 0.9), 1.0);
}
"""

    // Shows the ink: palette color from the stored phase (plus the running color cycle), white-hot core, optional spin.
    val DISPLAY = HEAD + PALETTE + """
in vec2 vUv;
uniform sampler2D uTexture;
uniform float uAspect;
uniform float uSpan;
uniform float uTheta;
uniform float uPhase;
uniform float uGlow;
out vec4 fragColor;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    vec2 p = vUv - 0.5;
    p.x *= uAspect;
    float ct = cos(uTheta);
    float st = sin(uTheta);
    p = vec2(p.x * ct + p.y * st, -p.x * st + p.y * ct);
    vec2 uv = p / uSpan + 0.5;
    vec3 c = vec3(0.0);
    if (uv.x >= 0.0 && uv.x <= 1.0 && uv.y >= 0.0 && uv.y <= 1.0) {
        vec4 s = texture(uTexture, uv);
        float a = max(s.z, 0.0);
        if (a > 0.0002) {
            float t = atan(s.y, s.x) / 6.2831853 + uPhase;
            vec3 col = palette(t);
            float lum = 1.0 - exp(-a * uGlow);
            float core = 1.0 - exp(-max(s.w, 0.0) * uGlow * 2.0);
            c = mix(col * lum, vec3(1.0), core * 0.6);
        }
    }
    c += (hash(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(c, 1.0);
}
"""
}
