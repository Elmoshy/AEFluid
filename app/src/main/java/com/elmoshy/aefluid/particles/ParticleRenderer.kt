package com.elmoshy.aefluid.particles

import android.opengl.GLES20.*
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.elmoshy.aefluid.engine.Fbo
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Program
import com.elmoshy.aefluid.engine.Shaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Particle world: up to 15000 additive light points simulated on the CPU, drawn into a float
 * accumulation buffer that fades every frame (that is what makes the trails) and tone-mapped to the screen.
 * World units: x in 0..aspect, y in 0..1 (bottom up).
 */
class ParticleRenderer(private val s: ParticleSettings, private val density: Float) : GLSurfaceView.Renderer {

    /** One finger. x and y are 0..1 of the screen, vx and vy are screen fractions per second. */
    class Emitter(val x: Float, val y: Float, val vx: Float, val vy: Float, val t: Long)

    @Volatile var emitters: Array<Emitter> = emptyArray()
    @Volatile private var clearFlag = false
    fun clear() { clearFlag = true }

    private companion object {
        const val MAX = 15000
        const val STRIDE = 7
        const val FOREVER = 1e9f
    }

    private val px = FloatArray(MAX); private val py = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX)
    private val life = FloatArray(MAX); private val maxLife = FloatArray(MAX)
    private val hue = FloatArray(MAX); private val phase = FloatArray(MAX)
    private val ax = FloatArray(MAX); private val ay = FloatArray(MAX)
    private val out = FloatArray(MAX * STRIDE)
    private val vb = ByteBuffer.allocateDirect(MAX * STRIDE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val lut = FloatArray(256 * 3)
    private var lutFor: Palette? = null

    private val ex = FloatArray(6); private val ey = FloatArray(6)
    private val evx = FloatArray(6); private val evy = FloatArray(6)

    private var width = 1
    private var height = 1
    private var aspect = 1f
    private var ready = false
    private var accum: Fbo? = null
    private lateinit var pointP: Program
    private lateinit var fadeP: Program
    private lateinit var showP: Program
    private var quadVbo = 0
    private var partVbo = 0

    private var last = 0L
    private var time = 0f
    private var hueT = Random.nextFloat()
    private var emitAcc = 0f
    private var angleAcc = 0f
    private var head = 0
    private var lastMode = -1
    private var gravN = -1

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        pointP = Program(ParticleShaders.POINT_VERT, ParticleShaders.POINT_FRAG)
        fadeP = Program(Shaders.VERTEX, ParticleShaders.FADE)
        showP = Program(Shaders.VERTEX, Shaders.DISPLAY)
        val ids = IntArray(2)
        glGenBuffers(2, ids, 0)
        quadVbo = ids[0]; partVbo = ids[1]
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        qb.put(quad).position(0)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glBufferData(GL_ARRAY_BUFFER, quad.size * 4, qb, GL_STATIC_DRAW)
        glBindBuffer(GL_ARRAY_BUFFER, partVbo)
        glBufferData(GL_ARRAY_BUFFER, MAX * STRIDE * 4, null, GL_DYNAMIC_DRAW)
        glDisable(GL_DEPTH_TEST)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        aspect = w.toFloat() / h
        accum?.release()
        accum = Fbo(w, h, GL_LINEAR)
        gravN = -1
        last = 0L
        ready = true
    }

    override fun onDrawFrame(gl: GL10?) {
        val acc = accum ?: return
        if (!ready) return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else min((now - last) / 1e9f, 0.05f)
        last = now
        if (s.palette !== lutFor) buildLut()
        update(dt)
        val m = fill()

        glBindFramebuffer(GL_FRAMEBUFFER, acc.fbo)
        glViewport(0, 0, acc.w, acc.h)
        if (clearFlag) {
            clearFlag = false
            glClearColor(0f, 0f, 0f, 0f)
            glClear(GL_COLOR_BUFFER_BIT)
            java.util.Arrays.fill(life, 0f)
            gravN = -1
        }
        glEnable(GL_BLEND)
        val keep = s.trail.coerceIn(0f, 0.985f).pow(dt * 60f)
        glBlendColor(0f, 0f, 0f, keep)
        glBlendFunc(GL_ZERO, GL_CONSTANT_ALPHA)
        fadeP.use()
        drawQuad()
        if (m > 0) {
            glBlendFunc(GL_ONE, GL_ONE)
            pointP.use()
            pointP.f1("uScale", density)
            drawPoints(m)
        }
        glDisable(GL_BLEND)

        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        showP.use()
        showP.f1("glow", s.glow)
        showP.tex("uTexture", acc, 0)
        drawQuad()
    }

    private fun drawQuad() {
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glDisableVertexAttribArray(1)
        glDisableVertexAttribArray(2)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawPoints(m: Int) {
        glBindBuffer(GL_ARRAY_BUFFER, partVbo)
        vb.position(0)
        vb.put(out, 0, m * STRIDE)
        vb.position(0)
        glBufferSubData(GL_ARRAY_BUFFER, 0, m * STRIDE * 4, vb)
        glEnableVertexAttribArray(0); glEnableVertexAttribArray(1); glEnableVertexAttribArray(2)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, STRIDE * 4, 0)
        glVertexAttribPointer(1, 4, GL_FLOAT, false, STRIDE * 4, 8)
        glVertexAttribPointer(2, 1, GL_FLOAT, false, STRIDE * 4, 24)
        glDrawArrays(GL_POINTS, 0, m)
    }

    private fun buildLut() {
        val p = s.palette
        for (i in 0 until 256) {
            val c = p.at(i / 255f)
            lut[i * 3] = c[0]; lut[i * 3 + 1] = c[1]; lut[i * 3 + 2] = c[2]
        }
        lutFor = p
    }

    private fun scatter(n: Int) {
        java.util.Arrays.fill(life, 0f)
        val r = Random
        for (i in 0 until n) {
            px[i] = r.nextFloat() * aspect; py[i] = r.nextFloat()
            vx[i] = (r.nextFloat() - 0.5f) * 0.1f; vy[i] = (r.nextFloat() - 0.5f) * 0.1f
            life[i] = FOREVER; maxLife[i] = FOREVER; hue[i] = r.nextFloat()
        }
        gravN = n
    }

    private fun spawn(mode: Int, eff: Int, x: Float, y: Float, ux: Float, uy: Float, n: Int) {
        val i = head
        head = (head + 1) % n
        val r = Random
        var sx = x; var sy = y
        var svx = 0f; var svy = 0f
        var axx = 0f; var ayy = 0f
        var l = 1f
        if (mode == 0) {
            when (eff) {
                0 -> {   // Ribbon: drifts with the finger and waves sideways
                    svx = ux * 0.25f; svy = uy * 0.25f
                    val sl = hypot(ux, uy)
                    if (sl > 0.02f) { axx = -uy / sl; ayy = ux / sl } else { val a = r.nextFloat() * 6.2832f; axx = cos(a); ayy = sin(a) }
                    l = 1.4f + r.nextFloat() * 0.8f
                }
                1 -> {   // Ripple: an expanding spiral ring
                    val a = angleAcc
                    angleAcc += 0.61f
                    svx = cos(a) * 0.32f; svy = sin(a) * 0.32f
                    l = 1.3f + r.nextFloat() * 0.4f
                }
                else -> {   // Smoke: rises and sways
                    svx = (r.nextFloat() - 0.5f) * 0.06f; svy = 0.10f + r.nextFloat() * 0.08f
                    axx = 1f
                    l = 2f + r.nextFloat()
                }
            }
        } else {
            when (eff) {
                0 -> { svx = (r.nextFloat() - 0.5f) * 0.35f; svy = 0.5f + r.nextFloat() * 0.4f; l = 1.6f + r.nextFloat() * 0.8f }   // Fountain
                1 -> {   // Burst
                    val a = r.nextFloat() * 6.2832f
                    val v = 0.1f + r.nextFloat() * 0.6f
                    svx = cos(a) * v; svy = sin(a) * v
                    l = 0.8f + r.nextFloat() * 0.7f
                }
                else -> {   // Sparkle: short flickers around the finger
                    sx += (r.nextFloat() - 0.5f) * 0.08f; sy += (r.nextFloat() - 0.5f) * 0.08f
                    svx = (r.nextFloat() - 0.5f) * 0.05f; svy = (r.nextFloat() - 0.5f) * 0.05f
                    l = 0.3f + r.nextFloat() * 0.5f
                }
            }
        }
        px[i] = sx; py[i] = sy; vx[i] = svx; vy[i] = svy
        life[i] = l; maxLife[i] = l
        hue[i] = hueT + r.nextFloat() * 0.12f
        phase[i] = r.nextFloat() * 6.2832f
        ax[i] = axx; ay[i] = ayy
    }

    private fun update(dt: Float) {
        time += dt
        hueT += dt * 0.04f
        val mode = s.mode
        val eff = s.effect
        val n = min(s.count, MAX)
        if (mode != lastMode) {
            lastMode = mode
            java.util.Arrays.fill(life, 0f)
            gravN = -1
            head = 0
        }
        if (mode == 2 && n != gravN) scatter(n)

        // Fingers, or a wandering virtual finger so the screen is alive when untouched.
        val now = SystemClock.uptimeMillis()
        var cnt = 0
        for (e in emitters) {
            if (cnt >= 6) break
            val fresh = now - e.t < 90
            ex[cnt] = e.x * aspect; ey[cnt] = e.y
            evx[cnt] = if (fresh) e.vx * aspect else 0f
            evy[cnt] = if (fresh) e.vy else 0f
            cnt++
        }
        val auto = cnt == 0
        if (auto) {
            val a = time * 0.7f
            val b = time * 1.13f + 1f
            ex[0] = aspect * (0.5f + 0.33f * sin(a)); ey[0] = 0.5f + 0.28f * sin(b)
            evx[0] = aspect * 0.33f * 0.7f * cos(a); evy[0] = 0.28f * 1.13f * cos(b)
            cnt = 1
        }
        val strength = if (auto) 0.6f else 1f
        val sp = s.speed
        val pw = s.power

        if (mode != 2 && n > 0) {
            emitAcc += (if (mode == 0) 380f else 520f) * pw * strength * dt * cnt
            var k = 0
            while (emitAcc >= 1f) {
                emitAcc -= 1f
                val e = k % cnt
                k++
                spawn(mode, eff, ex[e], ey[e], evx[e], evy[e], n)
            }
        }

        val h = dt * sp
        for (i in 0 until n) {
            if (life[i] <= 0f) continue
            if (mode == 2) {
                var axs = 0f
                var ays = 0f
                for (e in 0 until cnt) {
                    val dx = ex[e] - px[i]
                    val dy = ey[e] - py[i]
                    val r2 = dx * dx + dy * dy
                    val g = 0.35f * pw * strength / (r2 + 0.02f)
                    val ir = 1f / sqrt(r2 + 0.0004f)
                    when (eff) {
                        0 -> { axs += (dx * 0.6f - dy * 0.9f) * ir * g; ays += (dy * 0.6f + dx * 0.9f) * ir * g }   // Orbit
                        1 -> { axs += dx * ir * g; ays += dy * ir * g }                                              // Swarm
                        else -> { axs -= dx * ir * g * 1.5f; ays -= dy * ir * g * 1.5f }                            // Repel
                    }
                }
                if (eff == 2) {   // a soft pull to the middle keeps repelled particles from piling on the walls
                    axs += (aspect * 0.5f - px[i]) * 0.35f * pw
                    ays += (0.5f - py[i]) * 0.35f * pw
                }
                val damp = exp(-(if (eff == 1) 0.9f else 0.25f) * h)
                var nvx = (vx[i] + axs * h) * damp
                var nvy = (vy[i] + ays * h) * damp
                val v2 = nvx * nvx + nvy * nvy
                if (v2 > 9f) { val k = 3f / sqrt(v2); nvx *= k; nvy *= k }
                var nx = px[i] + nvx * h
                var ny = py[i] + nvy * h
                if (nx < 0f) { nx = 0f; nvx = abs(nvx) * 0.6f } else if (nx > aspect) { nx = aspect; nvx = -abs(nvx) * 0.6f }
                if (ny < 0f) { ny = 0f; nvy = abs(nvy) * 0.6f } else if (ny > 1f) { ny = 1f; nvy = -abs(nvy) * 0.6f }
                px[i] = nx; py[i] = ny; vx[i] = nvx; vy[i] = nvy
            } else {
                life[i] -= dt
                if (life[i] <= 0f) continue
                if (mode == 1) {
                    if (eff == 0) vy[i] -= 1.0f * h
                    else if (eff == 1) { val d = exp(-1.6f * h); vx[i] *= d; vy[i] *= d }
                }
                px[i] += vx[i] * h
                py[i] += vy[i] * h
            }
        }
    }

    /** Writes every live particle into the vertex array and returns how many. */
    private fun fill(): Int {
        val n = min(s.count, MAX)
        val mode = s.mode
        val eff = s.effect
        val base = (if (mode == 0) 7f else if (mode == 1) 6f else 3.4f) * s.size
        var o = 0
        var m = 0
        for (i in 0 until n) {
            val l = life[i]
            if (l <= 0f) continue
            var x = px[i]
            var y = py[i]
            var size = base
            var h = hue[i]
            val a: Float
            if (mode == 2) {
                h += sqrt(vx[i] * vx[i] + vy[i] * vy[i]) * 0.3f   // fast particles shift color
                a = 0.5f
            } else {
                val age = maxLife[i] - l
                a = min(1f, l * 2.4f) * min(1f, age * 10f)
                if (mode == 0 && eff != 1) {
                    val off = sin(phase[i] + age * 7f) * (0.012f + 0.035f * min(age, 1.5f))
                    x += ax[i] * off; y += ay[i] * off
                }
                if (mode == 1 && eff == 2) size *= 0.4f + 0.9f * abs(sin(age * 28f + phase[i]))
            }
            val k = min(255, ((h - floor(h)) * 255f).toInt()) * 3
            val g = 0.38f * a
            out[o++] = x / aspect * 2f - 1f
            out[o++] = y * 2f - 1f
            out[o++] = lut[k] * g
            out[o++] = lut[k + 1] * g
            out[o++] = lut[k + 2] * g
            out[o++] = 1f
            out[o++] = size
            m++
        }
        return m
    }
}
