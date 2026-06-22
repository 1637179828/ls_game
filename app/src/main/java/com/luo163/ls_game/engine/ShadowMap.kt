package com.luo163.ls_game.engine

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.FloatBuffer

/** 太阳方向光阴影贴图（深度 Pass） */
class ShadowMap(private val size: Int = 1536) {
    private val fbo = IntArray(1)
    private val depthTexture = IntArray(1)
    private val depthShader = DepthShader()
    val lightMvp = FloatArray(16)

    private val lightView = FloatArray(16)
    private val lightProjection = FloatArray(16)

    fun init() {
        depthShader.init()
        GLES30.glGenFramebuffers(1, fbo, 0)
        GLES30.glGenTextures(1, depthTexture, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexture[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT16,
            size, size, 0,
            GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_SHORT, null,
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, depthTexture[0], 0,
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            throw RuntimeException("Shadow FBO incomplete: 0x${status.toString(16)}")
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun updateLightMatrix(centerX: Float, centerY: Float, centerZ: Float, sunDir: FloatArray) {
        val lightPos = floatArrayOf(
            centerX - sunDir[0] * 70f,
            centerY - sunDir[1] * 70f + 40f,
            centerZ - sunDir[2] * 70f,
        )
        Matrix.setLookAtM(
            lightView, 0,
            lightPos[0], lightPos[1], lightPos[2],
            centerX, centerY, centerZ,
            0f, 1f, 0f,
        )
        val half = 42f
        Matrix.orthoM(
            lightProjection, 0,
            -half, half, -half, half,
            1f, 160f,
        )
        Matrix.multiplyMM(lightMvp, 0, lightProjection, 0, lightView, 0)
    }

    fun beginDepthPass() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        GLES30.glViewport(0, 0, size, size)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        depthShader.use()
        depthShader.setLightMvp(lightMvp)
    }

    fun drawChunk(model: FloatArray, buffer: FloatBuffer, vertexCount: Int) {
        depthShader.draw(model, buffer, vertexCount)
    }

    fun endDepthPass(screenWidth: Int, screenHeight: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, screenWidth, screenHeight)
    }

    fun bindTexture(unit: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexture[0])
    }

    private class DepthShader {
        private var program = 0
        private var uLightMvp = 0
        private var uModel = 0

        fun init() {
            program = link(
                """#version 300 es
                layout(location=0) in vec3 aPosition;
                uniform mat4 uLightMvp;
                uniform mat4 uModel;
                void main(){
                    gl_Position = uLightMvp * uModel * vec4(aPosition, 1.0);
                }""",
                """#version 300 es
                precision mediump float;
                void main(){ }""",
            )
            uLightMvp = GLES30.glGetUniformLocation(program, "uLightMvp")
            uModel = GLES30.glGetUniformLocation(program, "uModel")
        }

        fun use() = GLES30.glUseProgram(program)

        fun setLightMvp(m: FloatArray) =
            GLES30.glUniformMatrix4fv(uLightMvp, 1, false, m, 0)

        fun draw(model: FloatArray, buffer: FloatBuffer, count: Int) {
            GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
            buffer.position(0)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, ChunkMesh.STRIDE_BYTES, buffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count)
            GLES30.glDisableVertexAttribArray(0)
        }

        private fun link(vs: String, fs: String): Int {
            val v = compile(GLES30.GL_VERTEX_SHADER, vs)
            val f = compile(GLES30.GL_FRAGMENT_SHADER, fs)
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, v)
            GLES30.glAttachShader(p, f)
            GLES30.glLinkProgram(p)
            GLES30.glDeleteShader(v)
            GLES30.glDeleteShader(f)
            return p
        }

        private fun compile(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
            return s
        }
    }
}
