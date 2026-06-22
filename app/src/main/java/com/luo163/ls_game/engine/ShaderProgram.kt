package com.luo163.ls_game.engine

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.FloatBuffer

class ShaderProgram {
    var programId: Int = 0
        private set

    private var uMvpLocation = 0
    private var uModelLocation = 0
    private var uLightMvpLocation = 0
    private var uSunDirLocation = 0
    private var uShadowMapLocation = 0
    private var uAmbientLocation = 0
    private var uLightStrengthLocation = 0
    private var uShadowMinLightLocation = 0
    private var uDiffuseScaleLocation = 0
    private var uShadowBiasLocation = 0
    private var uUnlitLocation = 0

    fun init() {
        programId = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        uMvpLocation = GLES30.glGetUniformLocation(programId, "uMvp")
        uModelLocation = GLES30.glGetUniformLocation(programId, "uModel")
        uLightMvpLocation = GLES30.glGetUniformLocation(programId, "uLightMvp")
        uSunDirLocation = GLES30.glGetUniformLocation(programId, "uSunDir")
        uShadowMapLocation = GLES30.glGetUniformLocation(programId, "uShadowMap")
        uAmbientLocation = GLES30.glGetUniformLocation(programId, "uAmbient")
        uLightStrengthLocation = GLES30.glGetUniformLocation(programId, "uLightStrength")
        uShadowMinLightLocation = GLES30.glGetUniformLocation(programId, "uShadowMinLight")
        uDiffuseScaleLocation = GLES30.glGetUniformLocation(programId, "uDiffuseScale")
        uShadowBiasLocation = GLES30.glGetUniformLocation(programId, "uShadowBias")
        uUnlitLocation = GLES30.glGetUniformLocation(programId, "uUnlit")
    }

    fun use() {
        GLES30.glUseProgram(programId)
    }

    fun setUnlit(unlit: Boolean) {
        GLES30.glUniform1f(uUnlitLocation, if (unlit) 1f else 0f)
    }

    fun setSunLight(
        sunDir: FloatArray,
        ambient: Float,
        lightStrength: Float,
        shadowMinLight: Float,
        diffuseScale: Float = LightingConfig.DIFFUSE_SCALE,
        shadowBias: Float = LightingConfig.SHADOW_BIAS,
    ) {
        GLES30.glUniform3f(uSunDirLocation, sunDir[0], sunDir[1], sunDir[2])
        GLES30.glUniform1f(uAmbientLocation, ambient)
        GLES30.glUniform1f(uLightStrengthLocation, lightStrength)
        GLES30.glUniform1f(uShadowMinLightLocation, shadowMinLight)
        GLES30.glUniform1f(uDiffuseScaleLocation, diffuseScale)
        GLES30.glUniform1f(uShadowBiasLocation, shadowBias)
    }

    fun setShadowUniforms(lightMvp: FloatArray, shadowTextureUnit: Int) {
        GLES30.glUniformMatrix4fv(uLightMvpLocation, 1, false, lightMvp, 0)
        GLES30.glUniform1i(uShadowMapLocation, shadowTextureUnit)
    }

    fun setMvp(mvp: FloatArray) {
        GLES30.glUniformMatrix4fv(uMvpLocation, 1, false, mvp, 0)
    }

    fun setModel(model: FloatArray) {
        GLES30.glUniformMatrix4fv(uModelLocation, 1, false, model, 0)
    }

    fun draw(buffer: FloatBuffer, vertexCount: Int) {
        buffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, ChunkMesh.STRIDE_BYTES, buffer)

        GLES30.glEnableVertexAttribArray(1)
        buffer.position(3)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, ChunkMesh.STRIDE_BYTES, buffer)

        GLES30.glEnableVertexAttribArray(2)
        buffer.position(6)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, ChunkMesh.STRIDE_BYTES, buffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
    }

    private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertex)
        GLES30.glAttachShader(program, fragment)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            throw RuntimeException("Program link failed: $log")
        }

        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aColor;
layout(location = 2) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform mat4 uLightMvp;

out vec3 vColor;
out vec3 vNormal;
out vec4 vLightSpacePos;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vColor = aColor;
    vNormal = mat3(uModel) * aNormal;
    vLightSpacePos = uLightMvp * worldPos;
    gl_Position = uMvp * vec4(aPosition, 1.0);
}
"""

        private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec3 vColor;
in vec3 vNormal;
in vec4 vLightSpacePos;

uniform vec3 uSunDir;
uniform sampler2D uShadowMap;
uniform float uAmbient;
uniform float uLightStrength;
uniform float uShadowMinLight;
uniform float uDiffuseScale;
uniform float uShadowBias;
uniform float uUnlit;

out vec4 fragColor;

float sampleShadow(vec4 lightSpacePos) {
    vec3 proj = lightSpacePos.xyz / lightSpacePos.w;
    proj = proj * 0.5 + 0.5;
    if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0) {
        return 1.0;
    }
    float closest = texture(uShadowMap, proj.xy).r;
    float current = proj.z - uShadowBias;
    return current > closest ? uShadowMinLight : 1.0;
}

void main() {
    if (uUnlit > 0.5) {
        fragColor = vec4(vColor * 2.2, 0.92);
        return;
    }
    vec3 normal = normalize(vNormal);
    vec3 sun = normalize(uSunDir);
    float ndl = max(dot(normal, sun), 0.0);
    float shadow = sampleShadow(vLightSpacePos);
    float ambient = uAmbient;
    float diffuse = ndl * shadow * uLightStrength * uDiffuseScale;
    vec3 color = vColor * (ambient + diffuse);
    fragColor = vec4(color, 1.0);
}
"""

        fun createViewMatrix(
            eyeX: Float, eyeY: Float, eyeZ: Float,
            targetX: Float, targetY: Float, targetZ: Float,
        ): FloatArray {
            val view = FloatArray(16)
            Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
            return view
        }

        fun createProjectionMatrix(aspect: Float): FloatArray {
            val projection = FloatArray(16)
            Matrix.perspectiveM(projection, 0, 75f, aspect, 0.05f, 200f)
            return projection
        }

        fun multiplyViewProjection(view: FloatArray, projection: FloatArray): FloatArray {
            val mvp = FloatArray(16)
            Matrix.multiplyMM(mvp, 0, projection, 0, view, 0)
            return mvp
        }

        fun createViewProjectionMatrix(
            eyeX: Float, eyeY: Float, eyeZ: Float,
            targetX: Float, targetY: Float, targetZ: Float,
            aspect: Float,
        ): FloatArray {
            val view = createViewMatrix(eyeX, eyeY, eyeZ, targetX, targetY, targetZ)
            val projection = createProjectionMatrix(aspect)
            return multiplyViewProjection(view, projection)
        }

        fun createTranslationMatrix(x: Float, y: Float, z: Float): FloatArray {
            val model = FloatArray(16)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, x, y, z)
            return model
        }

        fun createChunkModelMatrix(chunk: Chunk): FloatArray {
            return createTranslationMatrix(
                chunk.worldOriginX.toFloat(),
                0f,
                chunk.worldOriginZ.toFloat(),
            )
        }
    }
}
