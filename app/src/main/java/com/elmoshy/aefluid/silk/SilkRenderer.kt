package com.elmoshy.aefluid.silk

import android.opengl.GLES20.*
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import com.elmoshy.aefluid.engine.Fbo
import com.elmoshy.aefluid.engine.Program
import com.elmoshy.aefluid.engine.Shaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Silk world: finger strokes become soft glowing capsules, copied by rotation (and mirror) around the center,
 * drawn additively into a float buffer. Every frame the buffer is moved by a slow swirl, faded and softened,
 * so the strokes keep flowing like silk after you lift your finger.
 * World units: x in 0..aspect, y in 0..1.
 */
class SilkRenderer(private val s: SilkSettings) : GLSurfaceView.Renderer {

    /** A stroke piece in screen fractions (0..1). t is the color position along the palette. */
    class Seg(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val t: Float)

    private val queue = ConcurrentLinkedQueue<Seg>()
    fun add(seg: Seg) { if (queue.size < 4000) queue.add(seg) }

    @Volatile var touching = false
    @Volatile private var clearFlag = false
    fun clear() { clearFlag = true }

    private companion object {
        const val MAXSEG = 4096
        const val FLOATS = 9               // x y | u v len w | r g b
        const val TWO_PI = 6.2831855f
    }

    private val buf = FloatArray(MAXSEG * 6 * FLOATS)
    private val vb = ByteBuffer.allocateDirect(buf.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var segs = 0

    private var width = 1
    private var height = 1
    private var aspect = 1f
    private var a: Fbo? = null
    private var b: Fbo? = null
    private lateinit var strokeP: Program
    private lateinit var flowP: Program
    private lateinit var showP: Program
    private var quadVbo = 0
    private var strokeVbo = 0

    private var last = 0L
    private var time = 0f
    private var autoT = Random.nextFloat() * 10f
    private var autoColor = Random.nextFloat()
    private var lax = -1f
    private var lay = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        strokeP = Program(SilkShaders.STROKE_VERT, SilkShaders.STROKE_FRAG)
        flowP = Program(Shaders.VERTEX, SilkShaders.FLOW)
        showP = Program(Shaders.VERTEX, Shaders.DISPLAY)
        val ids = IntArray(2)
        glGenBuffers(2, ids, 0)
        quadVbo = ids[0]; strokeVbo = ids[1]
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        qb.put(quad).position(0)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glBufferData(GL_ARRAY_BUFFER, quad.size * 4, qb, GL_STATIC_DRAW)
        glBindBuffer(GL_ARRAY_BUFFER, strokeVbo)
        glBufferData(GL_ARRAY_BUFFER, buf.size * 4, null, GL_DYNAMIC_DRAW)
        glDisable(GL_DEPTH_TEST)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        aspect = w.toFloat() / h
        a?.release(); b?.release()
        a = Fbo(w, h, GL_LINEAR)
        b = Fbo(w, h, GL_LINEAR)
        last = 0L
        lax = -1f
    }

    override fun onDrawFrame(gl: GL10?) {
        val src = a ?: return
        val dst = b ?: return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else min((now - last) / 1e9f, 0.05f)
        last = now
        time += dt

        if (s.paused) {   // frozen: keep showing the last picture
            queue.clear()
            lax = -1f
            if (clearFlag) {
                clearFlag = false
                glBindFramebuffer(GL_FRAMEBUFFER, src.fbo)
                glViewport(0, 0, src.w, src.h)
                glClearColor(0f, 0f, 0f, 0f)
                glClear(GL_COLOR_BUFFER_BIT)
            }
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            glViewport(0, 0, width, height)
            showP.use()
            showP.f1("glow", s.glow)
            showP.tex("uTexture", src, 0)
            drawQuad()
            return
        }

        // Build this frame's strokes.
        segs = 0
        while (true) {
            val sg = queue.poll() ?: break
            stroke(sg.x0 * aspect, sg.y0, sg.x1 * aspect, sg.y1, sg.t)
        }
        autoDraw(dt)

        if (clearFlag) {
            clearFlag = false
            glBindFramebuffer(GL_FRAMEBUFFER, src.fbo)
            glViewport(0, 0, src.w, src.h)
            glClearColor(0f, 0f, 0f, 0f)
            glClear(GL_COLOR_BUFFER_BIT)
        }

        // Pass 1: previous frame, moved and faded, into dst.
        glBindFramebuffer(GL_FRAMEBUFFER, dst.fbo)
        glViewport(0, 0, dst.w, dst.h)
        glDisable(GL_BLEND)
        flowP.use()
        flowP.tex("uTexture", src, 0)
        flowP.f1("aspect", aspect); flowP.f1("time", time); flowP.f1("flow", s.flow)
        flowP.f1("keep", s.fade.coerceIn(0.9f, 0.999f).pow(dt * 60f)); flowP.f1("dt", dt)
        drawQuad()

        // Pass 2: new strokes, added on top.
        if (segs > 0) {
            glEnable(GL_BLEND)
            glBlendFunc(GL_ONE, GL_ONE)
            strokeP.use()
            drawStrokes()
            glDisable(GL_BLEND)
        }

        // Show.
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        showP.use()
        showP.f1("glow", s.glow)
        showP.tex("uTexture", dst, 0)
        drawQuad()

        a = dst; b = src
    }

