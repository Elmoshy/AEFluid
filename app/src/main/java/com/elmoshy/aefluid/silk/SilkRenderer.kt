package com.elmoshy.aefluid.silk

import android.graphics.Color
import android.opengl.GLES20.*
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import com.elmoshy.aefluid.engine.Fbo
import com.elmoshy.aefluid.engine.Palette
import com.elmoshy.aefluid.engine.Program
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Silk world. The finger path is smoothed with a Catmull-Rom curve and printed as a dense row of soft round stamps,
 * so lines are smooth, bead free and independent of finger speed. Every stamp is drawn once per symmetry copy
 * (instanced) into a float buffer that stores color PHASE instead of color, so the whole drawing can be re-colored
 * from the palette every frame (color cycle). Nothing fades or flows. Extras: web lines between close threads,
 * display spin, and random lightning bolts that flash out of the lines.
 * World units: x in 0..aspect, y in 0..1 (bottom up).
 */
class SilkRenderer(private val s: SilkSettings) : GLSurfaceView.Renderer {

    private class Evt(val id: Int, val type: Int, val x: Float, val y: Float)   // type 0 down, 1 move, 2 up

    private class Path(val id: Int, var t: Float) {
        val x = FloatArray(4)
        val y = FloatArray(4)
        var n = 0
        var sinceNode = 0f
        var nodeIdx = 0
        fun push(px: Float, py: Float) {
            if (n == 4) { for (i in 0 until 3) { x[i] = x[i + 1]; y[i] = y[i + 1] }; n = 3 }
            x[n] = px; y[n] = py; n++
        }
    }

    private class Bolt(val pts: FloatArray, var age: Float, val life: Float, val hue: Float)

    private val queue = ConcurrentLinkedQueue<Evt>()
    fun pointer(id: Int, type: Int, x: Float, y: Float) { if (queue.size < 6000) queue.add(Evt(id, type, x, y)) }

    @Volatile private var clearFlag = false
    fun clear() { clearFlag = true }

    private companion object {
        const val MAXSTAMP = 16000
        const val MAXNODES = 2500
        const val NODE_SPACING = 0.018f
        const val COLOR_RATE = 2.0f
        const val TWO_PI = 6.2831855f
    }

    // ---- GL ----
    private var width = 1
    private var height = 1
    private var aspect = 1f
    private var accum: Fbo? = null
    private var span = 1f          // side of the square ink buffer in world units (screen diagonal)
    private var pxPerWorld = 1f    // ink buffer pixels per world unit
    private lateinit var stampP: Program
    private lateinit var boltP: Program
    private lateinit var showP: Program
    private var quadVbo = 0
    private var stampVbo = 0
    private var maxPoint = 64f
    private val vb = ByteBuffer.allocateDirect(MAXSTAMP * 16).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private val strokeBuf = FloatArray(MAXSTAMP * 4)
    private val webBuf = FloatArray(MAXSTAMP * 4)
    private val boltBuf = FloatArray(MAXSTAMP * 4)
    private var sCount = 0
    private var wCount = 0
    private var bCount = 0

    private val palArr = FloatArray(24)
    private var palN = 3
    private var palFor: Palette? = null

    // ---- animation ----
    private var last = 0L
    private var cyclePhase = 0f
    private var theta = 0f
    private var boltAcc = 0f

    // ---- per frame sizes ----
    private var rad = 0.003f
    private var strokePx = 8f
    private var spacing = 0.001f
    private var baseAmp = 0.15f
    private var webPx = 3f
    private var webSpacing = 0.0004f
    private var boltPx = 4f
    private val boltSpacing = 0.0009f

    // ---- symmetry copies: cos, sin, mirror ----
    private val copyData = FloatArray(32 * 3)
    private var copyCount = 1

