package com.luo163.ls_game.engine

import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

object WorldGenerator {

    private var smoothedHeights: Map<Long, Int>? = null

    /** 世界加载前预计算平滑高度图，保证相邻格高度差 ≤1（规则 §5.2） */
    fun prepareWorldHeights(
        minX: Int,
        maxX: Int,
        minZ: Int,
        maxZ: Int,
        seed: Int,
    ) {
        smoothedHeights = buildSmoothedHeightMap(minX, maxX, minZ, maxZ, seed)
    }

    fun generate(chunk: Chunk, seed: Int) {
        val baseX = chunk.worldOriginX
        val baseZ = chunk.worldOriginZ
        val random = Random(seed xor (chunk.chunkX * 734287) xor (chunk.chunkZ * 912271))

        for (localX in 0 until Chunk.SIZE) {
            for (localZ in 0 until Chunk.SIZE) {
                val worldX = baseX + localX
                val worldZ = baseZ + localZ
                val height = terrainHeight(worldX, worldZ, seed).coerceIn(4, Chunk.HEIGHT - 2)

                for (y in 0 until Chunk.HEIGHT) {
                    val block = when {
                        y == 0 -> BlockType.BEDROCK
                        y > height -> BlockType.AIR
                        y == height -> if (height < 30) BlockType.SAND else BlockType.GRASS
                        y > height - 3 -> BlockType.DIRT
                        y < 6 -> BlockType.STONE
                        else -> BlockType.STONE
                    }
                    chunk.setBlock(localX, y, localZ, block)
                }
            }
        }

        for (localX in 2 until Chunk.SIZE - 2) {
            for (localZ in 2 until Chunk.SIZE - 2) {
                if (random.nextFloat() > 0.04f) continue
                val worldX = baseX + localX
                val worldZ = baseZ + localZ
                val surfaceY = terrainHeight(worldX, worldZ, seed)
                if (surfaceY < 30) continue
                placeTree(chunk, localX, surfaceY, localZ, random)
            }
        }

        placeSurfaceDecorations(chunk, seed)

        chunk.isDirty = true
    }

    internal fun surfaceHeightAt(worldX: Int, worldZ: Int, seed: Int): Int =
        terrainHeight(worldX, worldZ, seed)

    private fun terrainHeight(worldX: Int, worldZ: Int, seed: Int): Int {
        smoothedHeights?.let { map ->
            return map[heightKey(worldX, worldZ)]
                ?: terrainHeightRaw(worldX, worldZ, seed).coerceIn(4, Chunk.HEIGHT - 2)
        }
        return terrainHeightRaw(worldX, worldZ, seed).coerceIn(4, Chunk.HEIGHT - 2)
    }

    private fun buildSmoothedHeightMap(
        minX: Int,
        maxX: Int,
        minZ: Int,
        maxZ: Int,
        seed: Int,
    ): Map<Long, Int> {
        val pad = 1
        val x0 = minX - pad
        val x1 = maxX + pad
        val z0 = minZ - pad
        val z1 = maxZ + pad
        val raw = HashMap<Long, Int>()
        val smooth = HashMap<Long, Int>()
        for (x in x0..x1) {
            for (z in z0..z1) {
                val h = terrainHeightRaw(x, z, seed).coerceIn(4, Chunk.HEIGHT - 2)
                val key = heightKey(x, z)
                raw[key] = h
                smooth[key] = h
            }
        }
        repeat(SMOOTH_PASSES) {
            val next = HashMap(smooth)
            for (x in x0..x1) {
                for (z in z0..z1) {
                    var h = smooth[heightKey(x, z)] ?: continue
                    for ((dx, dz) in NEIGHBOR_OFFSETS) {
                        val neighbor = smooth[heightKey(x + dx, z + dz)] ?: h
                        h = h.coerceIn(neighbor - 1, neighbor + 1)
                    }
                    next[heightKey(x, z)] = h
                }
            }
            smooth.clear()
            smooth.putAll(next)
        }
        return smooth
    }

    private fun heightKey(worldX: Int, worldZ: Int): Long =
        (worldX.toLong() shl 32) or (worldZ.toLong() and 0xFFFFFFFFL)

    private const val SMOOTH_PASSES = 16

    private fun terrainHeightRaw(worldX: Int, worldZ: Int, seed: Int): Int {
        val nx = (worldX + seed) * 0.04f
        val nz = (worldZ + seed) * 0.04f
        val large = fbm(nx, nz, 3) * 10f
        val small = fbm(nx * 3.1f, nz * 3.1f, 2) * 3f
        return floor(34f + large + small).toInt()
    }