    private fun drawQuad() {
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glDisableVertexAttribArray(1)
        glDisableVertexAttribArray(2)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawStrokes() {
        val count = segs * 6 * FLOATS
        glBindBuffer(GL_ARRAY_BUFFER, strokeVbo)
        vb.position(0)
        vb.put(buf, 0, count)
        vb.position(0)
        glBufferSubData(GL_ARRAY_BUFFER, 0, count * 4, vb)
        glEnableVertexAttribArray(0); glEnableVertexAttribArray(1); glEnableVertexAttribArray(2)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, FLOATS * 4, 0)
        glVertexAttribPointer(1, 4, GL_FLOAT, false, FLOATS * 4, 8)
        glVertexAttribPointer(2, 3, GL_FLOAT, false, FLOATS * 4, 24)
        glDrawArrays(GL_TRIANGLES, 0, segs * 6)
    }

    /** Wandering virtual finger so the silk is alive when nobody touches. */
    private fun autoDraw(dt: Float) {
        if (s.auto <= 0f || touching) { lax = -1f; return }
        autoT += dt * (0.5f + 0.9f * s.auto)
        val x = 0.5f + 0.34f * sin(autoT * 0.9f) * cos(autoT * 0.31f)
        val y = 0.5f + 0.30f * sin(autoT * 1.17f + 1f)
        if (lax >= 0f) {
            autoColor += hypot(x - lax, y - lay) * 1.5f
            stroke(lax * aspect, lay, x * aspect, y, autoColor)
        }
        lax = x; lay = y
    }

    /** Adds one stroke piece plus all its symmetric copies. Coordinates are in world units. */
    private fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, t: Float) {
        val c = s.palette.at(t)
        val k = s.intensity
        val r = c[0] * k; val g = c[1] * k; val bl = c[2] * k
        val w = 0.0035f * s.brush
        val cx = aspect * 0.5f
        val cy = 0.5f
        val n = s.folds.coerceIn(1, 16)
        val copies = if (s.mirror) 2 else 1
        for (f in 0 until n) {
            val ang = f * TWO_PI / n
            val ca = cos(ang); val sa = sin(ang)
            for (m in 0 until copies) {
                if (segs >= MAXSEG) return
                var ax = x0 - cx; var ay = y0 - cy
                var bx = x1 - cx; var by = y1 - cy
                if (m == 1) { ay = -ay; by = -by }
                segment(ax * ca - ay * sa + cx, ax * sa + ay * ca + cy, bx * ca - by * sa + cx, bx * sa + by * ca + cy, w, r, g, bl)
            }
        }
    }

    private fun segment(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, r: Float, g: Float, b: Float) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len = hypot(dx, dy)
        val ux = if (len > 1e-6f) dx / len else 1f
        val uy = if (len > 1e-6f) dy / len else 0f
        val px = -uy
        val py = ux
        var o = segs * 6 * FLOATS
        // corners in local space: (u along, v across) = (-w,-w) (-w,w) (len+w,-w) (len+w,w)
        val us = floatArrayOf(-w, -w, len + w, len + w)
        val vs = floatArrayOf(-w, w, -w, w)
        for (i in intArrayOf(0, 1, 2, 2, 1, 3)) {
            val wx = x0 + ux * us[i] + px * vs[i]
            val wy = y0 + uy * us[i] + py * vs[i]
            buf[o++] = wx / aspect * 2f - 1f
            buf[o++] = wy * 2f - 1f
            buf[o++] = us[i]; buf[o++] = vs[i]; buf[o++] = len; buf[o++] = w
            buf[o++] = r; buf[o++] = g; buf[o++] = b
        }
        segs++
    }
}
