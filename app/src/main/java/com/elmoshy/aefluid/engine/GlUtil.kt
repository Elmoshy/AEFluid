package com.elmoshy.aefluid.engine

import android.opengl.GLES20.*
import android.opengl.GLES30.*

internal class Program(vertex: String, fragment: String) {
    val id: Int
    private val uniforms = HashMap<String, Int>()

    init {
        val vs = compile(GL_VERTEX_SHADER, vertex)
        val fs = compile(GL_FRAGMENT_SHADER, fragment)
        id = glCreateProgram()
        glAttachShader(id, vs); glAttachShader(id, fs)
        glBindAttribLocation(id, 0, "aPosition")
        glLinkProgram(id)
        val ok = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Program link failed: " + glGetProgramInfoLog(id) }
        glDeleteShader(vs); glDeleteShader(fs)
    }

    private fun compile(type: Int, src: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src); glCompileShader(s)
        val ok = IntArray(1)
        glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Shader compile failed: " + glGetShaderInfoLog(s) }
        return s
    }

    private fun loc(name: String) = uniforms.getOrPut(name) { glGetUniformLocation(id, name) }

    fun use() = glUseProgram(id)
    fun f1(name: String, v: Float) = glUniform1f(loc(name), v)
    fun f2(name: String, a: Float, b: Float) = glUniform2f(loc(name), a, b)
    fun f3(name: String, a: Float, b: Float, c: Float) = glUniform3f(loc(name), a, b, c)
    fun i1(name: String, v: Int) = glUniform1i(loc(name), v)
    fun v4(name: String, data: FloatArray, count: Int) = glUniform4fv(loc(name), count, data, 0)
    fun v3(name: String, data: FloatArray, count: Int) = glUniform3fv(loc(name), count, data, 0)

    fun tex(name: String, fbo: Fbo, unit: Int) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, fbo.tex)
        glUniform1i(loc(name), unit)
    }
}

/** RGBA16F render target. */
internal class Fbo(val w: Int, val h: Int, filter: Int) {
    val tex: Int
    val fbo: Int
    val texelX = 1f / w
    val texelY = 1f / h

    init {
        val t = IntArray(1)
        glGenTextures(1, t, 0); tex = t[0]
        glBindTexture(GL_TEXTURE_2D, tex)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, w, h, 0, GL_RGBA, GL_HALF_FLOAT, null)
        val f = IntArray(1)
        glGenFramebuffers(1, f, 0); fbo = f[0]
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) {
            "Float framebuffer not supported on this GPU"
        }
        glViewport(0, 0, w, h)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    fun clear() {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        glViewport(0, 0, w, h)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    fun release() {
        glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        glDeleteTextures(1, intArrayOf(tex), 0)
    }
}

/** Ping-pong pair. */
internal class DoubleFbo(val w: Int, val h: Int, filter: Int) {
    var read = Fbo(w, h, filter)
    var write = Fbo(w, h, filter)
    fun clear() { read.clear(); write.clear() }
    fun swap() { val t = read; read = write; write = t }
    fun release() { read.release(); write.release() }
}