    private val NEIGHBOR_OFFSETS = arrayOf(
        1 to 0,
        -1 to 0,
        0 to 1,
        0 to -1,
    )

    private fun fbm(x: Float, z: Float, octaves: Int): Float {
        var amplitude = 1f
        var frequency = 1f
        var total = 0f
        var maxValue = 0f
        repeat(octaves) {
            total += smoothNoise(x * frequency, z * frequency) * amplitude
            maxValue += amplitude
            amplitude *= 0.5f
            frequency *= 2f
        }
        return total / maxValue
    }

    private fun smoothNoise(x: Float, z: Float): Float {
        val x0 = floor(x).toInt()
        val z0 = floor(z).toInt()
        val fx = x - x0
        val fz = z - z0
        val sx = fade(fx)
        val sz = fade(fz)

        val n00 = hashNoise(x0, z0)
        val n10 = hashNoise(x0 + 1, z0)
        val n01 = hashNoise(x0, z0 + 1)
        val n11 = hashNoise(x0 + 1, z0 + 1)

        val ix0 = lerp(n00, n10, sx)
        val ix1 = lerp(n01, n11, sx)
        return lerp(ix0, ix1, sz)
    }

    private fun hashNoise(x: Int, z: Int): Float {
        val value = sin(x * 127.1f + z * 311.7f) * 43758.5453f
        return value - floor(value)
    }

    private fun fade(t: Float): Float = t * t * (3f - 2f * t)
    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun placeSurfaceDecorations(chunk: Chunk, seed: Int) {
        val baseX = chunk.worldOriginX
        val baseZ = chunk.worldOriginZ

        for (localX in 0 until Chunk.SIZE) {
            for (localZ in 0 until Chunk.SIZE) {
                val worldX = baseX + localX
                val worldZ = baseZ + localZ
                val surfaceY = terrainHeight(worldX, worldZ, seed)
                    .coerceIn(4, Chunk.HEIGHT - 2)
                if (chunk.getBlock(localX, surfaceY, localZ) != BlockType.GRASS) continue
                if (chunk.getBlock(localX, surfaceY + 1, localZ) != BlockType.AIR) continue
                if (chunk.getBlock(localX, surfaceY + 1, localZ) == BlockType.LOG) continue

                val density = fbm(worldX * 0.11f + seed * 0.01f, worldZ * 0.11f + seed * 0.01f, 2)
                val roll = hashNoise(worldX + seed * 3, worldZ + seed * 7)

                val flowerChance = 0.10f + density * 0.08f
                val grassChance = 0.45f + density * 0.50f

                when {
                    roll < flowerChance -> {
                        val variant = (hashNoise(worldX * 2, worldZ * 2 + seed) * 3f).toInt()
                        val flower = when (variant) {
                            0 -> BlockType.FLOWER_RED
                            1 -> BlockType.FLOWER_YELLOW
                            else -> BlockType.FLOWER_WHITE
                        }
                        chunk.setBlock(localX, surfaceY + 1, localZ, flower)
                    }
                    roll < flowerChance + grassChance -> {
                        chunk.setBlock(localX, surfaceY + 1, localZ, BlockType.SHORT_GRASS)
                    }
                }
            }
        }
    }

    private fun placeTree(chunk: Chunk, x: Int, surfaceY: Int, z: Int, random: Random) {
        val trunkHeight = random.nextInt(4, 6)
        for (dy in 1..trunkHeight) {
            val y = surfaceY + dy
            if (y >= Chunk.HEIGHT) break
            chunk.setBlock(x, y, z, BlockType.LOG)
        }

        val crownBase = surfaceY + trunkHeight - 1
        for (dx in -2..2) {
            for (dz in -2..2) {
                for (dy in 0..3) {
                    if (kotlin.math.abs(dx) == 2 && kotlin.math.abs(dz) == 2 && dy > 1) continue
                    val lx = x + dx
                    val lz = z + dz
                    val ly = crownBase + dy
                    if (!chunk.inBounds(lx, ly, lz)) continue
                    val current = chunk.getBlock(lx, ly, lz)
                    if (current == BlockType.AIR || current == BlockType.LEAVES) {
                        chunk.setBlock(lx, ly, lz, BlockType.LEAVES)
                    }
                }
            }
        }
    }
}
