package com.elmoshy.aefluid.engine

import android.opengl.GLES20.*
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** GPU stable-fluids engine: velocity + dye + pressure, all in half-float framebuffers (ping-pong). */
class FluidRenderer(private val s: FluidSettings) : GLSurfaceView.Renderer {

    /** dx and dy are normalized finger deltas (0..1 of the screen). */
    class Splat(val x: Float, val y: Float, val dx: Float, val dy: Float, val color: FloatArray)

    /** A held finger acting as a force field. attract > 0 pulls in, swirl > 0 spins counterclockwise. */
    class Field(val x: Float, val y: Float, val attract: Float, val swirl: Float, val emit: Boolean, val t: Float)

    @Volatile var fields: Array<Field> = emptyArray()

    private companion object {
        const val SIM_RES = 128
        const val DYE_RES = 512
        const val MAX_PRESSURE_ITERATIONS = 16
        const val MIN_PRESSURE_ITERATIONS = 6
        const val PRESSURE_DECAY = 0.8f
        const val DYE_INTENSITY = 0.15f
        const val STAMP_FLOATS = 7          // x, y, vx, vy, r, g, b
        const val MAX_STAMPS = 256
        const val MIN_STEP = 0.012f         // never simulate more than ~80 steps per second
        const val MAX_DT = 1f / 30f
    }

    private val inputs = ConcurrentLinkedQueue<Splat>()
    private val queuedInputs = AtomicInteger(0)
    private val maxQueuedInputs = 96
    private val maxSplatsPerFrame = 32
    private var accumulator = 0f

    fun addSplat(sp: Splat) {
        if (!sp.x.isFinite() || !sp.y.isFinite() || !sp.dx.isFinite() || !sp.dy.isFinite() ||
            sp.color.size < 3 || sp.color.take(3).any { !it.isFinite() }) return
        while (queuedInputs.get() >= maxQueuedInputs) {
            if (inputs.poll() != null) queuedInputs.decrementAndGet() else break
        }
        inputs.offer(sp)
        queuedInputs.incrementAndGet()
    }

    private fun pollInput(): Splat? {
        val item = inputs.poll() ?: return null
        queuedInputs.decrementAndGet()
        return item
    }

    @Volatile private var clearFlag = false
    fun clear() { clearFlag = true }

    // ---- splat batch (GL thread only) ----
    private val stamps = FloatArray(MAX_STAMPS * STAMP_FLOATS)
    private var stampCount = 0

    private fun pushStamp(x: Float, y: Float, vx: Float, vy: Float, r: Float, g: Float, b: Float) {
        if (stampCount >= MAX_STAMPS) return
        val o = stampCount * STAMP_FLOATS
        stamps[o] = x; stamps[o + 1] = y; stamps[o + 2] = vx; stamps[o + 3] = vy
        stamps[o + 4] = r; stamps[o + 5] = g; stamps[o + 6] = b
        stampCount++
    }

    /** Queues a splat and its mirror images. Mirrored copies reflect the velocity too, so the flow stays coherent. */
    private fun addStamp(x: Float, y: Float, vx: Float, vy: Float, color: FloatArray) {
        val r = color[0]; val g = color[1]; val b = color[2]
        pushStamp(x, y, vx, vy, r, g, b)
        val mode = s.symmetry
        if (mode <= 0) return
        val onAxisX = abs(x - 0.5f) < 0.002f
        val onAxisY = abs(y - 0.5f) < 0.002f
        if (!onAxisX) pushStamp(1f - x, y, -vx, vy, r, g, b)
        if (mode >= 2) {
            if (!onAxisY) pushStamp(x, 1f - y, vx, -vy, r, g, b)
            if (!onAxisX && !onAxisY) pushStamp(1f - x, 1f - y, -vx, -vy, r, g, b)
        }
    }

