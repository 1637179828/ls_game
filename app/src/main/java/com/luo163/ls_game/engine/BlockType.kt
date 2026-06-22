package com.luo163.ls_game.engine

import com.luo163.ls_game.engine.block.BlockRegistry

enum class BlockType(val id: Int) {
    AIR(0),
    GRASS(1),
    DIRT(2),
    STONE(3),
    LOG(4),
    LEAVES(5),
    SAND(6),
    BEDROCK(7),
    /** 矮草：可穿过，十字面，高约 0.45 格 */
    SHORT_GRASS(8),
    /** 花朵：可穿过，十字面，高约 0.55 格 */
    FLOWER_RED(9),
    FLOWER_YELLOW(10),
    FLOWER_WHITE(11),
    ;

    /** 是否阻挡移动（读 BlockRegistry） */
    val isSolid: Boolean
        get() = BlockRegistry.blocksMovement(this)

    /** 是否有 mesh 几何体 */
    val hasMesh: Boolean
        get() = BlockRegistry.hasMesh(this)

    /** 不透明方块：相邻时不渲染共享面 */
    val isOpaque: Boolean
        get() = BlockRegistry.isOpaque(this)

    companion object {
        fun fromId(id: Int): BlockType =
            entries.find { it.id == id } ?: AIR
    }
}

enum class BlockFace {
    TOP,
    BOTTOM,
    NORTH,
    SOUTH,
    EAST,
    WEST,
}

data class Rgb(val r: Float, val g: Float, val b: Float)

object BlockColors {
    private val grassTop = Rgb(0.30f, 0.78f, 0.22f)
    private val grassSide = Rgb(0.45f, 0.68f, 0.25f)
    private val dirt = Rgb(0.62f, 0.42f, 0.24f)
    private val stone = Rgb(0.60f, 0.60f, 0.64f)
    private val logTop = Rgb(0.78f, 0.58f, 0.30f)
    private val logSide = Rgb(0.50f, 0.32f, 0.14f)
    private val leaves = Rgb(0.18f, 0.62f, 0.14f)
    private val sand = Rgb(0.92f, 0.84f, 0.48f)
    private val bedrock = Rgb(0.32f, 0.32f, 0.34f)
    private val shortGrass = Rgb(0.45f, 1.00f, 0.35f)
    private val flowerRed = Rgb(1.00f, 0.30f, 0.40f)
    private val flowerYellow = Rgb(1.00f, 0.98f, 0.20f)
    private val flowerWhite = Rgb(1.00f, 1.00f, 1.00f)

    fun colorFor(block: BlockType, face: BlockFace): Rgb {
        return when (block) {
            BlockType.GRASS -> when (face) {
                BlockFace.TOP -> grassTop
                BlockFace.BOTTOM -> dirt
                else -> grassSide
            }
            BlockType.DIRT -> dirt
            BlockType.STONE -> stone
            BlockType.LOG -> when (face) {
                BlockFace.TOP, BlockFace.BOTTOM -> logTop
                else -> logSide
            }
            BlockType.LEAVES -> leaves
            BlockType.SAND -> sand
            BlockType.BEDROCK -> bedrock
            BlockType.SHORT_GRASS -> shortGrass
            BlockType.FLOWER_RED -> flowerRed
            BlockType.FLOWER_YELLOW -> flowerYellow
            BlockType.FLOWER_WHITE -> flowerWhite
            BlockType.AIR -> Rgb(0f, 0f, 0f)
        }
    }
}
