package com.luo163.ls_game.engine

class Chunk(val chunkX: Int, val chunkZ: Int) {
    val blocks = IntArray(SIZE * HEIGHT * SIZE)

    fun index(localX: Int, y: Int, localZ: Int): Int =
        y * SIZE * SIZE + localZ * SIZE + localX

    fun getBlock(localX: Int, y: Int, localZ: Int): BlockType {
        if (!inBounds(localX, y, localZ)) return BlockType.AIR
        return BlockType.fromId(blocks[index(localX, y, localZ)])
    }

    fun setBlock(localX: Int, y: Int, localZ: Int, type: BlockType) {
        if (!inBounds(localX, y, localZ)) return
        blocks[index(localX, y, localZ)] = type.id
        isDirty = true
    }

    fun inBounds(localX: Int, y: Int, localZ: Int): Boolean =
        localX in 0 until SIZE && y in 0 until HEIGHT && localZ in 0 until SIZE

    var isDirty: Boolean = true

    val worldOriginX: Int get() = chunkX * SIZE
    val worldOriginZ: Int get() = chunkZ * SIZE

    companion object {
        const val SIZE = 16
        const val HEIGHT = 64

        fun worldToChunk(worldX: Int, worldZ: Int): Pair<Int, Int> =
            floorDiv(worldX, SIZE) to floorDiv(worldZ, SIZE)

        fun worldToLocal(worldX: Int, worldZ: Int): Pair<Int, Int> =
            floorMod(worldX, SIZE) to floorMod(worldZ, SIZE)

        private fun floorDiv(a: Int, b: Int): Int = Math.floorDiv(a, b)
        private fun floorMod(a: Int, b: Int): Int = Math.floorMod(a, b)
    }
}
