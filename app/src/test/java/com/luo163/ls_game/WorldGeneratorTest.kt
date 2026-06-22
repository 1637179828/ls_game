package com.luo163.ls_game

import com.luo163.ls_game.engine.Chunk
import com.luo163.ls_game.engine.MeshBuilder
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.WorldGenerator
import com.luo163.ls_game.engine.block.BlockRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldGeneratorTest {

    @Test
    fun generatesSurfacePlants() {
        var plantBlocks = 0
        repeat(5) { cx ->
            repeat(5) { cz ->
                val chunk = Chunk(cx, cz)
                WorldGenerator.generate(chunk, World.seed)
                for (lx in 0 until Chunk.SIZE) {
                    for (ly in 0 until Chunk.HEIGHT) {
                        for (lz in 0 until Chunk.SIZE) {
                            if (BlockRegistry.isPlant(chunk.getBlock(lx, ly, lz))) {
                                plantBlocks++
                            }
                        }
                    }
                }
            }
        }
        assertTrue("应生成地表植物，实际=$plantBlocks", plantBlocks > 50)
    }

    @Test
    fun buildsPlantMeshVertices() {
        val world = World(radius = 1)
        var plantVertices = 0
        for (chunk in world.allChunks()) {
            val data = MeshBuilder.buildChunkMesh(chunk, world)
            plantVertices += data.plants.size
        }
        assertTrue("植物 mesh 应有顶点，实际=${plantVertices / 9}", plantVertices > 100)
    }
}
