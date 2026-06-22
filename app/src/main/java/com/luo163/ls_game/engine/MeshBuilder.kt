package com.luo163.ls_game.engine

import com.luo163.ls_game.engine.block.BlockRegistry

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class ChunkMesh {
    var vertexBuffer: FloatBuffer? = null
    var vertexCount: Int = 0
    var plantVertexBuffer: FloatBuffer? = null
    var plantVertexCount: Int = 0

    fun upload(solidData: FloatArray, plantData: FloatArray) {
        vertexCount = solidData.size / FLOATS_PER_VERTEX
        vertexBuffer = if (solidData.isEmpty()) null else allocateBuffer(solidData)

        plantVertexCount = plantData.size / FLOATS_PER_VERTEX
        plantVertexBuffer = if (plantData.isEmpty()) null else allocateBuffer(plantData)
    }

    private fun allocateBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    companion object {
        const val FLOATS_PER_VERTEX = 9
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

object MeshBuilder {

    private val faceOffsets = arrayOf(
        intArrayOf(0, 1, 0),
        intArrayOf(0, -1, 0),
        intArrayOf(0, 0, 1),
        intArrayOf(0, 0, -1),
        intArrayOf(1, 0, 0),
        intArrayOf(-1, 0, 0),
    )

    private val faces = BlockFace.entries.toTypedArray()

    data class ChunkMeshData(
        val solid: FloatArray,
        val plants: FloatArray,
    )

    fun buildChunkMesh(chunk: Chunk, world: World): ChunkMeshData {
        val solid = ArrayList<Float>(4096)
        val plants = ArrayList<Float>(1024)

        for (localX in 0 until Chunk.SIZE) {
            for (y in 0 until Chunk.HEIGHT) {
                for (localZ in 0 until Chunk.SIZE) {
                    val block = chunk.getBlock(localX, y, localZ)
                    if (BlockRegistry.isPlant(block)) continue
                    if (!BlockRegistry.hasMesh(block)) continue

                    val worldX = chunk.worldOriginX + localX
                    val worldZ = chunk.worldOriginZ + localZ

                    for (i in faces.indices) {
                        val offset = faceOffsets[i]
                        val neighbor = world.getBlockForMesh(
                            worldX + offset[0],
                            y + offset[1],
                            worldZ + offset[2],
                        )
                        if (!shouldRenderFace(block, neighbor, y, faces[i])) continue
                        addFace(solid, localX, y, localZ, faces[i], block, worldX, worldZ)
                    }
                }
            }
        }

        for (localX in 0 until Chunk.SIZE) {
            for (localZ in 0 until Chunk.SIZE) {
                for (y in 1 until Chunk.HEIGHT) {
                    val block = chunk.getBlock(localX, y, localZ)
                    if (!BlockRegistry.isPlant(block)) continue
                    val below = chunk.getBlock(localX, y - 1, localZ)
                    if (below == BlockType.GRASS || below == BlockType.DIRT) {
                        addPlantOnGrassSurface(plants, localX, y - 1, localZ, block)
                        addPlantMarker(plants, localX, y - 1, localZ, block)
                    }
                }
            }
        }

        return ChunkMeshData(
            solid = solid.toFloatArray(),
            plants = plants.toFloatArray(),
        )
    }

    /**
     * 面朝向规则：
     * - 不透明方块：邻接不透明则隐藏共享面
     * - 树叶：邻接不透明才隐藏（树叶之间保留面，看起来更密）
     * - y=0 底面：始终渲染，封闭世界底部
     */
    private fun shouldRenderFace(block: BlockType, neighbor: BlockType, y: Int, face: BlockFace): Boolean {
        if (face == BlockFace.BOTTOM && y == 0) return true
        return when {
            BlockRegistry.isFoliage(block) -> !BlockRegistry.isOpaque(neighbor)
            BlockRegistry.isOpaque(neighbor) -> false
            else -> true
        }
    }

    fun buildBox(
        originX: Float,
        originY: Float,
        originZ: Float,
        width: Float,
        height: Float,
        depth: Float,
        color: Rgb,
    ): FloatArray {
        val vertices = ArrayList<Float>(6 * 6 * 9)
        val x1 = originX
        val y1 = originY
        val z1 = originZ
        val x2 = originX + width
        val y2 = originY + height
        val z2 = originZ + depth

        addQuad(vertices, floatArrayOf(x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1), 0f, 1f, 0f, color)
        addQuad(vertices, floatArrayOf(x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2), 0f, -1f, 0f, color)
        addQuad(vertices, floatArrayOf(x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2), 0f, 0f, 1f, color)
        addQuad(vertices, floatArrayOf(x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1), 0f, 0f, -1f, color)
        addQuad(vertices, floatArrayOf(x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2), 1f, 0f, 0f, color)
        addQuad(vertices, floatArrayOf(x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1), -1f, 0f, 0f, color)

        return vertices.toFloatArray()
    }

    private fun addFace(
        vertices: ArrayList<Float>,
        x: Int,
        y: Int,
        z: Int,
        face: BlockFace,
        block: BlockType,
        worldX: Int,
        worldZ: Int,
    ) {
        var color = BlockColors.colorFor(block, face)
        if (block == BlockType.GRASS && face == BlockFace.TOP) {
            color = tintGrassTop(color, worldX, worldZ)
        }
        val (nx, ny, nz) = when (face) {
            BlockFace.TOP -> Triple(0f, 1f, 0f)
            BlockFace.BOTTOM -> Triple(0f, -1f, 0f)
            BlockFace.NORTH -> Triple(0f, 0f, 1f)
            BlockFace.SOUTH -> Triple(0f, 0f, -1f)
            BlockFace.EAST -> Triple(1f, 0f, 0f)
            BlockFace.WEST -> Triple(-1f, 0f, 0f)
        }

        val xf = x.toFloat()
        val yf = y.toFloat()
        val zf = z.toFloat()

        // 顶点按 CCW 排列（从面外侧看），配合 GL_BACK 剔除
        val positions = when (face) {
            BlockFace.TOP -> floatArrayOf(
                xf, yf + 1, zf,
                xf, yf + 1, zf + 1,
                xf + 1, yf + 1, zf + 1,
                xf + 1, yf + 1, zf,
            )
            BlockFace.BOTTOM -> floatArrayOf(
                xf, yf, zf,
                xf + 1, yf, zf,
                xf + 1, yf, zf + 1,
                xf, yf, zf + 1,
            )
            BlockFace.NORTH -> floatArrayOf(
                xf, yf, zf + 1,
                xf + 1, yf, zf + 1,
                xf + 1, yf + 1, zf + 1,
                xf, yf + 1, zf + 1,
            )
            BlockFace.SOUTH -> floatArrayOf(
                xf + 1, yf, zf,
                xf, yf, zf,
                xf, yf + 1, zf,
                xf + 1, yf + 1, zf,
            )
            BlockFace.EAST -> floatArrayOf(
                xf + 1, yf, zf,
                xf + 1, yf + 1, zf,
                xf + 1, yf + 1, zf + 1,
                xf + 1, yf, zf + 1,
            )
            BlockFace.WEST -> floatArrayOf(
                xf, yf, zf + 1,
                xf, yf + 1, zf + 1,
                xf, yf + 1, zf,
                xf, yf, zf,
            )
        }

        addQuad(vertices, positions, nx, ny, nz, color)
    }

    /** 草方块顶面按位置做轻微色差，打破大面积纯色 */
    private fun tintGrassTop(base: Rgb, worldX: Int, worldZ: Int): Rgb {
        val n = ((worldX * 73856093) xor (worldZ * 19349663)) and 0xFF
        val factor = 0.88f + (n / 255f) * 0.16f
        return Rgb(
            (base.r * factor).coerceIn(0f, 1f),
            (base.g * factor).coerceIn(0f, 1f),
            (base.b * (0.92f + (n and 7) * 0.01f)).coerceIn(0f, 1f),
        )
    }

    /** 植物附着在草方块顶面，避免与空气格坐标混淆 */
    private fun addPlantOnGrassSurface(
        vertices: ArrayList<Float>,
        x: Int,
        grassY: Int,
        z: Int,
        plant: BlockType,
    ) {
        val height = BlockRegistry.plantHeight(plant)
        val color = BlockColors.colorFor(plant, BlockFace.TOP)
        val xf = x.toFloat()
        val zf = z.toFloat()
        val baseY = grassY + 1f + PLANT_BASE_OFFSET
        val xc = xf + 0.5f
        val zc = zf + 0.5f
        val inset = 0.04f
        val d = 0.42f

        // 植物用法线朝上，避免十字面侧向法线在白天几乎全黑
        addDoubleSidedQuad(
            vertices,
            floatArrayOf(
                xf + inset, baseY, zc,
                xf + 1f - inset, baseY, zc,
                xf + 1f - inset, baseY + height, zc,
                xf + inset, baseY + height, zc,
            ),
            color,
        )
        addDoubleSidedQuad(
            vertices,
            floatArrayOf(
                xc, baseY, zf + inset,
                xc, baseY, zf + 1f - inset,
                xc, baseY + height, zf + 1f - inset,
                xc, baseY + height, zf + inset,
            ),
            color,
        )
        addDoubleSidedQuad(
            vertices,
            floatArrayOf(
                xc - d, baseY, zc - d,
                xc + d, baseY, zc + d,
                xc + d, baseY + height, zc + d,
                xc - d, baseY + height, zc - d,
            ),
            color,
        )
        addDoubleSidedQuad(
            vertices,
            floatArrayOf(
                xc + d, baseY, zc - d,
                xc - d, baseY, zc + d,
                xc - d, baseY + height, zc + d,
                xc + d, baseY + height, zc - d,
            ),
            color,
        )
        // 顶部小圆盘，俯视时也能看见
        val topY = baseY + height
        val r = 0.22f
        addQuad(
            vertices,
            floatArrayOf(
                xc - r, topY, zc - r,
                xc + r, topY, zc - r,
                xc + r, topY, zc + r,
                xc - r, topY, zc + r,
            ),
            0f, 1f, 0f,
            color,
        )
    }

    /** 植物通道：亮色柱体标记（unlit pass 绘制，禁止写入 solid 光照 pass） */
    private fun addPlantMarker(
        vertices: ArrayList<Float>,
        x: Int,
        grassY: Int,
        z: Int,
        plant: BlockType,
    ) {
        val height = BlockRegistry.plantHeight(plant)
        val color = BlockColors.colorFor(plant, BlockFace.TOP)
        val margin = 0.12f
        val marker = buildBox(
            originX = x + margin,
            originY = grassY + 1.02f,
            originZ = z + margin,
            width = 1f - margin * 2f,
            height = height.coerceAtLeast(0.9f),
            depth = 1f - margin * 2f,
            color = color,
        )
        for (v in marker) {
            vertices.add(v)
        }
    }

    /** 抬高底边，避免与草方块顶面 Z-fighting */
    private const val PLANT_BASE_OFFSET = 0.08f

    /** 植物十字面：几何仍竖直，光照法线统一朝上 */
    private fun addDoubleSidedQuad(
        vertices: ArrayList<Float>,
        positions: FloatArray,
        color: Rgb,
    ) {
        addQuad(vertices, positions, 0f, 1f, 0f, color)
        addQuad(vertices, reverseQuad(positions), 0f, 1f, 0f, color)
    }

    private fun reverseQuad(positions: FloatArray): FloatArray = floatArrayOf(
        positions[9], positions[10], positions[11],
        positions[6], positions[7], positions[8],
        positions[3], positions[4], positions[5],
        positions[0], positions[1], positions[2],
    )

    private fun addQuad(
        vertices: ArrayList<Float>,
        positions: FloatArray,
        nx: Float,
        ny: Float,
        nz: Float,
        color: Rgb,
    ) {
        val indices = intArrayOf(0, 1, 2, 0, 2, 3)
        for (index in indices) {
            val i = index * 3
            vertices.add(positions[i])
            vertices.add(positions[i + 1])
            vertices.add(positions[i + 2])
            vertices.add(color.r)
            vertices.add(color.g)
            vertices.add(color.b)
            vertices.add(nx)
            vertices.add(ny)
            vertices.add(nz)
        }
    }
}
