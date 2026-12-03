package com.elmoshy.aefluid.particles

internal object ParticleShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\n"

    val POINT_VERT = HEAD + """
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec4 aCol;
layout(location = 2) in float aSize;
uniform float uScale;
out vec4 vCol;
void main() {
    gl_Position = vec4(aPos, 0.0, 1.0);
    gl_PointSize = max(aSize * uScale, 1.0);
    vCol = aCol;
}
"""

    val POINT_FRAG = HEAD + """
in vec4 vCol;
out vec4 fragColor;
void main() {
    vec2 d = gl_PointCoord * 2.0 - 1.0;
    float r2 = dot(d, d);
    if (r2 > 1.0) discard;
    fragColor = vec4(vCol.rgb * (vCol.a * exp(-r2 * 3.0)), 1.0);
}
"""

    // Fade pass: its color is multiplied by zero by the blend function, only the destination factor matters.
    val FADE = HEAD + """
out vec4 fragColor;
void main() { fragColor = vec4(0.0); }
"""
}
