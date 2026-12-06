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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Triple-A style particle engine: up to 15,000 instanced luminous streaks simulated on the CPU,
 * rendered into a scaled float accumulation buffer with additive blending, symmetry, and tone-mapping.
 * World units: x in 0..aspect, y in 0..1 (bottom up).
 */
class ParticleRenderer(private val s: ParticleSettings, private val density: Float) : GLSurfaceView.Renderer {

    class Emitter(val x: Float, val y: Float, val vx: Float, val vy: Float, val t: Long)

    @Volatile var emitters: Array<Emitter> = emptyArray()
    @Volatile private var clearFlag = false
    fun clear() { clearFlag = true }

    private companion object {
        const val MAX = 15000
        const val STRIDE = 9        // x, y, px, py, r, g, b, a, width
        const val FOREVER = 1e9f
        const val TWO_PI = (2.0 * PI).toFloat()
    }

    private val px = FloatArray(MAX); private val py = FloatArray(MAX)
    private val prevX = FloatArray(MAX); private val prevY = FloatArray(MAX)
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
    private lateinit var streakP: Program
    private lateinit var fadeP: Program
    private lateinit var showP: Program
    private var quadVbo = 0
    private var instVbo = 0

    private var last = 0L
    private var time = 0f
    private var hueT = Random.nextFloat()
    private var emitAcc = 0f
    private var angleAcc = 0f
    private var head = 0
    private var lastMode = -1
    private var lastEff = -1
    private var gravN = -1

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        streakP = Program(ParticleShaders.STREAK_VERT, ParticleShaders.STREAK_FRAG)
        fadeP = Program(Shaders.VERTEX, ParticleShaders.FADE)
        showP = Program(Shaders.VERTEX, Shaders.DISPLAY)
        val ids = IntArray(2)
        glGenBuffers(2, ids, 0)
        quadVbo = ids[0]; instVbo = ids[1]
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        qb.put(quad).position(0)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glBufferData(GL_ARRAY_BUFFER, quad.size * 4, qb, GL_STATIC_DRAW)
        glBindBuffer(GL_ARRAY_BUFFER, instVbo)
        glBufferData(GL_ARRAY_BUFFER, MAX * STRIDE * 4, null, GL_DYNAMIC_DRAW)
        glDisable(GL_DEPTH_TEST)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1); height = h.coerceAtLeast(1)
        aspect = width.toFloat() / height
        accum?.release()
        // Scaled accumulation FBO (~70% resolution, capped) keeps 60 FPS on QHD+ screens
        val scale = min(0.75f, 1080f / max(width, height).coerceAtLeast(1))
        val aw = (width * scale).roundToInt().coerceAtLeast(256)
        val ah = (height * scale).roundToInt().coerceAtLeast(256)
        accum = Fbo(aw, ah, GL_LINEAR)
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
        if (s.paused) {   // frozen: keep showing the last picture
            if (clearFlag) {
                clearFlag = false
                glBindFramebuffer(GL_FRAMEBUFFER, acc.fbo)
                glViewport(0, 0, acc.w, acc.h)
                glClearColor(0f, 0f, 0f, 0f)
                glClear(GL_COLOR_BUFFER_BIT)
                java.util.Arrays.fill(life, 0f)
                gravN = -1
            }
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            glViewport(0, 0, width, height)
            showP.use()
            showP.f1("glow", s.glow)
            showP.tex("uTexture", acc, 0)
            drawQuad()
            return
        }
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
            streakP.use()
            streakP.f1("uAspect", aspect)
            streakP.f1("uScale", 0.008f * (density / 2.5f).coerceIn(0.6f, 1.8f))
            drawStreaks(m)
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
        glVertexAttribDivisor(0, 0)
        glDisableVertexAttribArray(1)
        glDisableVertexAttribArray(2)
        glDisableVertexAttribArray(3)
        glDisableVertexAttribArray(4)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawStreaks(m: Int) {
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glVertexAttribDivisor(0, 0)

        glBindBuffer(GL_ARRAY_BUFFER, instVbo)
        vb.position(0)
        vb.put(out, 0, m * STRIDE)
        vb.position(0)
        glBufferSubData(GL_ARRAY_BUFFER, 0, m * STRIDE * 4, vb)

        val bytes = STRIDE * 4
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 2, GL_FLOAT, false, bytes, 0);  glVertexAttribDivisor(1, 1)
        glEnableVertexAttribArray(2); glVertexAttribPointer(2, 2, GL_FLOAT, false, bytes, 8);  glVertexAttribDivisor(2, 1)
        glEnableVertexAttribArray(3); glVertexAttribPointer(3, 4, GL_FLOAT, false, bytes, 16); glVertexAttribDivisor(3, 1)
        glEnableVertexAttribArray(4); glVertexAttribPointer(4, 1, GL_FLOAT, false, bytes, 32); glVertexAttribDivisor(4, 1)

        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, m)

        glVertexAttribDivisor(1, 0); glVertexAttribDivisor(2, 0)
        glVertexAttribDivisor(3, 0); glVertexAttribDivisor(4, 0)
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
            val x = r.nextFloat() * aspect
            val y = r.nextFloat()
            px[i] = x; py[i] = y; prevX[i] = x; prevY[i] = y
            vx[i] = (r.nextFloat() - 0.5f) * 0.12f; vy[i] = (r.nextFloat() - 0.5f) * 0.12f
            life[i] = FOREVER; maxLife[i] = FOREVER; hue[i] = r.nextFloat()
            phase[i] = r.nextFloat() * TWO_PI
        }
        gravN = n
    }

    private fun spawn(mode: Int, eff: Int, x: Float, y: Float, ux: Float, uy: Float, n: Int, cnt: Int, eIdx: Int) {
        val i = head
        head = (head + 1) % n
        val r = Random
        var sx = x; var sy = y
        var svx = 0f; var svy = 0f
        var axx = 0f; var ayy = 0f
        var l = 1.2f
        when (mode) {
            0 -> when (eff) { // Wave: Ribbon, Spiral, Aurora
                0 -> {
                    svx = ux * 0.35f + (r.nextFloat() - 0.5f) * 0.08f
                    svy = uy * 0.35f + (r.nextFloat() - 0.5f) * 0.08f
                    val sl = hypot(ux, uy)
                    if (sl > 0.02f) { axx = -uy / sl; ayy = ux / sl }
                    else { val a = r.nextFloat() * TWO_PI; axx = cos(a); ayy = sin(a) }
                    l = 1.5f + r.nextFloat() * 0.8f
                }
                1 -> {
                    angleAcc += 0.37f
                    val a = angleAcc + sin(time * 1.5f) * 0.8f
                    val spd = 0.25f + 0.18f * sin(time * 2.3f)
                    svx = cos(a) * spd; svy = sin(a) * spd
                    axx = -sin(a); ayy = cos(a)
                    l = 1.6f + r.nextFloat() * 0.5f
                }
                else -> {
                    sx += (r.nextFloat() - 0.5f) * 0.14f
                    svx = (r.nextFloat() - 0.5f) * 0.04f
                    svy = 0.18f + r.nextFloat() * 0.14f
                    axx = 1f; ayy = 0f
                    l = 1.8f + r.nextFloat() * 0.9f
                }
            }
            1 -> when (eff) { // Particle: Fountain, Fireworks, Galaxy
                0 -> {
                    svx = ux * 0.2f + (r.nextFloat() - 0.5f) * 0.45f
                    svy = 0.55f + r.nextFloat() * 0.45f
                    l = 1.5f + r.nextFloat() * 0.8f
                }
                1 -> {
                    val a = r.nextFloat() * TWO_PI
                    val v = 0.2f + r.nextFloat() * 0.8f
                    svx = cos(a) * v; svy = sin(a) * v
                    l = 0.7f + r.nextFloat() * 0.7f
                }
                else -> {
                    val arm = (i % 3) * (TWO_PI / 3f) + time * 1.8f
                    val a = arm + (r.nextFloat() - 0.5f) * 0.35f
                    val v = 0.18f + r.nextFloat() * 0.35f
                    svx = cos(a) * v; svy = sin(a) * v
                    l = 1.6f + r.nextFloat() * 0.7f
                }
            }
            3 -> when (eff) { // Linear: Grid, Rays, Tunnel
                0 -> {
                    val dir = (r.nextInt(4)) * (PI.toFloat() * 0.5f)
                    val v = 0.35f + r.nextFloat() * 0.25f
                    svx = cos(dir) * v; svy = sin(dir) * v
                    l = 1.1f + r.nextFloat() * 0.5f
                }
                1 -> {
                    if (cnt > 1) {
                        val target = (eIdx + 1) % cnt
                        val dx = ex[target] - x; val dy = ey[target] - y
                        val t = r.nextFloat()
                        sx = x + dx * t + (r.nextFloat() - 0.5f) * 0.015f
                        sy = y + dy * t + (r.nextFloat() - 0.5f) * 0.015f
                        svx = (r.nextFloat() - 0.5f) * 0.05f; svy = (r.nextFloat() - 0.5f) * 0.05f
                    } else {
                        val a = (r.nextInt(8)) * (TWO_PI / 8f)
                        svx = cos(a) * 0.55f; svy = sin(a) * 0.55f
                    }
                    l = 0.5f + r.nextFloat() * 0.4f
                }
                else -> {
                    val a = r.nextFloat() * TWO_PI
                    val rad = 0.04f + (time % 0.6f) * 0.1f
                    sx = x + cos(a) * rad; sy = y + sin(a) * rad
                    svx = cos(a) * 0.35f; svy = sin(a) * 0.35f
                    l = 1.0f + r.nextFloat() * 0.4f
                }
            }
            else -> when (eff) { // Lightning: Arcs, Tesla, Storm
                0 -> {
                    val targetX = if (cnt > 1) ex[(eIdx + 1) % cnt] else aspect * 0.5f
                    val targetY = if (cnt > 1) ey[(eIdx + 1) % cnt] else 0.5f
                    val t = r.nextFloat()
                    val jitter = sin(t * PI.toFloat()) * 0.09f
                    sx = x + (targetX - x) * t + (r.nextFloat() - 0.5f) * jitter
                    sy = y + (targetY - y) * t + (r.nextFloat() - 0.5f) * jitter
                    svx = (r.nextFloat() - 0.5f) * 0.35f; svy = (r.nextFloat() - 0.5f) * 0.35f
                    l = 0.16f + r.nextFloat() * 0.22f
                }
                1 -> {
                    val a = (r.nextInt(12)) * (TWO_PI / 12f) + (r.nextFloat() - 0.5f) * 0.25f
                    val dist = r.nextFloat() * 0.38f
                    sx = x + cos(a) * dist + (r.nextFloat() - 0.5f) * 0.04f
                    sy = y + sin(a) * dist + (r.nextFloat() - 0.5f) * 0.04f
                    svx = cos(a) * 0.7f; svy = sin(a) * 0.7f
                    l = 0.14f + r.nextFloat() * 0.20f
                }
                else -> {
                    val a = r.nextFloat() * TWO_PI
                    sx = x + (r.nextFloat() - 0.5f) * 0.45f
                    sy = y + (r.nextFloat() - 0.5f) * 0.45f
                    svx = cos(a) * 0.9f; svy = sin(a) * 0.9f
                    l = 0.12f + r.nextFloat() * 0.18f
                }
            }
        }
        px[i] = sx; py[i] = sy; prevX[i] = sx; prevY[i] = sy
        vx[i] = svx; vy[i] = svy
        life[i] = l; maxLife[i] = l
        hue[i] = hueT + r.nextFloat() * 0.14f
        phase[i] = r.nextFloat() * TWO_PI
        ax[i] = axx; ay[i] = ayy
    }

    private fun update(dt: Float) {
        time += dt
        hueT += dt * 0.045f
        val mode = s.mode
        val eff = s.effect
        val n = min(s.count, MAX)
        if (mode != lastMode || (mode == 2 && eff != lastEff)) {
            if (mode != lastMode) {
                java.util.Arrays.fill(life, 0f)
                gravN = -1
                head = 0
            }
            lastMode = mode
            lastEff = eff
        }
        if (mode == 2 && n != gravN) scatter(n)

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
            val a = time * 0.75f
            val b = time * 1.21f + 1.1f
            ex[0] = aspect * (0.5f + 0.30f * sin(a)); ey[0] = 0.5f + 0.25f * sin(b)
            evx[0] = aspect * 0.30f * 0.75f * cos(a); evy[0] = 0.25f * 1.21f * cos(b)
            if (mode == 3 || mode == 4) {
                ex[1] = aspect * (0.5f - 0.30f * sin(a)); ey[1] = 0.5f - 0.25f * sin(b)
                evx[1] = -evx[0]; evy[1] = -evy[0]
                cnt = 2
            } else {
                cnt = 1
            }
        }
        val strength = if (auto) 0.65f else 1f
        val sp = s.speed
        val pw = s.power

        if (mode != 2 && n > 0) {
            val rate = when (mode) {
                4 -> 900f
                3 -> 480f
                1 -> 550f
                else -> 420f
            }
            emitAcc += rate * pw * strength * dt * cnt
            var k = 0
            while (emitAcc >= 1f) {
                emitAcc -= 1f
                val e = k % cnt
                k++
                spawn(mode, eff, ex[e], ey[e], evx[e], evy[e], n, cnt, e)
            }
        }

        val h = dt * sp
        for (i in 0 until n) {
            if (life[i] <= 0f) continue
            prevX[i] = px[i]
            prevY[i] = py[i]

            if (mode == 2) {
                var axs = 0f; var ays = 0f
                for (e in 0 until cnt) {
                    val dx = ex[e] - px[i]; val dy = ey[e] - py[i]
                    val r2 = dx * dx + dy * dy
                    val g = 0.42f * pw * strength / (r2 + 0.018f)
                    val ir = 1f / sqrt(r2 + 0.0004f)
                    when (eff) {
                        0 -> { axs += (dx * 0.55f - dy * 0.95f) * ir * g; ays += (dy * 0.55f + dx * 0.95f) * ir * g }
                        1 -> { axs += dx * ir * g; ays += dy * ir * g }
                        else -> { axs -= dx * ir * g * 1.6f; ays -= dy * ir * g * 1.6f }
                    }
                }
                if (eff == 2) {
                    axs += (aspect * 0.5f - px[i]) * 0.4f * pw
                    ays += (0.5f - py[i]) * 0.4f * pw
                }
                val damp = exp(-(if (eff == 1) 0.85f else 0.22f) * h)
                var nvx = (vx[i] + axs * h) * damp
                var nvy = (vy[i] + ays * h) * damp
                val v2 = nvx * nvx + nvy * nvy
                if (v2 > 12f) { val k = 3.46f / sqrt(v2); nvx *= k; nvy *= k }
                var nx = px[i] + nvx * h
                var ny = py[i] + nvy * h
                if (nx < 0f) { nx = 0f; nvx = abs(nvx) * 0.6f } else if (nx > aspect) { nx = aspect; nvx = -abs(nvx) * 0.6f }
                if (ny < 0f) { ny = 0f; nvy = abs(nvy) * 0.6f } else if (ny > 1f) { ny = 1f; nvy = -abs(nvy) * 0.6f }
                px[i] = nx; py[i] = ny; vx[i] = nvx; vy[i] = nvy
            } else {
                life[i] -= dt
                if (life[i] <= 0f) continue
                // Multi-finger attraction even in Particle/Wave so fingers pull light together
                if (!auto && (mode == 0 || mode == 1)) {
                    for (e in 0 until cnt) {
                        val dx = ex[e] - px[i]; val dy = ey[e] - py[i]
                        val r2 = dx * dx + dy * dy + 0.03f
                        val pull = 0.08f * pw / r2
                        vx[i] += (dx - dy * 0.5f) * pull * h
                        vy[i] += (dy + dx * 0.5f) * pull * h
                    }
                }
                if (mode == 1) {
                    if (eff == 0) vy[i] -= 1.05f * h
                    else if (eff == 1) { val d = exp(-1.5f * h); vx[i] *= d; vy[i] *= d }
                } else if (mode == 4) {
                    vx[i] += (Random.nextFloat() - 0.5f) * 2.5f * h
                    vy[i] += (Random.nextFloat() - 0.5f) * 2.5f * h
                }
                px[i] += vx[i] * h
                py[i] += vy[i] * h
            }
        }
    }

    private fun pushInstance(o: Int, x: Float, y: Float, px0: Float, py0: Float, r: Float, g: Float, b: Float, a: Float, w: Float): Int {
        var idx = o
        out[idx++] = x / aspect * 2f - 1f
        out[idx++] = y * 2f - 1f
        out[idx++] = px0 / aspect * 2f - 1f
        out[idx++] = py0 * 2f - 1f
        out[idx++] = r
        out[idx++] = g
        out[idx++] = b
        out[idx++] = a
        out[idx++] = w
        return idx
    }

    private fun fill(): Int {
        val sym = s.symmetry
        val copies = when (sym) {
            1 -> 2
            2 -> 4
            3 -> 8
            else -> 1
        }
        val maxInstances = MAX / copies
        val n = min(s.count, maxInstances)
        val mode = s.mode
        val eff = s.effect
        val baseW = (if (mode == 4) 0.85f else if (mode == 2) 0.7f else 1.0f) * s.size
        var o = 0
        var m = 0
        val cx = aspect * 0.5f
        val cy = 0.5f

        for (i in 0 until n) {
            val l = life[i]
            if (l <= 0f) continue
            var x = px[i]; var y = py[i]
            var ox = prevX[i]; var oy = prevY[i]
            var h = hue[i]
            val a: Float
            if (mode == 2) {
                val spd = sqrt(vx[i] * vx[i] + vy[i] * vy[i])
                h += spd * 0.25f
                a = (0.35f + min(0.55f, spd * 0.3f))
            } else {
                val age = maxLife[i] - l
                a = min(1f, l * 2.5f) * min(1f, age * 12f)
                if (mode == 0) {
                    val off = sin(phase[i] + age * 7f) * (0.01f + 0.03f * min(age, 1.5f))
                    x += ax[i] * off; y += ay[i] * off
                    ox += ax[i] * off; oy += ay[i] * off
                }
            }
            val k = min(255, ((h - floor(h)) * 255f).toInt()) * 3
            val g = (if (mode == 4) 0.65f else 0.42f) * a
            val cr = lut[k]; val cg = lut[k + 1]; val cb = lut[k + 2]

            o = pushInstance(o, x, y, ox, oy, cr, cg, cb, g, baseW); m++
            if (sym >= 1) {
                o = pushInstance(o, aspect - x, y, aspect - ox, oy, cr, cg, cb, g, baseW); m++
            }
            if (sym >= 2) {
                o = pushInstance(o, x, 1f - y, ox, 1f - oy, cr, cg, cb, g, baseW); m++
                o = pushInstance(o, aspect - x, 1f - y, aspect - ox, 1f - oy, cr, cg, cb, g, baseW); m++
            }
            if (sym >= 3) {
                val dx = x - cx; val dy = y - cy
                val dox = ox - cx; val doy = oy - cy
                o = pushInstance(o, cx + dy, cy + dx, cx + doy, cy + dox, cr, cg, cb, g, baseW); m++
                o = pushInstance(o, cx - dy, cy + dx, cx - doy, cy + dox, cr, cg, cb, g, baseW); m++
                o = pushInstance(o, cx + dy, cy - dx, cx + doy, cy - dox, cr, cg, cb, g, baseW); m++
                o = pushInstance(o, cx - dy, cy - dx, cx - doy, cy - dox, cr, cg, cb, g, baseW); m++
            }
        }
        return m
    }
}
