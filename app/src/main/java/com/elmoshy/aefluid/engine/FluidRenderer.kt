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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** GPU stable-fluids engine: velocity + dye + pressure, all in half-float framebuffers (ping-pong). */
class FluidRenderer(private val s: FluidSettings) : GLSurfaceView.Renderer {

    /** dx and dy are normalized finger deltas (0..1 of the screen). */
    class Splat(val x: Float, val y: Float, val dx: Float, val dy: Float, val color: FloatArray)

    private companion object {
        const val SIM_RES = 128
        const val DYE_RES = 768
        const val PRESSURE_ITERATIONS = 20
        const val PRESSURE_DECAY = 0.8f
        const val DYE_INTENSITY = 0.15f
    }

    private val inputs = ConcurrentLinkedQueue<Splat>()
    private val queuedInputs = AtomicInteger(0)
    private val maxQueuedInputs = 192
    private val maxSplatsPerFrame = 64
    private val fixedStep = 1f / 60f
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

    private var autoTimer = 0f
    private var autoT = Random.nextFloat()

    /** Gentle ambient motion so presets stay alive without touch. */
    private fun autoFlow(dt: Float) {
        if (s.auto <= 0f) return
        autoTimer += dt * s.auto
        if (autoTimer < 0.6f) return
        autoTimer = 0f
        autoT += 0.07f
        val c = s.palette.at(autoT).map { it * 3f }.toFloatArray()
        applySplat(Random.nextFloat(), Random.nextFloat(),
            (Random.nextFloat() - 0.5f) * s.force * 0.3f, (Random.nextFloat() - 0.5f) * s.force * 0.3f, c)
    }

    private var width = 1
    private var height = 1
    private var ready = false
    private var lastNanos = 0L

    private lateinit var clearP: Program
    private lateinit var splatP: Program
    private lateinit var advectP: Program
    private lateinit var divP: Program
    private lateinit var curlP: Program
    private lateinit var vortP: Program
    private lateinit var pressP: Program
    private lateinit var gradP: Program
    private lateinit var displayP: Program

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
        glDisable(GL_BLEND)
        glDisable(GL_DEPTH_TEST)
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
        // Opening burst so the screen is alive from the first frame.
        repeat(6) {
            val c = s.palette.at(Random.nextFloat()).map { it * 10f }.toFloatArray()
            applySplat(Random.nextFloat(), Random.nextFloat(),
                1000f * (Random.nextFloat() - 0.5f), 1000f * (Random.nextFloat() - 0.5f), c)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!ready) return
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.016f else min((now - lastNanos) / 1e9f, 0.05f)
        lastNanos = now

        if (clearFlag) {
            clearFlag = false
            dye.clear(); velocity.clear(); pressure.clear(); divergence.clear(); curl.clear()
            accumulator = 0f
        }
        if (s.paused) {
            inputs.clear()
            queuedInputs.set(0)
            accumulator = 0f
        } else {
            repeat(maxSplatsPerFrame) {
                val sp = pollInput() ?: return@repeat
                applySplat(sp.x.coerceIn(0f, 1f), sp.y.coerceIn(0f, 1f),
                    correctX(sp.dx.coerceIn(-1f, 1f)) * s.force,
                    correctY(sp.dy.coerceIn(-1f, 1f)) * s.force,
                    floatArrayOf(sp.color[0].coerceIn(0f, 20f), sp.color[1].coerceIn(0f, 20f), sp.color[2].coerceIn(0f, 20f)))
            }
            // Fixed simulation steps keep the solver consistent across 30/60/90/120 Hz displays.
            accumulator = (accumulator + dt.coerceIn(0f, 0.05f)).coerceAtMost(fixedStep * 3f)
            var steps = 0
            while (accumulator >= fixedStep && steps < 3) {
                autoFlow(fixedStep)
                step(fixedStep)
                accumulator -= fixedStep
                steps++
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

    private fun applySplat(x: Float, y: Float, vx: Float, vy: Float, color: FloatArray) {
        // Mirror the complete impulse, including the reflected velocity direction.
        val points = when (s.symmetry.coerceIn(0, 2)) {
            1 -> listOf(Triple(x, y, 0))
            2 -> listOf(Triple(x, y, 0), Triple(1f - x, y, 1),
                Triple(x, 1f - y, 2), Triple(1f - x, 1f - y, 3))
            else -> listOf(Triple(x, y, 0))
        }
        val mirrored = if (s.symmetry == 1) listOf(Triple(x, y, 0), Triple(1f - x, y, 1)) else points
        val unique = mirrored.distinctBy { (it.first * 100000f).toInt() to (it.second * 100000f).toInt() }
        unique.forEach { (px, py, mirror) ->
            val reflectedX = mirror == 1 || mirror == 3
            val reflectedY = mirror == 2 || mirror == 3
            applySplatSingle(px, py, if (reflectedX) -vx else vx, if (reflectedY) -vy else vy, color)
        }
    }

    private fun applySplatSingle(x: Float, y: Float, vx: Float, vy: Float, color: FloatArray) {
        val a = aspect()
        val base = s.splatSize / 100f
        val radius = if (a > 1f) base * a else base
        splatP.use()
        splatP.f1("aspectRatio", a)
        splatP.f2("point", x, y)
        splatP.f1("radius", radius)

        splatP.tex("uTarget", velocity.read, 0)
        splatP.f3("color", vx, vy, 0f)
        blit(velocity.write); velocity.swap()

        splatP.tex("uTarget", dye.read, 0)
        splatP.f3("color", color[0] * DYE_INTENSITY, color[1] * DYE_INTENSITY, color[2] * DYE_INTENSITY)
        blit(dye.write); dye.swap()
    }

    private fun step(dt: Float) {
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
        repeat(PRESSURE_ITERATIONS) {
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
