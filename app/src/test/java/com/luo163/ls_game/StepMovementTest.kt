package com.luo163.ls_game

import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.entity.LivingEntity
import com.luo163.ls_game.engine.entity.PlayerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 1 格台阶：z<8 地面 40，z>=8 地面 41 */
class StepMovementTest {

    private lateinit var world: World
    private val collision get() = world.collisionWorld

    @Before
    fun setUp() {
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
    fun hasSupportBelowAfterStepDownOnLedge() {
        assertTrue(collision.hasSupportBelow(8.5f, 8.35f, 40f))
    }

    @Test
    fun hasSupportBelowOnOneBlockLedgeBeforeStepDown() {
        assertTrue(collision.hasSupportBelow(8.5f, 7.9f, 41f))
    }

    @Test
    fun stepUpTargetFindsOneBlockStep() {
        val belowY = 40f + PlayerEntity.HEIGHT
        val target = collision.findStepUpTarget(
            fromX = 8.5f, fromZ = 7.5f,
            toX = 8.5f, toZ = 7.65f,
            standingY = 40f, belowY = belowY,
            dirX = 0f, dirZ = 1f,
        )
        assertEquals(41f, target)
    }

    @Test
    fun stepDownTargetFindsOneBlockStep() {
        val belowY = 41f + PlayerEntity.HEIGHT
        val target = collision.findStepDownTarget(
            fromX = 8.5f, fromZ = 8.5f,
            toX = 8.5f, toZ = 8.35f,
            standingY = 41f, belowY = belowY,
            dirX = 0f, dirZ = -1f,
        )
        assertEquals(40f, target)
    }

    @Test
    fun aheadProbeDetectsOneBlockStepUp() {
        val belowY = 40f + PlayerEntity.HEIGHT
        val ahead = collision.findMaxGroundAhead(8.5f, 7.5f, belowY, dirX = 0f, dirZ = 1f)
        assertEquals(41f, ahead)
    }

    @Test
    fun aheadProbeDetectsOneBlockStepDown() {
        val belowY = 41f + PlayerEntity.HEIGHT
        val ahead = collision.findMinGroundAhead(8.5f, 8.5f, belowY, dirX = 0f, dirZ = -1f)
        assertEquals(40f, ahead)
    }

    @Test
    fun centerNotOverCliffOnOneBlockLedge() {
        assertFalse(collision.centerIsOverCliff(8.5f, 7.9f, 40f))
        assertFalse(collision.centerIsOverCliff(8.5f, 8.1f, 41f))
    }

    @Test
    fun standingHeightStaysOnHighBlockAtEdge() {
        val belowY = 41f + PlayerEntity.HEIGHT
        val h = collision.findStandingHeight(8.5f, 8.1f, belowY, feetY = 41f)
        assertEquals(41f, h)
    }

    @Test
    fun groundAlongMoveFindsStepUp() {
        val belowY = 40f + PlayerEntity.HEIGHT
        val (max, min) = collision.findGroundAlongMove(
            fromX = 8.5f, fromZ = 7.5f,
            toX = 8.5f, toZ = 7.65f,
            belowY = belowY,
            dirX = 0f, dirZ = 1f,
        )
        assertTrue(max >= 41f - LivingEntity.STEP_TOLERANCE)
        assertEquals(40f, min, 0.01f)
    }
}