    // ---- paths, nodes, bolts ----
    private val paths = HashMap<Int, Path>()
    private var nextPathId = 1
    private val nx = FloatArray(MAXNODES)
    private val ny = FloatArray(MAXNODES)
    private val nth = FloatArray(MAXNODES)
    private val npath = IntArray(MAXNODES)
    private val nidx = IntArray(MAXNODES)
    private var head = 0
    private var total = 0
    private val bolts = ArrayList<Bolt>()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        stampP = Program(SilkShaders.STAMP_VERT, SilkShaders.STAMP_FRAG)
        boltP = Program(SilkShaders.STAMP_VERT, SilkShaders.BOLT_FRAG)
        showP = Program(com.elmoshy.aefluid.engine.Shaders.VERTEX, SilkShaders.DISPLAY)
        val ids = IntArray(2)
        glGenBuffers(2, ids, 0)
        quadVbo = ids[0]; stampVbo = ids[1]
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        qb.put(quad).position(0)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glBufferData(GL_ARRAY_BUFFER, quad.size * 4, qb, GL_STATIC_DRAW)
        glBindBuffer(GL_ARRAY_BUFFER, stampVbo)
        glBufferData(GL_ARRAY_BUFFER, MAXSTAMP * 16, null, GL_DYNAMIC_DRAW)
        val range = FloatArray(2)
        glGetFloatv(GL_ALIASED_POINT_SIZE_RANGE, range, 0)
        maxPoint = if (range[1] >= 8f) range[1] else 64f
        glDisable(GL_DEPTH_TEST)
        palFor = null
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        aspect = w.toFloat() / h
        accum?.release()
        span = hypot(aspect, 1f)
        val side = min(2048, ceil(span * h).toInt()).coerceAtLeast(256)
        pxPerWorld = side / span
        accum = Fbo(side, side, GL_LINEAR)
        last = 0L
        total = 0; head = 0
        bolts.clear()
        paths.clear()
    }

    override fun onDrawFrame(gl: GL10?) {
        val acc = accum ?: return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else min((now - last) / 1e9f, 0.05f)
        last = now

        if (!s.paused) {
            cyclePhase = (cyclePhase + dt * s.cycle * 0.1f) % 1f
            theta = (theta + dt * s.spin * 0.35f) % TWO_PI
        }
        if (s.palette !== palFor) uploadPalette()
        if (clearFlag) {
            clearFlag = false
            glBindFramebuffer(GL_FRAMEBUFFER, acc.fbo)
            glViewport(0, 0, acc.w, acc.h)
            glClearColor(0f, 0f, 0f, 0f)
            glClear(GL_COLOR_BUFFER_BIT)
            total = 0; head = 0
            bolts.clear()
        }

        buildCopies()
        computeSizes()
        sCount = 0; wCount = 0; bCount = 0
        while (true) {
            val e = queue.poll() ?: break
            handle(e)
        }
        updateBolts(dt)

        // 1. ink into the accumulation buffer
        glBindFramebuffer(GL_FRAMEBUFFER, acc.fbo)
        glViewport(0, 0, acc.w, acc.h)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE)
        stampP.use()
        stampUniforms(stampP, cos(theta), sin(theta), span * 0.5f, span * 0.5f)
        if (sCount > 0) { stampP.f1("uSizePx", strokePx); drawStamps(strokeBuf, sCount) }
        if (wCount > 0) { stampP.f1("uSizePx", webPx); drawStamps(webBuf, wCount) }
        glDisable(GL_BLEND)

        // 2. show it, re-colored from the palette, rotated by the spin
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        showP.use()
        showP.tex("uTexture", acc, 0)
        showP.f1("uAspect", aspect); showP.f1("uSpan", span); showP.f1("uTheta", theta); showP.f1("uPhase", cyclePhase); showP.f1("uGlow", s.glow)
        drawQuad()

        // 3. lightning flashes on top, never stored
        if (bCount > 0) {
            glEnable(GL_BLEND)
            glBlendFunc(GL_ONE, GL_ONE)
            boltP.use()
            stampUniforms(boltP, 1f, 0f, aspect * 0.5f, 0.5f)   // bolts are drawn straight onto the screen
            boltP.f1("uSizePx", boltPx); boltP.f1("uPhase", cyclePhase)
            drawStamps(boltBuf, bCount)
            glDisable(GL_BLEND)
        }
    }

    // ---------------- drawing helpers ----------------
    private fun drawQuad() {
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawStamps(buf: FloatArray, n: Int) {
        glBindBuffer(GL_ARRAY_BUFFER, stampVbo)
        vb.position(0)
        vb.put(buf, 0, n * 4)
        vb.position(0)
        glBufferSubData(GL_ARRAY_BUFFER, 0, n * 16, vb)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 4, GL_FLOAT, false, 16, 0)
        glDrawArraysInstanced(GL_POINTS, 0, n, copyCount)
    }

    private fun stampUniforms(p: Program, rc: Float, rs: Float, hx: Float, hy: Float) {
        p.f2("uCenter", aspect * 0.5f, 0.5f)
        p.f2("uHalf", hx, hy)
        p.f2("uRot", rc, rs)
        p.v3("uCopy", copyData, copyCount)
        if (p === boltP) { p.v3("uPal", palArr, 8); p.i1("uPalN", palN) }
    }

    private fun uploadPalette() {
        val p = s.palette
        val stops = if (p.stops.size > 8) p.stops.subList(0, 8) else p.stops
        palN = stops.size.coerceAtLeast(1)
        java.util.Arrays.fill(palArr, 0f)
        for (i in 0 until palN) {
            val c = stops[i]
            palArr[i * 3] = Color.red(c) / 255f; palArr[i * 3 + 1] = Color.green(c) / 255f; palArr[i * 3 + 2] = Color.blue(c) / 255f
        }
        showP.use(); showP.v3("uPal", palArr, 8); showP.i1("uPalN", palN)
        palFor = p
    }

    private fun buildCopies() {
        val n = s.folds.coerceIn(1, 16)
        val m = if (s.mirror) 2 else 1
        var i = 0
        for (k in 0 until n) {
            val ang = k * TWO_PI / n
            val c = cos(ang)
            val sn = sin(ang)
            for (mm in 0 until m) {
                copyData[i * 3] = c; copyData[i * 3 + 1] = sn; copyData[i * 3 + 2] = mm.toFloat()
                i++
            }
        }
        copyCount = i
    }

    private fun computeSizes() {
        val maxRad = maxPoint / (2f * 1.15f * pxPerWorld)
        rad = min(0.0030f * s.brush, maxRad)
        strokePx = 2f * rad * pxPerWorld * 1.15f
        spacing = max(0.28f * rad, 0.0004f)
        baseAmp = s.intensity * 0.25f
        val webRad = min(0.0011f * (0.7f + 0.3f * s.brush), maxRad)
        webPx = max(2f, 2f * webRad * pxPerWorld * 1.1f)
        webSpacing = max(0.35f * webRad, 0.0003f)
        boltPx = max(3f, 2f * 0.0016f * height * 1.1f)
    }

    private fun addStroke(x: Float, y: Float, t: Float, a: Float) {
        if (sCount >= MAXSTAMP) return
        val o = sCount * 4
        strokeBuf[o] = x; strokeBuf[o + 1] = y; strokeBuf[o + 2] = t; strokeBuf[o + 3] = a
        sCount++
    }

    private fun addWeb(x: Float, y: Float, t: Float, a: Float) {
        if (wCount >= MAXSTAMP) return
        val o = wCount * 4
        webBuf[o] = x; webBuf[o + 1] = y; webBuf[o + 2] = t; webBuf[o + 3] = a
        wCount++
    }

    private fun addBolt(x: Float, y: Float, t: Float, a: Float) {
        if (bCount >= MAXSTAMP) return
        val o = bCount * 4
        boltBuf[o] = x; boltBuf[o + 1] = y; boltBuf[o + 2] = t; boltBuf[o + 3] = a
        bCount++
    }

    // ---------------- strokes ----------------
    private fun handle(e: Evt) {
        when (e.type) {
            0 -> {
                val x = e.x * aspect
                val y = e.y
                val p = Path(nextPathId++, Random.nextFloat())
                paths[e.id] = p
                p.push(x, y); p.push(x, y)
                addStroke(x, y, p.t, baseAmp * 3f)   // a tap leaves a soft dot
                addNode(p, x, y)
            }
            1 -> {
                val p = paths[e.id] ?: return
                p.push(e.x * aspect, e.y)
                if (p.n == 4) curve(p)
            }
            else -> {
                val p = paths.remove(e.id) ?: return
                val lx = p.x[p.n - 1]
                val ly = p.y[p.n - 1]
                p.push(lx, ly); if (p.n == 4) curve(p)
                p.push(lx, ly); if (p.n == 4) curve(p)
            }
        }
    }

    /** Prints the Catmull-Rom curve between points 1 and 2 as evenly spaced stamps. */
    private fun curve(p: Path) {
        val x0 = p.x[0]; val y0 = p.y[0]; val x1 = p.x[1]; val y1 = p.y[1]
        val x2 = p.x[2]; val y2 = p.y[2]; val x3 = p.x[3]; val y3 = p.y[3]
        val chord = hypot(x2 - x1, y2 - y1)
        if (chord < 1e-6f) return
        val n = ceil(chord / spacing).toInt().coerceIn(1, 240)
        val step = chord / n
        val amp = baseAmp * (step / spacing)
        for (i in 1..n) {
            val u = i / n.toFloat()
            val u2 = u * u
            val u3 = u2 * u
            val x = 0.5f * ((2f * x1) + (-x0 + x2) * u + (2f * x0 - 5f * x1 + 4f * x2 - x3) * u2 + (-x0 + 3f * x1 - 3f * x2 + x3) * u3)
            val y = 0.5f * ((2f * y1) + (-y0 + y2) * u + (2f * y0 - 5f * y1 + 4f * y2 - y3) * u2 + (-y0 + 3f * y1 - 3f * y2 + y3) * u3)
            p.t += step * COLOR_RATE
            addStroke(x, y, p.t, amp)
            p.sinceNode += step
            if (p.sinceNode >= NODE_SPACING) { p.sinceNode = 0f; addNode(p, x, y) }
        }
    }

    // ---------------- nodes and web ----------------
    private fun addNode(p: Path, x: Float, y: Float) {
        val slot = head
        nx[slot] = x; ny[slot] = y; nth[slot] = theta; npath[slot] = p.id; nidx[slot] = p.nodeIdx
        val myIdx = p.nodeIdx
        p.nodeIdx++
        head = (head + 1) % MAXNODES
        total++
        if (s.web > 0.001f) link(p.id, myIdx, x, y, p.t)
    }

    /** Joins a new node to the nearest older nodes of other threads (or far along its own), including symmetric copies. */
    private fun link(pid: Int, idx: Int, x: Float, y: Float, t: Float) {
        val reach = 0.03f + 0.12f * s.web
        val reach2 = reach * reach
        val fill = min(total, MAXNODES)
        val cx = aspect * 0.5f
        val cy = 0.5f
        val bestD = floatArrayOf(reach2, reach2, reach2)
        val bestX = FloatArray(3)
        val bestY = FloatArray(3)

        fun offer(px: Float, py: Float) {
            val dx = px - x
            val dy = py - y
            val d2 = dx * dx + dy * dy
            if (d2 >= bestD[2]) return
            var k = 2
            while (k > 0 && d2 < bestD[k - 1]) {
                bestD[k] = bestD[k - 1]; bestX[k] = bestX[k - 1]; bestY[k] = bestY[k - 1]; k--
            }
            bestD[k] = d2; bestX[k] = px; bestY[k] = py
        }

        val rotating = s.spin != 0f
        for (k in 1 until fill) {   // k = 0 is the node just added
            val slot = ((head - 1 - k) % MAXNODES + MAXNODES) % MAXNODES
            var bx = nx[slot]
            var by = ny[slot]
            val d = theta - nth[slot]
            if (d != 0f) {   // bring the older node into the current drawing frame
                val c = cos(d)
                val sn = sin(d)
                val rx = bx - cx
                val ry = by - cy
                bx = cx + rx * c - ry * sn
                by = cy + rx * sn + ry * c
            }
            if (!(npath[slot] == pid && idx - nidx[slot] < 14)) {
                if (kotlin.math.abs(bx - x) < reach && kotlin.math.abs(by - y) < reach) offer(bx, by)
            }
            if (copyCount > 1 && k < 400) {   // symmetric copies of that node (rotations only while spinning)
                for (j in 1 until copyCount) {
                    val mirror = copyData[j * 3 + 2] > 0.5f
                    if (rotating && mirror) continue
                    val cc = copyData[j * 3]
                    val cs = copyData[j * 3 + 1]
                    val px = bx - cx
                    var py = by - cy
                    if (mirror) py = -py
                    offer(cx + px * cc - py * cs, cy + px * cs + py * cc)
                }
            }
        }

        val webAmp = s.intensity * 0.16f
        for (i in 0 until 3) {
            if (bestD[i] >= reach2) break
            val ex = bestX[i]
            val ey = bestY[i]
            val len = sqrt(bestD[i])
            val strength = (1f - len / reach).pow(0.8f)
            val n = ceil(len / webSpacing).toInt().coerceIn(1, 160)
            val step = len / n
            val amp = webAmp * strength * (step / webSpacing)
            for (q in 0..n) {
                val u = q / n.toFloat()
                addWeb(x + (ex - x) * u, y + (ey - y) * u, t, amp)
            }
        }
    }

    // ---------------- lightning ----------------
    private fun updateBolts(dt: Float) {
        if (!s.paused && s.lightning > 0.001f) {
            boltAcc += dt * s.lightning * 3f
            while (boltAcc >= 1f) {
                boltAcc -= 1f
                if (bolts.size < 6) spawnBolt()
            }
        }
        val iter = bolts.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            if (!s.paused) b.age += dt
            if (b.age >= b.life) { iter.remove(); continue }
            emitBolt(b)
        }
    }

    private fun spawnBolt() {
        val fill = min(total, MAXNODES)
        if (fill == 0) return
        val slot = ((head - 1 - Random.nextInt(fill)) % MAXNODES + MAXNODES) % MAXNODES
        val cx = aspect * 0.5f
        val cy = 0.5f
        var px = nx[slot]
        var py = ny[slot]
        val d = theta - nth[slot]
        if (d != 0f) {
            val c = cos(d)
            val sn = sin(d)
            val rx = px - cx
            val ry = py - cy
            px = cx + rx * c - ry * sn
            py = cy + rx * sn + ry * c
        }
        val segs = 9
        val len = 0.05f + 0.10f * Random.nextFloat()
        val step = len / segs
        var dir = Random.nextFloat() * TWO_PI
        val pts = FloatArray((segs + 1) * 2)
        pts[0] = px; pts[1] = py
        for (i in 1..segs) {
            dir += (Random.nextFloat() - 0.5f) * 1.1f
            px += cos(dir) * step
            py += sin(dir) * step
            pts[i * 2] = px; pts[i * 2 + 1] = py
        }
        bolts.add(Bolt(pts, 0f, 0.18f + 0.2f * Random.nextFloat(), Random.nextFloat()))
    }

    private fun emitBolt(b: Bolt) {
        val fade = (1f - b.age / b.life).pow(1.5f)
        val flicker = 0.65f + 0.35f * sin(b.age * 90f)
        val amp = 0.45f * fade * flicker * (0.6f + 0.8f * s.lightning)
        var i = 0
        while (i < b.pts.size - 2) {
            val x0 = b.pts[i]; val y0 = b.pts[i + 1]
            val x1 = b.pts[i + 2]; val y1 = b.pts[i + 3]
            val len = hypot(x1 - x0, y1 - y0)
            val n = ceil(len / boltSpacing).toInt().coerceIn(1, 80)
            for (q in 0 until n) {
                val u = q / n.toFloat()
                addBolt(x0 + (x1 - x0) * u, y0 + (y1 - y0) * u, b.hue, amp)
            }
            i += 2
        }
    }
}
