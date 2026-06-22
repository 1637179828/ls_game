package com.luo163.ls_game

import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.PlayerPhysicsDebug
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.entity.LivingEntity
import com.luo163.ls_game.engine.entity.PlayerEntity
import com.luo163.ls_game.engine.spatial.CollisionFilter
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** 下坡 1 格台阶时的水平碰撞探测 */
class StepDownCollisionTest {

    private lateinit var world: World
    private val collision get() = world.collisionWorld

    @Before
    fun setUp() {
        PlayerPhysicsDebug.enabled = false
        world = World(radius = 0)
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                for (y in 0 until 50) {
                    world.setBlockForTest(x, y, z, BlockType.AIR)
                }
                world.setBlockForTest(x, 0, z, BlockType.BEDROCK)
                if (z < 8) {
                    world.setBlockForTest(x, 39, z, BlockType.GRASS)
                } else {
                    world.setBlockForTest(x, 39, z, BlockType.DIRT)
                    world.setBlockForTest(x, 40, z, BlockType.GRASS)
                }
            }
        }
    }

    @Test
    fun horizontalMoveAtStepDownHeightIsClear() {
        val feetY = 40f
        val targetX = 8.5f
        val targetZ = 8.35f
        val ledgeCutoff = feetY + LivingEntity.STEP_HEIGHT + 0.5f
        val hit = collision.findAabbCollision(
            px = targetX,
            feetY = feetY,
            pz = targetZ,
            halfWidth = PlayerEntity.HALF_WIDTH,
            bodyInset = 0f,
            filter = CollisionFilter(
                ignoreGroundBlock = true,
                ignoreLedgeBelowY = ledgeCutoff,
                ignoreLedgeFacesFully = true,
                moveDirX = 0f,
                moveDirZ = -1f,
            ),
        )
        assertNull("下坡水平移动不应被挡住: $hit", hit)
    }
}
