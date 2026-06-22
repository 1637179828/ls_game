package com.luo163.ls_game.engine.block

import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.core.BlockPos
import com.luo163.ls_game.engine.core.CollisionProfile
import com.luo163.ls_game.engine.entity.CollisionLayer
import com.luo163.ls_game.engine.entity.Entity

object BlockRegistry {
    private val definitions = mutableMapOf<BlockType, BlockDefinition>()

    init {
        registerDefaults()
    }

    fun register(definition: BlockDefinition) {
        definitions[definition.id] = definition
    }

    fun get(type: BlockType): BlockDefinition =
        definitions[type] ?: definitions[BlockType.AIR]!!

    fun blocksMovement(
        type: BlockType,
        layer: CollisionLayer = CollisionLayer.PLAYER,
    ): Boolean {
        return get(type).blocksMovement()
    }

    fun supportsStanding(type: BlockType): Boolean = get(type).supportsStanding()

    fun hasMesh(type: BlockType): Boolean = get(type).render.hasMesh

    fun isOpaque(type: BlockType): Boolean = get(type).render.opaque

    fun isFoliage(type: BlockType): Boolean = get(type).render.foliage

    fun isPlant(type: BlockType): Boolean = get(type).render.plant

    fun plantHeight(type: BlockType): Float =
        (get(type) as? PassablePlantBlockDefinition)?.plantHeight ?: 1f

    fun collisionProfile(
        world: World,
        pos: BlockPos,
        entity: Entity?,
    ): CollisionProfile {
        val def = get(world.getBlock(pos.x, pos.y, pos.z))
        return def.collisionAt(world, pos, entity)
    }

    fun blocksMovementAt(
        world: World,
        worldX: Int,
        y: Int,
        worldZ: Int,
        layer: CollisionLayer = CollisionLayer.PLAYER,
        entity: Entity? = null,
    ): Boolean {
        val type = world.getBlock(worldX, y, worldZ)
        if (!blocksMovement(type, layer)) return false
        val profile = collisionProfile(world, BlockPos(worldX, y, worldZ), entity)
        return profile.participatesInCollision
    }

    private fun registerDefaults() {
        register(AirBlockDefinition())
        register(SolidBlockDefinition(BlockType.GRASS, "草方块"))
        register(SolidBlockDefinition(BlockType.DIRT, "泥土"))
        register(SolidBlockDefinition(BlockType.STONE, "石头", hardness = 1.5f))
        register(SolidBlockDefinition(BlockType.LOG, "原木"))
        register(SolidFoliageBlockDefinition(BlockType.LEAVES, "树叶"))
        register(SolidBlockDefinition(BlockType.SAND, "沙子"))
        register(SolidBlockDefinition(BlockType.BEDROCK, "基岩", hardness = Float.MAX_VALUE))
        register(PassablePlantBlockDefinition(BlockType.SHORT_GRASS, "矮草", plantHeight = 0.85f))
        register(PassablePlantBlockDefinition(BlockType.FLOWER_RED, "红花", plantHeight = 0.95f))
        register(PassablePlantBlockDefinition(BlockType.FLOWER_YELLOW, "黄花", plantHeight = 0.95f))
        register(PassablePlantBlockDefinition(BlockType.FLOWER_WHITE, "白花", plantHeight = 0.95f))
    }
}
