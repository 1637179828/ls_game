package com.luo163.ls_game.engine

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** 天空渐变 + 太阳/月亮圆盘（NDC 屏幕空间绘制，移动端可见） */
class SkyRenderer {
    private var skyProgram = 0
    private var discProgram = 0

    private var skyUMvp = 0
    private var skyUInvProj = 0
    private var skyUSunDirView = 0
    private var skyUMoonDirView = 0
    private var skyUZenith = 0
    private var skyUHorizon = 0
    private var skyUNightFactor = 0

    private var discUMvp = 0
    private var discUColor = 0

    private lateinit var skyBuffer: FloatBuffer
    private lateinit var discBuffer: FloatBuffer

    private val invProj = FloatArray(16)
    private val orthoMvp = FloatArray(16)
    private val discModel = FloatArray(16)
    private val discMvp = FloatArray(16)
    private val viewPos = FloatArray(4)
    private val clipPos = FloatArray(4)
    private val sunDirView = FloatArray(3)
    private val moonDirView = FloatArray(3)

    fun init() {
        skyProgram = linkProgram(SKY_VS, SKY_FS)
        skyUMvp = GLES30.glGetUniformLocation(skyProgram, "uMvp")
        skyUInvProj = GLES30.glGetUniformLocation(skyProgram, "uInvProj")
        skyUSunDirView = GLES30.glGetUniformLocation(skyProgram, "uSunDirView")
        skyUMoonDirView = GLES30.glGetUniformLocation(skyProgram, "uMoonDirView")
        skyUZenith = GLES30.glGetUniformLocation(skyProgram, "uZenith")
        skyUHorizon = GLES30.glGetUniformLocation(skyProgram, "uHorizon")
        skyUNightFactor = GLES30.glGetUniformLocation(skyProgram, "uNightFactor")

        discProgram = linkProgram(DISC_VS, DISC_FS)
        discUMvp = GLES30.glGetUniformLocation(discProgram, "uMvp")
        discUColor = GLES30.glGetUniformLocation(discProgram, "uColor")

        skyBuffer = floatBufferOf(
            floatArrayOf(
                -1f, -1f, 0f, 0f,
                1f, -1f, 1f, 0f,
                1f, 1f, 1f, 1f,
                -1f, -1f, 0f, 0f,
                1f, 1f, 1f, 1f,
                -1f, 1f, 0f, 1f,
            ),
        )
        discBuffer = floatBufferOf(
            floatArrayOf(
                -1f, -1f,
                1f, -1f,
                1f, 1f,
                -1f, -1f,
                1f, 1f,
                -1f, 1f,
            ),
        )

        Matrix.orthoM(orthoMvp, 0, -1f, 1f, -1f, 1f, -1f, 1f)
    }

