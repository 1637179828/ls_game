package com.luo163.ls_game.engine.entity

import com.luo163.ls_game.engine.core.Aabb

abstract class Entity(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
) {
    abstract val halfWidth: Float
    abstract val height: Float
    abstract val collisionLayer: CollisionLayer

    open fun blocksMovement(): Boolean = true

    fun boundingBox(bodyInset: Float = 0f): Aabb =
        Aabb.fromEntityCenter(x, y, z, halfWidth, height, bodyInset)
}
