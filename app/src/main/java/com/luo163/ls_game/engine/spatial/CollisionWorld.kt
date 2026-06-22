package com.luo163.ls_game.engine.spatial

import com.luo163.ls_game.engine.BlockType
import com.luo163.ls_game.engine.Chunk
import com.luo163.ls_game.engine.PlayerPhysicsDebug
import com.luo163.ls_game.engine.World
import com.luo163.ls_game.engine.block.BlockRegistry
import com.luo163.ls_game.engine.core.Aabb
import com.luo163.ls_game.engine.entity.LivingEntity
import com.luo163.ls_game.engine.entity.PlayerEntity
import kotlin.math.floor
import kotlin.math.sign

class CollisionWorld(private val world: World) {

    private val footProbes = arrayOf(
        0f to 0f,
        -HALF_FOOT to 0f,
        HALF_FOOT to 0f,
        0f to -HALF_FOOT,
        0f to HALF_FOOT,
    )

    fun blocksMovementAt(
        worldX: Int,
        y: Int,
        worldZ: Int,
        filter: CollisionFilter = CollisionFilter.DEFAULT,
    ): Boolean = BlockRegistry.blocksMovementAt(
        world = world,
        worldX = worldX,
        y = y,
        worldZ = worldZ,
        layer = filter.layer,
        entity = filter.entity,
    )

    /** 向下找可站立方块顶面；找不到返回 null（不再用 startY+1 误报） */
    fun findGroundBelowOrNull(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        maxDrop: Float = 64f,
    ): Float? {
        val bx = floor(worldX).toInt()
        val bz = floor(worldZ).toInt()
        val startY = floor(belowY).toInt().coerceIn(0, Chunk.HEIGHT - 1)
        val minY = kotlin.math.floor(startY - maxDrop).toInt().coerceAtLeast(0)

        for (y in startY downTo minY) {
            if (BlockRegistry.supportsStanding(world.getBlock(bx, y, bz))) {
                return y + 1f
            }
        }
        return null
    }

    /** @deprecated 探针/支撑请用 [findGroundBelowOrNull]；此 fallback 仅兼容非物理路径 */
    fun findGroundBelow(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        maxDrop: Float = 64f,
    ): Float = findGroundBelowOrNull(worldX, worldZ, belowY, maxDrop)
        ?: 1f

    /** 脚下方是否有支撑（悬崖判定核心） */
    fun hasSupportBelow(
        worldX: Float,
        worldZ: Float,
        feetY: Float,
        maxGap: Float = SUPPORT_MAX_GAP,
        maxDrop: Float = SUPPORT_MAX_DROP,
    ): Boolean {
        for ((ox, oz) in footProbes) {
            if (hasSupportAt(worldX + ox, worldZ + oz, feetY, maxGap, maxDrop)) return true
        }
        return false
    }

    private fun hasSupportAt(
        worldX: Float,
        worldZ: Float,
        feetY: Float,
        maxGap: Float,
        maxDrop: Float,
    ): Boolean {
        val support = findSupportSurfaceAtFeet(worldX, worldZ, feetY, maxGap, maxDrop) ?: return false
        if (feetY >= support - maxGap && feetY <= support + maxGap) return true
        return feetY > support &&
            feetY - support <= LivingEntity.STEP_HEIGHT + LivingEntity.STEP_TOLERANCE
    }

    /** 脚下可站立的最高表面（顶面 ≤ 脚位+容差），避免下坡时误取高一层方块顶面 */
    private fun findSupportSurfaceAtFeet(
        worldX: Float,
        worldZ: Float,
        feetY: Float,
        maxGap: Float,
        maxDrop: Float,
    ): Float? {
        val bx = floor(worldX).toInt()
        val bz = floor(worldZ).toInt()
        val searchTop = floor(feetY + maxGap).toInt().coerceIn(0, Chunk.HEIGHT - 1)
        val minY = kotlin.math.floor(
            feetY - LivingEntity.STEP_HEIGHT - LivingEntity.STEP_TOLERANCE,
        ).toInt().coerceAtLeast(0)
        for (y in searchTop downTo minY) {
            if (!BlockRegistry.supportsStanding(world.getBlock(bx, y, bz))) continue
            val top = y + 1f
            if (top <= feetY + maxGap + 0.01f) return top
        }
        return null
    }

