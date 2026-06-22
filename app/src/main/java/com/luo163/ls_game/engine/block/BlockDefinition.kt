package com.luo163.ls_game.engine.block

import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.core.BlockPos
import com.luo163.ls_game.engine.core.CollisionProfile
import com.luo163.ls_game.engine.core.Passability
import com.luo163.ls_game.engine.core.PassabilityProvider
import com.luo163.ls_game.engine.core.RenderProfile
import com.luo163.ls_game.engine.entity.Entity

open class BlockDefinition(
    val id: BlockType,
    val displayName: String,
    private val passability: Passability,
    val collision: CollisionProfile,
    val render: RenderProfile,
    val hardness: Float = 1f,
) : PassabilityProvider {

    override fun passability(): Passability = passability

    fun blocksMovement(): Boolean =
        passability.blocksMovement() && collision.participatesInCollision

    fun supportsStanding(): Boolean = collision.supportsStanding()

    /** 子类可覆盖：门、活板等动态碰撞 */
    open fun collisionAt(
        world: World,
        pos: BlockPos,
        entity: Entity?,
    ): CollisionProfile = collision
}

/** 固体方块：不可穿过，整格碰撞 */
open class SolidBlockDefinition(
    id: BlockType,
    displayName: String,
    hardness: Float = 1f,
    render: RenderProfile = RenderProfile.SOLID,
) : BlockDefinition(
    id = id,
    displayName = displayName,
    passability = Passability.IMPASSABLE,
    collision = CollisionProfile.FULL_BLOCK,
    render = render,
    hardness = hardness,
)

/** 固体树叶：不可穿过，透明 foliage 渲染 */
open class SolidFoliageBlockDefinition(
    id: BlockType,
    displayName: String,
    hardness: Float = 0.2f,
) : BlockDefinition(
    id = id,
    displayName = displayName,
    passability = Passability.IMPASSABLE,
    collision = CollisionProfile.FULL_BLOCK,
    render = RenderProfile.FOLIAGE,
    hardness = hardness,
)

/** 可穿过装饰方块：矮草、花等十字面植物 */
open class PassablePlantBlockDefinition(
    id: BlockType,
    displayName: String,
    val plantHeight: Float,
) : BlockDefinition(
    id = id,
    displayName = displayName,
    passability = Passability.PASSABLE,
    collision = CollisionProfile.NONE,
    render = RenderProfile.PLANT,
    hardness = 0f,
)

/** 可穿过装饰方块：高草等（整格 foliage，预留） */
open class PassableFoliageBlockDefinition(
    id: BlockType,
    displayName: String,
) : BlockDefinition(
    id = id,
    displayName = displayName,
    passability = Passability.PASSABLE,
    collision = CollisionProfile.NONE,
    render = RenderProfile.FOLIAGE,
    hardness = 0.2f,
)

/** 空气 */
class AirBlockDefinition : BlockDefinition(
    id = BlockType.AIR,
    displayName = "空气",
    passability = Passability.FREE,
    collision = CollisionProfile.NONE,
    render = RenderProfile.NONE,
)
