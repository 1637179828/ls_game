package com.luo163.ls_game

import com.luo163.ls_game.engine.PlayerPhysicsDebug
import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.GameCamera
import com.luo163.ls_game.engine.GameInput
import com.luo163.ls_game.engine.PlayerController
import com.luo163.ls_game.engine.World
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 玩家整链路：1 格台阶 z<8 地面 40，z>=8 地面 41 */
class PlayerMovementIntegrationTest {

    private lateinit var world: World
    private lateinit var input: GameInput
    private lateinit var camera: GameCamera
    private lateinit var player: PlayerController

    @Before
    fun setUp() {
        PlayerPhysicsDebug.enabled = false
        world = World(radius = 0)
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                for (y in 0 until 128) {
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
        input = GameInput()
        camera = GameCamera()
        player = PlayerController(world)
        camera.yaw = 0f
        camera.pitch = 0f
    }

    private fun tick(forward: Float, right: Float = 0f, seconds: Float = 0.05f) {
        input.setMove(forward, right)
        player.update(input, camera, seconds)
    }

    @Test
    fun playerStaysGroundedOnFlatTerrain() {
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                for (y in 0 until 128) {
                    world.setBlockForTest(x, y, z, BlockType.AIR)
                }
                world.setBlockForTest(x, 0, z, BlockType.BEDROCK)
                world.setBlockForTest(x, 39, z, BlockType.GRASS)
            }
        }
        player.x = 8.5f
        player.y = 40f
        player.z = 8f

        repeat(30) { tick(forward = -1f) }

        assertTrue("平地应能移动 z=${player.z}", player.z < 7.5f)
        assertTrue("平地不应浮空 y=${player.y}", player.y < 40.3f)
        assertTrue("平地不应下陷 y=${player.y}", player.y > 39.7f)
    }

    @Test
    fun playerWalksUpTerrainRamp() {
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                val height = 34 + z / 2
                for (y in 0 until 128) {
                    world.setBlockForTest(x, y, z, BlockType.AIR)
                }
                world.setBlockForTest(x, 0, z, BlockType.BEDROCK)
                world.setBlockForTest(x, height - 1, z, BlockType.DIRT)
                world.setBlockForTest(x, height, z, BlockType.GRASS)
            }
        }
        player.x = 8.5f
        player.y = 35f
        player.z = 2f

        repeat(80) { tick(forward = 1f) }

        assertTrue("上坡应前进 z=${player.z}", player.z > 4f)
        assertTrue("上坡应抬高 y=${player.y}", player.y > 35.5f)
    }

    @Test
    fun playerWalksUpOneBlockStep() {
        player.x = 8.5f
        player.y = 40f
        player.z = 7.2f

        repeat(40) { tick(forward = 1f) }

        assertTrue("应向前移动 z=${player.z}", player.z > 7.5f)
        assertTrue("应走上高台 y=${player.y}", player.y >= 40.8f)
    }

    @Test
    fun playerWalksDownOneBlockStep() {
        player.x = 8.5f
        player.y = 41f
        player.z = 8.5f

        repeat(40) { tick(forward = -1f) }

        assertTrue("应向后移动 z=${player.z}", player.z < 8.2f)
        assertTrue("应走下高台 y=${player.y}", player.y <= 40.2f)
    }

    /** 规则 §3.4：前方落差 ≥3 格时允许走出悬崖，不卡边 */
    @Test
    fun playerWalksOffThreeBlockCliff() {
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                for (y in 0 until 128) {
                    world.setBlockForTest(x, y, z, BlockType.AIR)
                }
                world.setBlockForTest(x, 0, z, BlockType.BEDROCK)
                if (z < 8) {
                    world.setBlockForTest(x, 39, z, BlockType.GRASS)
                } else {
                    world.setBlockForTest(x, 36, z, BlockType.GRASS)
                }
            }
        }
        player.x = 8.5f
        player.y = 40f
        player.z = 7.5f

        repeat(40) { tick(forward = 1f) }

        assertTrue("应走出高台 z=${player.z}", player.z > 7.9f)
        assertTrue(
            "走出悬崖后应前进并下落 z=${player.z} y=${player.y}",
            player.z > 8.0f || player.y < 39.5f,
        )
    }
}
