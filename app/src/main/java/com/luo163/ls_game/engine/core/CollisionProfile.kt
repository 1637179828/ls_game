package com.luo163.ls_game.engine.core

enum class CollisionShapeKind {
    NONE,
    FULL_BLOCK,
    HALF_SLAB,
    CUSTOM,
}

data class CollisionProfile(
    val shape: CollisionShapeKind,
    val bounds: Aabb = Aabb.fullBlock(),
    val participatesInCollision: Boolean = true,
) {
    fun supportsStanding(): Boolean =
        participatesInCollision && shape != CollisionShapeKind.NONE

    companion object {
        val NONE = CollisionProfile(
            shape = CollisionShapeKind.NONE,
            participatesInCollision = false,
        )
        val FULL_BLOCK = CollisionProfile(shape = CollisionShapeKind.FULL_BLOCK)
    }
}
