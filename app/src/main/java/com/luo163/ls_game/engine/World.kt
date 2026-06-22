package com.luo163.ls_game.engine

import com.luo163.ls_game.engine.block.BlockRegistry
import com.luo163.ls_game.engine.spatial.CollisionWorld

class World(private val radius: Int = 2) {
    private val chunks = linkedMapOf<Pair<Int, Int>, Chunk>()

    val collisionWorld = CollisionWorld(this)

    private val minBlockX: Int = -radius * Chunk.SIZE
    private val maxBlockX: Int = (radius + 1) * Chunk.SIZE - 1
    private val minBlockZ: Int = -radius * Chunk.SIZE
    private val maxBlockZ: Int = (radius + 1) * Chunk.SIZE - 1

    init {
        WorldGenerator.prepareWorldHeights(minBlockX, maxBlockX, minBlockZ, maxBlockZ, seed)
        for (cx in -radius..radius) {
            for (cz in -radius..radius) {
                val chunk = Chunk(cx, cz)
                WorldGenerator.generate(chunk, seed)
                chunks[cx to cz] = chunk
            }
        }
        buildWorldShell()
    }

    fun getChunk(chunkX: Int, chunkZ: Int): Chunk? = chunks[chunkX to chunkZ]

    fun allChunks(): Collection<Chunk> = chunks.values

    fun getBlock(worldX: Int, y: Int, worldZ: Int): BlockType {
        if (y !in 0 until Chunk.HEIGHT) return BlockType.AIR
        val (chunkX, chunkZ) = Chunk.worldToChunk(worldX, worldZ)
        val chunk = getChunk(chunkX, chunkZ) ?: return BlockType.AIR
        val (localX, localZ) = Chunk.worldToLocal(worldX, worldZ)
        return chunk.getBlock(localX, y, localZ)
    }

    /** Mesh 生成专用：世界边界外视为岩层，避免看到空洞 */
    fun getBlockForMesh(worldX: Int, y: Int, worldZ: Int): BlockType {
        if (y < 0) return BlockType.BEDROCK
        if (y !in 0 until Chunk.HEIGHT) return BlockType.AIR
        if (isOutsideHorizontalBounds(worldX, worldZ)) {
            return when {
                y == 0 -> BlockType.BEDROCK
                y <= 6 -> BlockType.STONE
                else -> BlockType.AIR
            }
        }
        return getBlock(worldX, y, worldZ)
    }

    fun isSolid(worldX: Int, y: Int, worldZ: Int): Boolean =
        BlockRegistry.blocksMovement(getBlock(worldX, y, worldZ))

    fun isSolidForCollision(worldX: Int, y: Int, worldZ: Int): Boolean =
        collisionWorld.blocksMovementAt(worldX, y, worldZ)

    fun getBlockDefinition(worldX: Int, y: Int, worldZ: Int) =
        BlockRegistry.get(getBlock(worldX, y, worldZ))

    fun findGroundBelowOrNull(worldX: Float, worldZ: Float, belowY: Float): Float? =
        collisionWorld.findGroundBelowOrNull(worldX, worldZ, belowY)

    fun findGroundBelow(worldX: Float, worldZ: Float, belowY: Float): Float =
        collisionWorld.findGroundBelow(worldX, worldZ, belowY)

    fun findSupportHeight(worldX: Float, worldZ: Float, belowY: Float): Float =
        collisionWorld.findSupportHeight(worldX, worldZ, belowY)

    fun worldBounds(): WorldBounds {
        return WorldBounds(
            minX = minBlockX.toFloat(),
            maxX = maxBlockX.toFloat(),
            minZ = minBlockZ.toFloat(),
            maxZ = maxBlockZ.toFloat(),
        )
    }

    /** 在中心附近寻找平坦安全的出生点 */
    fun findSpawnPoint(): SpawnPoint {
        var best: SpawnPoint? = null
        var bestScore = Float.MAX_VALUE

        for (dx in -6..6) {
            for (dz in -6..6) {
                val sx = 0.5f + dx
                val sz = 0.5f + dz
                if (sx < minBlockX + 2 || sx > maxBlockX - 2) continue
                if (sz < minBlockZ + 2 || sz > maxBlockZ - 2) continue

                val ground = findSupportHeight(sx, sz, Chunk.HEIGHT.toFloat())
                val block = getBlock(sx.toInt(), ground.toInt() - 1, sz.toInt())
                if (block != BlockType.GRASS && block != BlockType.SAND && block != BlockType.DIRT) continue

                val h1 = findGroundBelowOrNull(sx + 0.2f, sz, ground + 1f) ?: continue
                val h2 = findGroundBelowOrNull(sx - 0.2f, sz, ground + 1f) ?: continue
                val h3 = findGroundBelowOrNull(sx, sz + 0.2f, ground + 1f) ?: continue
                val h4 = findGroundBelowOrNull(sx, sz - 0.2f, ground + 1f) ?: continue
                val variance = maxOf(h1, h2, h3, h4) - minOf(h1, h2, h3, h4)
                if (variance > 0.1f) continue

                val score = kotlin.math.sqrt((dx * dx + dz * dz).toFloat()) + variance * 10f
                if (score < bestScore) {
                    bestScore = score
                    best = SpawnPoint(sx, ground, sz)
                }
            }
        }

        return best ?: SpawnPoint(
            x = 0.5f,
            y = findSupportHeight(0.5f, 0.5f, Chunk.HEIGHT.toFloat()),
            z = 0.5f,
        )
    }

    data class SpawnPoint(val x: Float, val y: Float, val z: Float)

    private fun isOutsideHorizontalBounds(worldX: Int, worldZ: Int): Boolean =
        worldX < minBlockX || worldX > maxBlockX || worldZ < minBlockZ || worldZ > maxBlockZ

    /** 在世界四周填充岩层，仅填充地表以下，避免高墙阻挡玩家 */
    private fun buildWorldShell() {
        for (x in minBlockX..maxBlockX) {
            for (z in minBlockZ..maxBlockZ) {
                val onBorder = x == minBlockX || x == maxBlockX || z == minBlockZ || z == maxBlockZ
                if (!onBorder) continue

                val surfaceY = findGroundBelowOrNull(
                    x.toFloat(), z.toFloat(), Chunk.HEIGHT.toFloat(),
                )?.toInt() ?: continue

                for (y in 0..minOf(surfaceY - 1, 6)) {
                    if (getBlock(x, y, z) != BlockType.AIR) continue
                    setBlock(x, y, z, if (y == 0) BlockType.BEDROCK else BlockType.STONE)
                }
            }
        }
    }

    /** 测试用：铺设平坦/台阶地形 */
    internal fun setBlockForTest(worldX: Int, y: Int, worldZ: Int, type: BlockType) {
        setBlock(worldX, y, worldZ, type)
    }

    private fun setBlock(worldX: Int, y: Int, worldZ: Int, type: BlockType) {
        if (y !in 0 until Chunk.HEIGHT) return
        val (chunkX, chunkZ) = Chunk.worldToChunk(worldX, worldZ)
        val chunk = getChunk(chunkX, chunkZ) ?: return
        val (localX, localZ) = Chunk.worldToLocal(worldX, worldZ)
        chunk.setBlock(localX, y, localZ, type)
    }

    data class WorldBounds(
        val minX: Float,
        val maxX: Float,
        val minZ: Float,
        val maxZ: Float,
    )

    companion object {
        const val seed: Int = 1337
    }
}