    /** 中心探针：脚下实际支撑落差 ≥ 阈值才坠落（与 hasSupportBelow 一致） */
    fun centerIsOverCliff(worldX: Float, worldZ: Float, feetY: Float): Boolean {
        val support = findSupportSurfaceAtFeet(
            worldX, worldZ, feetY, SUPPORT_MAX_GAP, SUPPORT_MAX_DROP,
        ) ?: return true
        return feetY - support >= LivingEntity.CLIFF_DROP_THRESHOLD - 0.01f
    }

    /** 移动方向前方最高地面（跨块采样） */
    fun findMaxGroundAhead(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        dirX: Float,
        dirZ: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? {
        if (dirX == 0f && dirZ == 0f) return null
        val ax = kotlin.math.sign(dirX)
        val az = kotlin.math.sign(dirZ)
        var maxH: Float? = null
        for (dist in floatArrayOf(0.32f, 0.52f, 0.72f)) {
            val h = findCenterGroundHeight(worldX + ax * dist, worldZ + az * dist, belowY, maxDrop)
            if (h != null) maxH = if (maxH == null) h else maxOf(maxH, h)
        }
        val nextBx = floor(worldX + ax * 0.51f).toInt()
        val nextBz = floor(worldZ + az * 0.51f).toInt()
        findCenterGroundHeight(nextBx + 0.5f, nextBz + 0.5f, belowY, maxDrop)?.let { h ->
            maxH = if (maxH == null) h else maxOf(maxH, h)
        }
        return maxH
    }

    /** 移动方向前方最低地面 */
    fun findMinGroundAhead(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        dirX: Float,
        dirZ: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? {
        if (dirX == 0f && dirZ == 0f) return null
        val ax = kotlin.math.sign(dirX)
        val az = kotlin.math.sign(dirZ)
        var minH: Float? = null
        for (dist in floatArrayOf(0.32f, 0.52f, 0.72f)) {
            val h = findCenterGroundHeight(worldX + ax * dist, worldZ + az * dist, belowY, maxDrop)
            if (h != null) minH = if (minH == null) h else minOf(minH, h)
        }
        val nextBx = floor(worldX + ax * 0.51f).toInt()
        val nextBz = floor(worldZ + az * 0.51f).toInt()
        findCenterGroundHeight(nextBx + 0.5f, nextBz + 0.5f, belowY, maxDrop)?.let { h ->
            minH = if (minH == null) h else minOf(minH, h)
        }
        return minH
    }

    /**
     * 沿移动路径采样地面：上坡取最高、下坡取最低。
     * 解决「目标点尚未跨入高台列」时 stepUp=0 的问题。
     */
    fun findGroundAlongMove(
        fromX: Float,
        fromZ: Float,
        toX: Float,
        toZ: Float,
        belowY: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
        dirX: Float = 0f,
        dirZ: Float = 0f,
    ): Pair<Float, Float> {
        val heights = mutableListOf<Float>()
        for (i in 1..4) {
            val t = i / 4f
            val px = fromX + (toX - fromX) * t
            val pz = fromZ + (toZ - fromZ) * t
            findCenterGroundHeight(px, pz, belowY, maxDrop)?.let { heights.add(it) }
        }
        findCenterGroundHeight(toX, toZ, belowY, maxDrop)?.let { heights.add(it) }

        val ahead = LivingEntity.HORIZONTAL_HALF_WIDTH + 0.35f
        if (dirX != 0f || dirZ != 0f) {
            val ax = kotlin.math.sign(dirX)
            val az = kotlin.math.sign(dirZ)
            findCenterGroundHeight(fromX + ax * ahead, fromZ + az * ahead, belowY, maxDrop)
                ?.let { heights.add(it) }
            findCenterGroundHeight(toX + ax * ahead, toZ + az * ahead, belowY, maxDrop)
                ?.let { heights.add(it) }
        }

        if (heights.isEmpty()) {
            val fallback = findWalkTargetHeight(toX, toZ, belowY)
            return fallback to fallback
        }
        if (dirX != 0f || dirZ != 0f) {
            findMaxGroundAhead(fromX, fromZ, belowY, dirX, dirZ, maxDrop)?.let { heights.add(it) }
            findMinGroundAhead(fromX, fromZ, belowY, dirX, dirZ, maxDrop)?.let { heights.add(it) }
        }
        return heights.max() to heights.min()
    }

    /** 可自动走上的最近高台（≤1 格），取满足条件的最低高度 */
    fun findStepUpTarget(
        fromX: Float,
        fromZ: Float,
        toX: Float,
        toZ: Float,
        standingY: Float,
        belowY: Float,
        dirX: Float,
        dirZ: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? {
        val (maxH, minH) = findGroundAlongMove(fromX, fromZ, toX, toZ, belowY, maxDrop, dirX, dirZ)
        val heights = mutableListOf(maxH, minH)
        findMaxGroundAhead(fromX, fromZ, belowY, dirX, dirZ, maxDrop)?.let { heights.add(it) }
        findCenterGroundHeight(toX, toZ, belowY, maxDrop)?.let { heights.add(it) }
        return heights.filter {
            it > standingY + 0.01f &&
                it <= standingY + LivingEntity.STEP_HEIGHT + LivingEntity.STEP_TOLERANCE
        }.minOrNull()
    }

    /** 可自动走下的最近低台（<3 格），取满足条件的最高高度 */
    fun findStepDownTarget(
        fromX: Float,
        fromZ: Float,
        toX: Float,
        toZ: Float,
        standingY: Float,
        belowY: Float,
        dirX: Float,
        dirZ: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? {
        val (maxH, minH) = findGroundAlongMove(fromX, fromZ, toX, toZ, belowY, maxDrop, dirX, dirZ)
        val heights = mutableListOf(maxH, minH)
        findMinGroundAhead(fromX, fromZ, belowY, dirX, dirZ, maxDrop)?.let { heights.add(it) }
        findCenterGroundHeight(toX, toZ, belowY, maxDrop)?.let { heights.add(it) }
        return heights.filter {
            it < standingY - 0.01f && standingY - it < LivingEntity.CLIFF_DROP_THRESHOLD
        }.maxOrNull()
    }

    fun findCenterGroundHeight(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? = findGroundBelowOrNull(worldX, worldZ, belowY, maxDrop)

    fun findStandingHeight(worldX: Float, worldZ: Float, belowY: Float, feetY: Float): Float {
        val maxDrop = LivingEntity.STEP_DOWN_HEIGHT + 0.5f
        val heights = probeHeightsOrNull(worldX, worldZ, belowY, maxDrop)
        if (heights.isEmpty()) return feetY

        // 取不高于脚位、且在贴地容差内的最高探针 → 站在高台上不会被低探针拉下去
        val snap = LivingEntity.STANDING_SNAP_TOLERANCE
        val supporting = heights.filter { it <= feetY + snap }
        if (supporting.isNotEmpty()) return supporting.max()

        val center = heights[0]
        val min = heights.min()
        if (center - min >= LivingEntity.CLIFF_DROP_THRESHOLD) return center
        // 1~2 格台地边缘：用中心/最高有效探针，避免被低探针拉下导致卡坡
        return heights.max()
    }

    fun findSupportHeight(worldX: Float, worldZ: Float, belowY: Float): Float =
        findStandingHeight(worldX, worldZ, belowY, belowY - PlayerEntity.HEIGHT)

    fun findWalkTargetHeight(worldX: Float, worldZ: Float, belowY: Float): Float {
        val heights = probeHeightsOrNull(
            worldX,
            worldZ,
            belowY,
            maxDrop = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
        )
        return heights.minOrNull()
            ?: findGroundBelowOrNull(worldX, worldZ, belowY, LivingEntity.STEP_DOWN_HEIGHT + 0.5f)
            ?: (belowY - PlayerEntity.HEIGHT)
    }

    fun findLandingHeight(worldX: Float, worldZ: Float, belowY: Float, feetY: Float): Float {
        val natural = findGroundBelowOrNull(
            worldX, worldZ, feetY + PlayerEntity.HEIGHT,
            maxDrop = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
        )
        val standing = findStandingHeight(worldX, worldZ, belowY, feetY)
        if (natural == null) return standing
        return minOf(standing, natural)
    }

    fun isNearLedge(worldX: Float, worldZ: Float, feetY: Float): Boolean {
        val belowY = feetY + PlayerEntity.HEIGHT
        val maxDrop = LivingEntity.STEP_DOWN_HEIGHT + 0.5f
        val heights = probeHeightsOrNull(worldX, worldZ, belowY, maxDrop)
        if (heights.size < 2) return false
        val center = heights[0]
        val min = heights.min()
        return center - min > 0.08f
    }

    fun cliffDropAt(worldX: Float, worldZ: Float, feetY: Float): Float {
        val belowY = feetY + PlayerEntity.HEIGHT
        val maxDrop = LivingEntity.CLIFF_DROP_THRESHOLD + 2f
        val heights = probeHeightsOrNull(worldX, worldZ, belowY, maxDrop)
        if (heights.isEmpty()) return 0f
        val center = heights[0]
        val min = heights.min()
        return center - min
    }

    private fun probeHeightsOrNull(
        worldX: Float,
        worldZ: Float,
        belowY: Float,
        maxDrop: Float,
    ): List<Float> =
        footProbes.mapNotNull { (ox, oz) ->
            findGroundBelowOrNull(worldX + ox, worldZ + oz, belowY, maxDrop)
        }

    fun findAabbCollision(
        px: Float,
        feetY: Float,
        pz: Float,
        halfWidth: Float = LivingEntity.HORIZONTAL_HALF_WIDTH,
        height: Float = PlayerEntity.HEIGHT,
        bodyInset: Float = LivingEntity.BODY_INSET,
        groundSnap: Float = LivingEntity.GROUND_SNAP,
        filter: CollisionFilter = CollisionFilter.DEFAULT,
    ): PlayerPhysicsDebug.CollisionInfo? {
        val playerBox = Aabb.fromEntityCenter(px, feetY, pz, halfWidth, height, bodyInset)

        val minBx = floor(playerBox.minX).toInt()
        val maxBx = floor(playerBox.maxX - 0.0001f).toInt()
        val minBz = floor(playerBox.minZ).toInt()
        val maxBz = floor(playerBox.maxZ - 0.0001f).toInt()
        val minBy = floor(playerBox.minY).toInt().coerceAtLeast(0)
        val maxBy = floor(playerBox.maxY - 0.0001f).toInt().coerceAtMost(Chunk.HEIGHT - 1)

        for (bx in minBx..maxBx) {
            for (bz in minBz..maxBz) {
                for (by in minBy..maxBy) {
                    if (!blocksMovementAt(bx, by, bz, filter)) continue

                    val blockBox = Aabb.fullBlock().atWorldOffset(bx, by, bz)
                    if (!playerBox.intersects(blockBox)) continue

                    if (filter.ignoreGroundBlock &&
                        isStandingOnBlock(feetY, bx, by, bz, px, pz, halfWidth, groundSnap)
                    ) {
                        continue
                    }
                    if (filter.ignoreGroundOnly &&
                        !isStandingOnBlock(feetY, bx, by, bz, px, pz, halfWidth, groundSnap)
                    ) {
                        continue
                    }
                    if (filter.ignoreLedgeBelowY != null &&
                        shouldIgnoreLedgeBlock(
                            bx = bx,
                            by = by,
                            bz = bz,
                            px = px,
                            pz = pz,
                            ledgeFeetY = filter.ignoreLedgeBelowY,
                            moveDirX = filter.moveDirX,
                            moveDirZ = filter.moveDirZ,
                            halfWidth = halfWidth,
                            ignoreFully = filter.ignoreLedgeFacesFully,
                        )
                    ) {
                        continue
                    }
                    if (filter.ignoreBlocksBelowFeetY != null &&
                        by + 1f < filter.ignoreBlocksBelowFeetY + 0.02f
                    ) {
                        continue
                    }

                    return PlayerPhysicsDebug.CollisionInfo(
                        blockX = bx,
                        blockY = by,
                        blockZ = bz,
                        blockType = world.getBlock(bx, by, bz),
                        groundY = findWalkTargetHeight(px, pz, feetY + height),
                        feetY = feetY,
                        minBodyY = minBy,
                        maxBodyY = maxBy,
                    )
                }
            }
        }
        return null
    }

    /**
     * 顶头/穿入方块：取最低的相关天花板。
     * 跳过 entirely 在脚下的方块；不跳过「正在上穿」的方块。
     */
    fun findLowestCeilingBlock(
        px: Float,
        feetY: Float,
        pz: Float,
        halfWidth: Float = LivingEntity.HORIZONTAL_HALF_WIDTH,
        height: Float = PlayerEntity.HEIGHT,
        bodyInset: Float = LivingEntity.BODY_INSET,
        filter: CollisionFilter = CollisionFilter.DEFAULT,
    ): PlayerPhysicsDebug.CollisionInfo? {
        val playerBox = Aabb.fromEntityCenter(px, feetY, pz, halfWidth, height, bodyInset)
        val headY = feetY + height
        val minBx = floor(playerBox.minX).toInt()
        val maxBx = floor(playerBox.maxX - 0.0001f).toInt()
        val minBz = floor(playerBox.minZ).toInt()
        val maxBz = floor(playerBox.maxZ - 0.0001f).toInt()
        val minBy = floor(playerBox.minY).toInt().coerceAtLeast(0)
        val maxBy = floor(playerBox.maxY - 0.0001f).toInt().coerceAtMost(Chunk.HEIGHT - 1)

        var best: PlayerPhysicsDebug.CollisionInfo? = null
        var bestBottom = Float.MAX_VALUE

        for (bx in minBx..maxBx) {
            for (bz in minBz..maxBz) {
                for (by in minBy..maxBy) {
                    if (!blocksMovementAt(bx, by, bz, filter)) continue
                    val blockBox = Aabb.fullBlock().atWorldOffset(bx, by, bz)
                    if (!playerBox.intersects(blockBox)) continue

                    val blockBottom = by.toFloat()
                    val blockTop = by + 1f
                    if (blockTop <= feetY + 0.05f) continue
                    if (blockBottom >= headY + 0.05f) continue
                    // 邻块台沿（顶面 ≤ 脚+1 格）不是天花板，避免下台阶误判
                    if (blockTop <= feetY + LivingEntity.STEP_HEIGHT + 0.25f) continue
                    // 仅方块底面进入头部区域才算顶头
                    if (blockBottom < headY - 0.35f) continue

                    if (blockBottom < bestBottom) {
                        bestBottom = blockBottom
                        best = PlayerPhysicsDebug.CollisionInfo(
                            blockX = bx,
                            blockY = by,
                            blockZ = bz,
                            blockType = world.getBlock(bx, by, bz),
                            groundY = findWalkTargetHeight(px, pz, feetY + height),
                            feetY = feetY,
                            minBodyY = minBy,
                            maxBodyY = maxBy,
                        )
                    }
                }
            }
        }
        return best
    }

    /** 跳跃上升时不可作为落点的方块（树叶/原木） */
    fun isNonNaturalStand(type: BlockType): Boolean =
        type == BlockType.LEAVES || type == BlockType.LOG

    fun naturalGroundBelow(
        worldX: Float,
        worldZ: Float,
        feetY: Float,
        maxDrop: Float = LivingEntity.STEP_DOWN_HEIGHT + 0.5f,
    ): Float? {
        val bx = floor(worldX).toInt()
        val bz = floor(worldZ).toInt()
        val startY = floor(feetY + PlayerEntity.HEIGHT).toInt().coerceIn(0, Chunk.HEIGHT - 1)
        val minY = kotlin.math.floor(startY - maxDrop).toInt().coerceAtLeast(0)
        for (y in startY downTo minY) {
            val type = world.getBlock(bx, y, bz)
            if (BlockRegistry.supportsStanding(type) && !isNonNaturalStand(type)) {
                return y + 1f
            }
        }
        return null
    }

    private fun isStandingOnBlock(
        feetY: Float,
        bx: Int,
        by: Int,
        bz: Int,
        px: Float,
        pz: Float,
        halfWidth: Float,
        groundSnap: Float,
    ): Boolean {
        val topY = by + 1f
        if (feetY < topY - groundSnap - 0.05f || feetY > topY + 0.25f) return false
        if (px >= bx && px < bx + 1 && pz >= bz && pz < bz + 1) return true
        return px + halfWidth > bx && px - halfWidth < bx + 1 &&
            pz + halfWidth > bz && pz - halfWidth < bz + 1
    }

    private fun shouldIgnoreLedgeBlock(
        bx: Int,
        by: Int,
        bz: Int,
        px: Float,
        pz: Float,
        ledgeFeetY: Float,
        moveDirX: Float,
        moveDirZ: Float,
        halfWidth: Float,
        ignoreFully: Boolean,
    ): Boolean {
        if (by + 1f > ledgeFeetY + 0.05f) return false
        if (ignoreFully) return true
        if (moveDirX == 0f && moveDirZ == 0f) {
            return by + 1f <= ledgeFeetY + 0.05f
        }
        val aheadX = px + sign(moveDirX) * (halfWidth + 0.08f)
        val aheadZ = pz + sign(moveDirZ) * (halfWidth + 0.08f)
        val frontBx = floor(aheadX).toInt()
        val frontBz = floor(aheadZ).toInt()
        return bx != frontBx || bz != frontBz
    }

    companion object {
        private const val HALF_FOOT = 0.22f
        private const val SUPPORT_MAX_GAP = 0.25f
        private const val SUPPORT_MAX_DROP = 0.6f
    }
}
