package com.luo163.ls_game.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class VoxelRenderer(
    private val input: GameInput,
) : GLSurfaceView.Renderer {

    private val world = World(radius = 2)
    private val camera = GameCamera()
    private val player = PlayerController(world)
    private val shader = ShaderProgram()
    private val shadowMap = ShadowMap()
    private val skyRenderer = SkyRenderer()
    private val dayNight = DayNightCycle()

    private val chunkMeshes = linkedMapOf<Pair<Int, Int>, ChunkMesh>()

    private var aspectRatio = 1f
    private var screenWidth = 1
    private var screenHeight = 1
    private var lastFrameNs = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        shader.init()
        shadowMap.init()
        skyRenderer.init()
        rebuildAllChunkMeshes()
        var plantVerts = 0
        for ((_, mesh) in chunkMeshes) {
            plantVerts += mesh.plantVertexCount
        }
        android.util.Log.i("WorldMesh", "plantVertexCount=$plantVerts chunks=${chunkMeshes.size}")
        player.spawn()
        camera.yaw = 0f
        camera.pitch = 0f
        camera.targetX = player.x
        camera.targetY = player.y + PlayerController.EYE_HEIGHT
        camera.targetZ = player.z
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenWidth = width
        screenHeight = height
        GLES30.glViewport(0, 0, width, height)
        aspectRatio = if (height == 0) 1f else width.toFloat() / height.toFloat()
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val delta = if (lastFrameNs == 0L) 0.016f else ((now - lastFrameNs) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrameNs = now

        dayNight.update(delta)
        player.update(input, camera, delta)
        input.publishWorldTime(dayNight.formatClock(), dayNight.isNight())

        val lightDir = dayNight.lightDir()
        shadowMap.updateLightMatrix(player.x, player.y + 8f, player.z, lightDir)

        shadowMap.beginDepthPass()
        for ((coord, mesh) in chunkMeshes) {
            val chunk = world.getChunk(coord.first, coord.second) ?: continue
            val buffer = mesh.vertexBuffer ?: continue
            if (mesh.vertexCount == 0) continue
            val model = ShaderProgram.createChunkModelMatrix(chunk)
            shadowMap.drawChunk(model, buffer, mesh.vertexCount)
        }
        shadowMap.endDepthPass(screenWidth, screenHeight)

        val zenith = dayNight.zenithColor()
        GLES30.glClearColor(zenith[0], zenith[1], zenith[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val eye = camera.eyePosition()
        val look = camera.lookAtPoint()
        val view = ShaderProgram.createViewMatrix(eye[0], eye[1], eye[2], look[0], look[1], look[2])
        val projection = ShaderProgram.createProjectionMatrix(aspectRatio)
        val viewProjection = ShaderProgram.multiplyViewProjection(view, projection)

        val sunDir = dayNight.sunDir()
        val moonDir = dayNight.moonDir()
        val nightFactor = if (dayNight.isNight()) 1f else (1f - sunDir[1].coerceIn(0f, 1f)).coerceIn(0f, 1f)
        skyRenderer.draw(
            view, projection, eye,
            sunDir, moonDir,
            zenith, dayNight.horizonColor(),
            nightFactor,
        )

        shader.use()
        shader.setUnlit(false)
        shader.setSunLight(
            lightDir,
            dayNight.ambientLevel(),
            dayNight.lightStrength(),
            dayNight.shadowMinLight(),
        )
        shadowMap.bindTexture(0)
        shader.setShadowUniforms(shadowMap.lightMvp, 0)

        for ((coord, mesh) in chunkMeshes) {
            val chunk = world.getChunk(coord.first, coord.second) ?: continue
            val buffer = mesh.vertexBuffer ?: continue
            if (mesh.vertexCount == 0) continue

            val model = ShaderProgram.createChunkModelMatrix(chunk)
            val mvp = FloatArray(16)
            Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0)
            shader.setModel(model)
            shader.setMvp(mvp)
            shader.draw(buffer, mesh.vertexCount)
        }

        // 植物：独立 unlit pass（含十字面 + 亮色柱体），正常深度测试
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        shader.setUnlit(true)
        for ((coord, mesh) in chunkMeshes) {
            val chunk = world.getChunk(coord.first, coord.second) ?: continue
            val buffer = mesh.plantVertexBuffer ?: continue
            if (mesh.plantVertexCount == 0) continue

            val model = ShaderProgram.createChunkModelMatrix(chunk)
            val mvp = FloatArray(16)
            Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0)
            shader.setModel(model)
            shader.setMvp(mvp)
            shader.draw(buffer, mesh.plantVertexCount)
        }
        shader.setUnlit(false)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun rebuildAllChunkMeshes() {
        chunkMeshes.clear()
        for (chunk in world.allChunks()) {
            val mesh = ChunkMesh()
            val data = MeshBuilder.buildChunkMesh(chunk, world)
            mesh.upload(data.solid, data.plants)
            chunkMeshes[chunk.chunkX to chunk.chunkZ] = mesh
            chunk.isDirty = false
        }
    }

    companion object {
        fun createBuffer(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(data)
                    position(0)
                }
    }
}