    fun draw(
        view: FloatArray,
        projection: FloatArray,
        eye: FloatArray,
        sunDir: FloatArray,
        moonDir: FloatArray,
        zenith: FloatArray,
        horizon: FloatArray,
        nightFactor: Float,
    ) {
        worldDirToView(view, sunDir, sunDirView)
        worldDirToView(view, moonDir, moonDirView)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        drawSkyGradient(view, projection, zenith, horizon, nightFactor)
        if (sunDir[1] > 0.02f) {
            drawCelestialDisc(view, projection, eye, sunDir, floatArrayOf(1f, 0.92f, 0.45f, 1f), 0.11f)
        }
        if (moonDir[1] > 0.02f) {
            drawCelestialDisc(view, projection, eye, moonDir, floatArrayOf(0.88f, 0.92f, 1f, 0.95f), 0.08f)
        }

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawSkyGradient(
        view: FloatArray,
        projection: FloatArray,
        zenith: FloatArray,
        horizon: FloatArray,
        nightFactor: Float,
    ) {
        Matrix.invertM(invProj, 0, projection, 0)

        val invView = FloatArray(16)
        Matrix.invertM(invView, 0, view, 0)
        val skyView = FloatArray(16)
        Matrix.setIdentityM(skyView, 0)
        skyView[12] = invView[12]
        skyView[13] = invView[13]
        skyView[14] = invView[14]

        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, projection, 0, skyView, 0)

        GLES30.glUseProgram(skyProgram)
        GLES30.glUniformMatrix4fv(skyUMvp, 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(skyUInvProj, 1, false, invProj, 0)
        GLES30.glUniform3f(skyUSunDirView, sunDirView[0], sunDirView[1], sunDirView[2])
        GLES30.glUniform3f(skyUMoonDirView, moonDirView[0], moonDirView[1], moonDirView[2])
        GLES30.glUniform3f(skyUZenith, zenith[0], zenith[1], zenith[2])
        GLES30.glUniform3f(skyUHorizon, horizon[0], horizon[1], horizon[2])
        GLES30.glUniform1f(skyUNightFactor, nightFactor)

        skyBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, skyBuffer)
        GLES30.glEnableVertexAttribArray(1)
        skyBuffer.position(2)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, skyBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    /** 将世界空间中的天体位置投影到屏幕，绘制 NDC 圆盘 */
    private fun drawCelestialDisc(
        view: FloatArray,
        projection: FloatArray,
        eye: FloatArray,
        worldDir: FloatArray,
        color: FloatArray,
        radiusNdc: Float,
    ) {
        val wx = eye[0] + worldDir[0] * 500f
        val wy = eye[1] + worldDir[1] * 500f
        val wz = eye[2] + worldDir[2] * 500f

        val worldPos = floatArrayOf(wx, wy, wz, 1f)
        Matrix.multiplyMV(viewPos, 0, view, 0, worldPos, 0)
        // OpenGL 相机看向 -Z，在视野内的物体 viewPos[2] < 0
        if (viewPos[2] >= -0.05f) return

        Matrix.multiplyMV(clipPos, 0, projection, 0, viewPos, 0)
        val w = clipPos[3]
        if (w <= 0.01f) return

        val ndcX = clipPos[0] / w
        val ndcY = clipPos[1] / w
        if (ndcX < -1.4f || ndcX > 1.4f || ndcY < -1.4f || ndcY > 1.4f) return

        Matrix.setIdentityM(discModel, 0)
        Matrix.translateM(discModel, 0, ndcX, ndcY, 0f)
        Matrix.scaleM(discModel, 0, radiusNdc, radiusNdc, 1f)
        Matrix.multiplyMM(discMvp, 0, orthoMvp, 0, discModel, 0)

        GLES30.glUseProgram(discProgram)
        GLES30.glUniformMatrix4fv(discUMvp, 1, false, discMvp, 0)
        GLES30.glUniform4f(discUColor, color[0], color[1], color[2], color[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        discBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, discBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun worldDirToView(view: FloatArray, worldDir: FloatArray, out: FloatArray) {
        out[0] = view[0] * worldDir[0] + view[4] * worldDir[1] + view[8] * worldDir[2]
        out[1] = view[1] * worldDir[0] + view[5] * worldDir[1] + view[9] * worldDir[2]
        out[2] = view[2] * worldDir[0] + view[6] * worldDir[1] + view[10] * worldDir[2]
        val len = kotlin.math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2])
        if (len > 0.0001f) {
            out[0] /= len
            out[1] /= len
            out[2] /= len
        }
    }

    private fun floatBufferOf(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(values)
                position(0)
            }

    private fun linkProgram(vs: String, fs: String): Int {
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

    companion object {
        private const val SKY_VS = """#version 300 es
layout(location=0) in vec2 aPos;
layout(location=1) in vec2 aUv;
uniform mat4 uMvp;
out vec2 vUv;
void main(){
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 0.999, 1.0);
}"""

        private const val SKY_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform mat4 uInvProj;
uniform vec3 uSunDirView;
uniform vec3 uMoonDirView;
uniform vec3 uZenith;
uniform vec3 uHorizon;
uniform float uNightFactor;
out vec4 fragColor;

float hash(vec3 p) {
    return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453);
}

void main(){
    vec2 ndc = vUv * 2.0 - 1.0;
    vec4 viewPos = uInvProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(viewPos.xyz / viewPos.w);

    float h = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 sky = mix(uHorizon, uZenith, pow(h, 0.72));

    vec3 sunN = normalize(uSunDirView);
    if (sunN.y < -0.05) {
        float sunDot = max(dot(dir, sunN), 0.0);
        sky += vec3(1.0, 0.92, 0.55) * pow(sunDot, 8.0) * 0.35;
    }

    vec3 moonN = normalize(uMoonDirView);
    if (moonN.y < -0.05) {
        float moonDot = max(dot(dir, moonN), 0.0);
        sky += vec3(0.85, 0.88, 1.0) * pow(moonDot, 10.0) * 0.25;
    }

    if (uNightFactor > 0.3) {
        float star = step(0.992, hash(floor(dir * 160.0)));
        sky += vec3(0.85, 0.9, 1.0) * star * uNightFactor * 0.6;
    }

    fragColor = vec4(sky, 1.0);
}"""

        private const val DISC_VS = """#version 300 es
layout(location=0) in vec2 aPos;
uniform mat4 uMvp;
out vec2 vPos;
void main(){
    vPos = aPos;
    gl_Position = uMvp * vec4(aPos, 0.0, 1.0);
}"""

        private const val DISC_FS = """#version 300 es
precision mediump float;
in vec2 vPos;
uniform vec4 uColor;
out vec4 fragColor;
void main(){
    float d = length(vPos);
    if (d > 1.0) discard;
    float core = smoothstep(0.55, 0.0, d);
    float halo = smoothstep(1.0, 0.35, d) * 0.5;
    vec3 col = uColor.rgb * core + uColor.rgb * halo * 0.6;
    float alpha = (core + halo * 0.4) * uColor.a;
    fragColor = vec4(col, alpha);
}"""
    }
}
