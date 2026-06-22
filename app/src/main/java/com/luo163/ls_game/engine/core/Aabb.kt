package com.luo163.ls_game.engine.core

data class Aabb(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
) {
    fun intersects(other: Aabb): Boolean =
        maxX > other.minX && minX < other.maxX &&
            maxY > other.minY && minY < other.maxY &&
            maxZ > other.minZ && minZ < other.maxZ

    fun atWorldOffset(worldX: Int, worldY: Int, worldZ: Int): Aabb =
        Aabb(
            minX + worldX,
            minY + worldY,
            minZ + worldZ,
            maxX + worldX,
            maxY + worldY,
            maxZ + worldZ,
        )

    companion object {
        fun fullBlock(): Aabb = Aabb(0f, 0f, 0f, 1f, 1f, 1f)

        fun fromEntityCenter(
            centerX: Float,
            feetY: Float,
            centerZ: Float,
            halfWidth: Float,
            height: Float,
            bodyInset: Float = 0f,
        ): Aabb = Aabb(
            minX = centerX - halfWidth,
            minY = feetY + bodyInset,
            minZ = centerZ - halfWidth,
            maxX = centerX + halfWidth,
            maxY = feetY + height,
            maxZ = centerZ + halfWidth,
        )
    }
}
