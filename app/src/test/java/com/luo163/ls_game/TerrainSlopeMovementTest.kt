package com.luo163.ls_game

import com.luo163.ls_game.engine.GameCamera
import com.luo163.ls_game.engine.GameInput
import com.luo163.ls_game.engine.PlayerController
import com.luo163.ls_game.engine.PlayerPhysicsDebug
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.WorldGenerator
import com.luo163.ls_game.engine.BlockType
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 真实地形生成：相邻高度差 ≤1，玩家应能沿坡移动 */
class TerrainSlopeMovementTest {

    private lateinit var world: World
    private lateinit var input: GameInput
    private lateinit var camera: GameCamera
    private lateinit var player: PlayerController

    @Before
    fun setUp() {
        PlayerPhysicsDebug.enabled = false
        world = World(radius = 0)
        input = GameInput()
        camera = GameCamera()
        player = PlayerController(world)
        camera.yaw = 0f
        camera.pitch = 0f
    }

    private fun tick(forward: Float, seconds: Float = 0.05f) {
        input.setMove(forward, 0f)
        player.update(input, camera, seconds)
    }

    @Test
    fun adjacentTerrainHeightsDifferByAtMostOne() {
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                val h = WorldGenerator.surfaceHeightAt(x, z, World.seed)
                for ((dx, dz) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nh = WorldGenerator.surfaceHeightAt(x + dx, z + dz, World.seed)
                    assertTrue(
                        "($x,$z) h=$h vs neighbor h=$nh",
                        kotlin.math.abs(h - nh) <= 1,
                    )
                }
            }
        }
    }

    @Test
    fun playerWalksAlongGeneratedSlope() {
        val startZ = 2
        val startX = 8
        val startH = WorldGenerator.surfaceHeightAt(startX, startZ, World.seed)
        player.x = startX + 0.5f
        player.z = startZ + 0.5f
        player.y = startH.toFloat() + 1f

        repeat(100) { tick(forward = 1f) }

        assertTrue("应沿 +Z 前进 z=${player.z}", player.z > startZ + 1.5f)
        assertTrue(
            "脚位应随地形变化 y=${player.y} start=${startH + 1f}",
            player.y >= startH.toFloat() + 0.5f,
        )
    }

    /** 人工坡面（无树木）：与 PlayerMovementIntegrationTest 相同坡形 */
    @Test
    fun playerWalksHandBuiltSlope() {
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
        val startZ = 2
        val startH = 34 + startZ / 2
        player.x = 8.5f
        player.y = startH.toFloat() + 1f
        player.z = startZ + 0.5f

        repeat(80) { tick(forward = 1f) }

        assertTrue("坡面应前进 z=${player.z}", player.z > startZ + 2f)
        assertTrue("坡面应抬高 y=${player.y}", player.y > startH.toFloat() + 1.5f)
    }
}