    /**
     * Draws every queued splat straight into the live velocity and dye textures with additive blending.
     * Each splat is clipped to a small scissor box around it, so cost no longer depends on screen size,
     * and nothing is copied or swapped. This is what keeps Mirror and Four-way smooth.
     */
    private fun flushStamps() {
        if (stampCount == 0) return
        val a = aspect()
        val base = s.splatSize / 100f
        val radius = if (a > 1f) base * a else base
        val reach = sqrt(7f * radius).coerceAtMost(1.5f)   // exp(-7) is about 0.001, invisible beyond this
        splatP.use()
        splatP.f1("aspectRatio", a)
        splatP.f1("radius", radius)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE)
        glEnable(GL_SCISSOR_TEST)
        drawStamps(velocity.read, true, reach / a, reach)
        drawStamps(dye.read, false, reach / a, reach)
        glDisable(GL_SCISSOR_TEST)
        glDisable(GL_BLEND)
        stampCount = 0
    }

    private fun drawStamps(target: Fbo, velocityPass: Boolean, reachX: Float, reachY: Float) {
        glBindFramebuffer(GL_FRAMEBUFFER, target.fbo)
        glViewport(0, 0, target.w, target.h)
        for (i in 0 until stampCount) {
            val o = i * STAMP_FLOATS
            val x = stamps[o]
            val y = stamps[o + 1]
            val x0 = floor((x - reachX) * target.w).toInt().coerceAtLeast(0)
            val x1 = ceil((x + reachX) * target.w).toInt().coerceAtMost(target.w)
            val y0 = floor((y - reachY) * target.h).toInt().coerceAtLeast(0)
            val y1 = ceil((y + reachY) * target.h).toInt().coerceAtMost(target.h)
            if (x1 <= x0 || y1 <= y0) continue
            glScissor(x0, y0, x1 - x0, y1 - y0)
            splatP.f2("point", x, y)
            if (velocityPass) {
                splatP.f3("color", stamps[o + 2], stamps[o + 3], 0f)
            } else {
                splatP.f3("color", stamps[o + 4] * DYE_INTENSITY, stamps[o + 5] * DYE_INTENSITY, stamps[o + 6] * DYE_INTENSITY)
            }
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        }
    }

    private var autoTimer = 0f
    private var autoT = Random.nextFloat()

    /** Gentle ambient motion so presets stay alive without touch. */
    private fun autoFlow(dt: Float) {
        if (s.auto <= 0f) return
        autoTimer += dt * s.auto
        if (autoTimer < 0.6f) return
        autoTimer = 0f
        autoT += 0.07f
        val c = s.palette.at(autoT)
        addStamp(Random.nextFloat(), Random.nextFloat(),
            (Random.nextFloat() - 0.5f) * s.force * 0.3f, (Random.nextFloat() - 0.5f) * s.force * 0.3f,
            floatArrayOf(c[0] * 3f, c[1] * 3f, c[2] * 3f))
    }

    private var emitTimer = 0f

    /** Vortex and Repel drip a little color at the finger so there is something to move. */
    private fun emitFields(dt: Float) {
        val fs = fields
        if (fs.isEmpty()) return
        emitTimer += dt
        if (emitTimer < 0.04f) return
        emitTimer = 0f
        for (f in fs) {
            if (!f.emit) continue
            val c = s.palette.at(f.t)
            addStamp(f.x, f.y, 0f, 0f, floatArrayOf(c[0] * 2f, c[1] * 2f, c[2] * 2f))
        }
    }

    private val fieldData = FloatArray(16)

    /** Black hole, repel, vortex and tilt gravity: one extra pass over the velocity field. */
    private fun applyFields(dt: Float) {
        val fs = fields
        val n = min(fs.size, 4)
        val tilt = s.tilt
        if (n == 0 && tilt <= 0.001f) return
        val power = 900f * s.toolPower
        for (i in 0 until n) {
            val f = fs[i]
            fieldData[i * 4] = f.x; fieldData[i * 4 + 1] = f.y
            fieldData[i * 4 + 2] = f.attract * power; fieldData[i * 4 + 3] = f.swirl * power
        }
        fieldP.use()
        fieldP.tex("uVelocity", velocity.read, 0)
        fieldP.f1("dt", dt); fieldP.f1("aspect", aspect()); fieldP.f1("radius", 0.014f * s.toolReach)
        fieldP.f2("gravity", s.gx * tilt * 1500f, s.gy * tilt * 1500f)
        fieldP.i1("count", n)
        fieldP.v4("fields", fieldData, 4)
        blit(velocity.write); velocity.swap()
    }

    private var width = 1
    private var height = 1
    private var ready = false
    private var lastNanos = 0L

    // Auto quality: if frames run slow the pressure solver gets fewer iterations (never back up in the same session).
    private var frames = 0
    private var frameEma = 0.0167f
    private var pressureIterations = MAX_PRESSURE_ITERATIONS

    private fun governor(rawDt: Float) {
        frames++
        if (frames < 90) return   // warm-up: shader compile and first allocations
        frameEma += (rawDt - frameEma) * 0.04f
        if (frames % 45 == 0 && frameEma > 0.026f && pressureIterations > MIN_PRESSURE_ITERATIONS) {
            pressureIterations -= 2
        }
    }

    private lateinit var clearP: Program
    private lateinit var splatP: Program
    private lateinit var advectP: Program
    private lateinit var divP: Program
    private lateinit var curlP: Program
    private lateinit var vortP: Program
    private lateinit var pressP: Program
    private lateinit var gradP: Program
    private lateinit var displayP: Program
    private lateinit var fieldP: Program

    private lateinit var dye: DoubleFbo
    private lateinit var velocity: DoubleFbo
    private lateinit var pressure: DoubleFbo
    private lateinit var divergence: Fbo
    private lateinit var curl: Fbo

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val fb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(quad).position(0)
        val vbo = IntArray(1)
        glGenBuffers(1, vbo, 0)
        glBindBuffer(GL_ARRAY_BUFFER, vbo[0])
        glBufferData(GL_ARRAY_BUFFER, quad.size * 4, fb, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)

        val v = Shaders.VERTEX
        clearP = Program(v, Shaders.CLEAR);       splatP = Program(v, Shaders.SPLAT)
        advectP = Program(v, Shaders.ADVECTION);  divP = Program(v, Shaders.DIVERGENCE)
        curlP = Program(v, Shaders.CURL);         vortP = Program(v, Shaders.VORTICITY)
        pressP = Program(v, Shaders.PRESSURE);    gradP = Program(v, Shaders.GRADIENT)
        displayP = Program(v, Shaders.DISPLAY)
        fieldP = Program(v, Shaders.FIELD)
        glDisable(GL_BLEND)
        glDisable(GL_DEPTH_TEST)
        glDisable(GL_SCISSOR_TEST)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1); height = h.coerceAtLeast(1)
        if (ready) { dye.release(); velocity.release(); pressure.release(); divergence.release(); curl.release() }
        val sim = resolution(SIM_RES)
        val dyeRes = resolution(DYE_RES)
        dye = DoubleFbo(dyeRes[0], dyeRes[1], GL_LINEAR)
        velocity = DoubleFbo(sim[0], sim[1], GL_LINEAR)
        pressure = DoubleFbo(sim[0], sim[1], GL_NEAREST)
        divergence = Fbo(sim[0], sim[1], GL_NEAREST)
        curl = Fbo(sim[0], sim[1], GL_NEAREST)
        ready = true
        lastNanos = 0L
        accumulator = 0f
        stampCount = 0
        frames = 0
        frameEma = 0.0167f
        // Opening burst so the screen is alive from the first frame.
        repeat(6) {
            val c = s.palette.at(Random.nextFloat())
            addStamp(Random.nextFloat(), Random.nextFloat(),
                1000f * (Random.nextFloat() - 0.5f), 1000f * (Random.nextFloat() - 0.5f),
                floatArrayOf(c[0] * 10f, c[1] * 10f, c[2] * 10f))
        }
        flushStamps()
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!ready) return
        val now = System.nanoTime()
        val rawDt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = now
        governor(rawDt)

        if (clearFlag) {
            clearFlag = false
            dye.clear(); velocity.clear(); pressure.clear(); divergence.clear(); curl.clear()
            accumulator = 0f
            stampCount = 0
        }
        if (s.paused) {
            inputs.clear()
            queuedInputs.set(0)
            accumulator = 0f
            stampCount = 0
        } else {
            var n = 0
            while (n < maxSplatsPerFrame) {
                val sp = pollInput() ?: break
                addStamp(sp.x.coerceIn(0f, 1f), sp.y.coerceIn(0f, 1f),
                    correctX(sp.dx.coerceIn(-1f, 1f)) * s.force,
                    correctY(sp.dy.coerceIn(-1f, 1f)) * s.force,
                    floatArrayOf(sp.color[0].coerceIn(0f, 20f), sp.color[1].coerceIn(0f, 20f), sp.color[2].coerceIn(0f, 20f)))
                n++
            }
            // One simulation step per frame at most. On a slow GPU the step just gets a bigger dt
            // instead of piling up extra steps (the old catch-up loop made slow devices even slower).
            accumulator += min(rawDt, MAX_DT * 2f)
            if (accumulator >= MIN_STEP) {
                val dt = min(accumulator, MAX_DT)
                accumulator = 0f
                autoFlow(dt)
                emitFields(dt)
                flushStamps()
                step(dt)
            } else {
                flushStamps()
            }
        }
        displayP.use()
        displayP.f1("glow", s.glow)
        displayP.tex("uTexture", dye.read, 0)
        blit(null)
    }

    private fun aspect() = width.toFloat() / height
    private fun correctX(d: Float) = if (aspect() < 1f) d * aspect() else d
    private fun correctY(d: Float) = if (aspect() > 1f) d / aspect() else d

    private fun resolution(base: Int): IntArray {
        var a = aspect()
        if (a < 1f) a = 1f / a
        val hi = (base * a).roundToInt()
        return if (width > height) intArrayOf(hi, base) else intArrayOf(base, hi)
    }

    private fun blit(target: Fbo?) {
        if (target == null) {
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            glViewport(0, 0, width, height)
        } else {
            glBindFramebuffer(GL_FRAMEBUFFER, target.fbo)
            glViewport(0, 0, target.w, target.h)
        }
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun step(dt: Float) {
        applyFields(dt)
        val tx = velocity.read.texelX
        val ty = velocity.read.texelY

        curlP.use(); curlP.f2("texelSize", tx, ty)
        curlP.tex("uVelocity", velocity.read, 0)
        blit(curl)

        vortP.use(); vortP.f2("texelSize", tx, ty)
        vortP.tex("uVelocity", velocity.read, 0); vortP.tex("uCurl", curl, 1)
        vortP.f1("curl", s.curl); vortP.f1("dt", dt)
        blit(velocity.write); velocity.swap()

        divP.use(); divP.f2("texelSize", tx, ty)
        divP.tex("uVelocity", velocity.read, 0)
        blit(divergence)

        clearP.use()
        clearP.tex("uTexture", pressure.read, 0); clearP.f1("value", PRESSURE_DECAY)
        blit(pressure.write); pressure.swap()

        pressP.use(); pressP.f2("texelSize", tx, ty)
        pressP.tex("uDivergence", divergence, 0)
        repeat(pressureIterations) {
            pressP.tex("uPressure", pressure.read, 1)
            blit(pressure.write); pressure.swap()
        }

        gradP.use(); gradP.f2("texelSize", tx, ty)
        gradP.tex("uPressure", pressure.read, 0); gradP.tex("uVelocity", velocity.read, 1)
        blit(velocity.write); velocity.swap()

        advectP.use(); advectP.f2("texelSize", tx, ty); advectP.f1("dt", dt)
        advectP.tex("uVelocity", velocity.read, 0); advectP.tex("uSource", velocity.read, 1)
        advectP.f1("dissipation", s.viscosity)
        blit(velocity.write); velocity.swap()

        advectP.tex("uVelocity", velocity.read, 0); advectP.tex("uSource", dye.read, 1)
        advectP.f1("dissipation", s.dyeFade)
        blit(dye.write); dye.swap()
    }
}
