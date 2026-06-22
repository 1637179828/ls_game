package com.luo163.ls_game.engine

import com.luo163.ls_game.engine.entity.LivingEntity
import com.luo163.ls_game.engine.entity.PlayerEntity
import com.luo163.ls_game.engine.spatial.CollisionFilter
import kotlin.math.sqrt

class PlayerController(private val world: World) {
    private val player = PlayerEntity()

    var x: Float
        get() = player.x
        set(value) { player.x = value }
    var y: Float
        get() = player.y
        set(value) { player.y = value }
    var z: Float
        get() = player.z
        set(value) { player.z = value }

    var yaw = 0f

    private var velocityY
        get() = player.velocityY
        set(value) { player.velocityY = value }
    private var onGround
        get() = player.onGround
        set(value) { player.onGround = value }
    private var lastOnGround = true
    private var fallStartY = 0f
    /** 起跳时脚位，用于限制可吸附的落地高度 */
    private var jumpStartY = 0f

    val health: Int get() = player.healthPoints
    val maxHealth: Int get() = player.maxHealth

    private var damageFlashSec = 0f
    private var pendingHealthDelta = 0

    private val collision get() = world.collisionWorld

    fun spawn() {
        val point = world.findSpawnPoint()
        x = point.x
        z = point.z
        y = point.y
        velocityY = 0f
        onGround = true
        lastOnGround = true
        fallStartY = y
        jumpStartY = y
        player.health.reset()
        invulnerableTimerReset()
        yaw = 0f
        PlayerPhysicsDebug.logForce(
            "spawn pos=(${fmt(x)},${fmt(y)},${fmt(z)}) ground=${fmt(y)} onGround=true",
        )
    }

    fun update(input: GameInput, camera: GameCamera, deltaSeconds: Float) {
        PlayerPhysicsDebug.tick(deltaSeconds)

        val (lookX, lookY) = input.consumeLookDelta()
        camera.addLookDelta(lookX, lookY)

        val rotateSpeed = 120f * deltaSeconds
        if (input.rotateLeft) camera.rotateYaw(-rotateSpeed)
        if (input.rotateRight) camera.rotateYaw(rotateSpeed)

        val wantsJump = input.consumeJump()
        if (wantsJump) {
            if (onGround) {
                fallStartY = y
                jumpStartY = y
                velocityY = LivingEntity.JUMP_VELOCITY
                onGround = false
                PlayerPhysicsDebug.logForce("jump 起跳 velocityY=${LivingEntity.JUMP_VELOCITY}")
            } else {
                PlayerPhysicsDebug.logThrottled(
                    "jump 被拒绝: onGround=false pos=(${fmt(x)},${fmt(y)},${fmt(z)}) vy=${fmt(velocityY)}",
                )
            }
        }

        val hasMoveInput = input.moveForward != 0f || input.moveRight != 0f

        val canAutoStep = onGround || (
            velocityY <= 0.1f && collision.hasSupportBelow(x, z, y)
        )

        applyHorizontalMovement(input, camera, deltaSeconds, hasMoveInput, canAutoStep)
        applyVerticalPhysics(deltaSeconds, phase = "move")
        resolvePenetration()
        tickHealthSystem(deltaSeconds, input)

        if (onGround != lastOnGround) {
            PlayerPhysicsDebug.logForce(
                "onGround变化: $lastOnGround -> $onGround pos=(${fmt(x)},${fmt(y)},${fmt(z)})",
            )
            lastOnGround = onGround
        }

        camera.targetX = x
        camera.targetY = y + PlayerEntity.EYE_HEIGHT
        camera.targetZ = z
        yaw = camera.yaw
    }

    private fun applyHorizontalMovement(
        input: GameInput,
        camera: GameCamera,
        deltaSeconds: Float,
        hasMoveInput: Boolean,
        canAutoStep: Boolean,
    ) {
        val forward = camera.forward()
        val right = camera.right()

        var moveX = 0f
        var moveZ = 0f
        if (input.moveForward != 0f) {
            moveX += forward[0] * input.moveForward
            moveZ += forward[2] * input.moveForward
        }
        if (input.moveRight != 0f) {
            moveX += right[0] * input.moveRight
            moveZ += right[2] * input.moveRight
        }

        val length = sqrt(moveX * moveX + moveZ * moveZ)
        if (length > 0.01f) {
            moveX /= length
            moveZ /= length
            yaw = Math.toDegrees(kotlin.math.atan2(moveZ.toDouble(), moveX.toDouble())).toFloat() - 90f
        }

        if (!hasMoveInput) return

        PlayerPhysicsDebug.logThrottled(
            "GL 收到移动 input=(${fmt(input.moveForward)},${fmt(input.moveRight)}) " +
                "pos=(${fmt(x)},${fmt(y)},${fmt(z)}) onGround=$onGround " +
                "ground=${fmt(collision.findSupportHeight(x, z, y + PlayerEntity.HEIGHT))}",
        )

        val deltaX = moveX * LivingEntity.WALK_SPEED * deltaSeconds
        val deltaZ = moveZ * LivingEntity.WALK_SPEED * deltaSeconds

        val bounds = world.worldBounds()
        val margin = LivingEntity.worldBorderMargin(PlayerEntity.HALF_WIDTH)
        val rawNewX = x + deltaX
        val rawNewZ = z + deltaZ
        val newX = rawNewX.coerceIn(bounds.minX + margin, bounds.maxX - margin)
        val newZ = rawNewZ.coerceIn(bounds.minZ + margin, bounds.maxZ - margin)

        if (hasMoveInput && (newX != rawNewX || newZ != rawNewZ)) {
            PlayerPhysicsDebug.logThrottled(
                "边界限制: raw=(${fmt(rawNewX)},${fmt(rawNewZ)}) -> clamp=(${fmt(newX)},${fmt(newZ)}) " +
                    "bounds=[${fmt(bounds.minX + margin)},${fmt(bounds.maxX - margin)}]",
            )
        }

        val prevX = x
        val prevZ = z

        val moved = tryMoveTo(newX, newZ, moveX, moveZ, hasMoveInput, canAutoStep)
        x = moved.first
        z = moved.second

        if (hasMoveInput && x == prevX && z == prevZ) {
            val slideX = tryMoveTo(newX, prevZ, moveX, 0f, false, canAutoStep)
            x = slideX.first
            z = slideX.second
            if (x == prevX && z == prevZ) {
                val slideZ = tryMoveTo(prevX, newZ, 0f, moveZ, false, canAutoStep)
                x = slideZ.first
                z = slideZ.second
            }
        }

        if (hasMoveInput && (x == prevX && z == prevZ)) {
            PlayerPhysicsDebug.logThrottled(
                "完全无法移动: pos=(${fmt(x)},${fmt(y)},${fmt(z)}) onGround=$onGround " +
                    "input=(${fmt(input.moveForward)},${fmt(input.moveRight)})",
            )
        }
    }

    private fun applyVerticalPhysics(deltaSeconds: Float, phase: String) {
        val belowY = y + PlayerEntity.HEIGHT

        if (!onGround) {
            velocityY = (velocityY - LivingEntity.GRAVITY * deltaSeconds)
                .coerceAtLeast(-LivingEntity.TERMINAL_VELOCITY)
            val nextY = y + velocityY * deltaSeconds
            val landingGround = collision.findLandingHeight(
                x, z, nextY + PlayerEntity.HEIGHT, nextY,
            )

            when {
                nextY <= landingGround + LivingEntity.GROUND_SNAP -> {
                    landOn(landingGround, phase)
                }
                velocityY > 0f -> {
                    val hit = collision.findLowestCeilingBlock(
                        x, y, z,
                        filter = CollisionFilter(entity = player),
                    )
                    if (hit != null) {
                        val blockBottom = hit.blockY.toFloat()
                        y = blockBottom - PlayerEntity.HEIGHT - 0.001f
                        velocityY = 0f
                        PlayerPhysicsDebug.logThrottled(
                            "[$phase] 顶头碰撞 ${PlayerPhysicsDebug.formatCollision(hit)}",
                        )
                    } else {
                        y = nextY
                    }
                }
                else -> {
                    y = nextY
                    val snapGround = collision.findLandingHeight(
                        x, z, nextY + PlayerEntity.HEIGHT, nextY,
                    )
                    if (nextY <= snapGround + LivingEntity.GROUND_SNAP) {
                        landOn(snapGround, phase)
                    }
                }
            }
        } else {
            if (!collision.hasSupportBelow(x, z, y)) {
                fallStartY = y
                onGround = false
                velocityY = 0f
                PlayerPhysicsDebug.logThrottled(
                    "[$phase] 走出悬崖 无支撑 pos=(${fmt(x)},${fmt(y)},${fmt(z)})",
                )
                return
            }

            val standingGround = collision.findStandingHeight(x, z, belowY, y)
            if (y < standingGround - LivingEntity.GROUND_SNAP) {
                y = standingGround
                velocityY = 0f
            } else {
                velocityY = 0f
            }
        }

        if (!onGround && kotlin.math.abs(velocityY) < 0.05f) {
            val snapGround = collision.findLandingHeight(x, z, y + PlayerEntity.HEIGHT, y)
            if (y >= snapGround - 0.05f && y - snapGround < 0.35f) {
                landOn(snapGround, phase)
            }
        }
    }

    private fun landOn(groundY: Float, phase: String) {
        if (!onGround) {
            if (groundY > jumpStartY + LivingEntity.JUMP_UP_MAX_HEIGHT + 0.05f) {
                return
            }
            val natural = collision.naturalGroundBelow(x, z, y)
            if (natural != null && groundY > natural + 0.15f && fallStartY <= jumpStartY + 0.2f) {
                return
            }
        }
        if (!onGround && fallStartY > 0f) {
            val fallHeight = fallStartY - groundY
            val damage = player.applyFallDamage(fallHeight)
            if (damage > 0) {
                notifyDamage(damage)
                PlayerPhysicsDebug.logForce(
                    "[$phase] 摔落 ${fmt(fallHeight)} 格 伤害 $damage 剩余HP=${player.healthPoints}",
                )
            }
        }
        y = groundY
        velocityY = 0f
        onGround = true
        fallStartY = 0f
        jumpStartY = y
        if (player.isDead()) {
            PlayerPhysicsDebug.logForce("生命值归零，重生")
            spawn()
        } else {
            PlayerPhysicsDebug.logForce("[$phase] 落地 y=${fmt(y)} ground=${fmt(groundY)}")
        }
    }

    /**
     * Minecraft 式步行：依次尝试当前高度、上 1 格、下台阶高度。
     */
    private fun tryMoveTo(
        targetX: Float,
        targetZ: Float,
        moveDirX: Float,
        moveDirZ: Float,
        logOnFail: Boolean,
        canAutoStep: Boolean,
    ): Pair<Float, Float> {
        if (targetX == x && targetZ == z) return x to z

        val fromX = x
        val fromZ = z
        val fromY = y
        val dirX = if (moveDirX != 0f) kotlin.math.sign(moveDirX) else kotlin.math.sign(targetX - fromX)
        val dirZ = if (moveDirZ != 0f) kotlin.math.sign(moveDirZ) else kotlin.math.sign(targetZ - fromZ)
        val probeBelowY = fromY + PlayerEntity.HEIGHT
        val probeMaxDrop = LivingEntity.STEP_DOWN_HEIGHT + 0.5f

        val stepUpFeet = if (canAutoStep) {
            collision.findStepUpTarget(
                fromX, fromZ, targetX, targetZ, fromY, probeBelowY, dirX, dirZ, probeMaxDrop,
            )
        } else {
            null
        }
        val stepDownFeet = if (canAutoStep) {
            collision.findStepDownTarget(
                fromX, fromZ, targetX, targetZ, fromY, probeBelowY, dirX, dirZ, probeMaxDrop,
            )
        } else {
            null
        }

        val feetOrder = buildFeetTryOrder(
            fromX, fromZ, fromY, probeBelowY, dirX, dirZ, probeMaxDrop,
            stepUpFeet, stepDownFeet, canAutoStep,
        )

        // 规则/悬崖方案：前方落差 ≥3 时优先在当前高度水平走出，不卡边
        if (canAutoStep && onGround && isFacingCliff(fromX, fromZ, fromY, probeBelowY, dirX, dirZ, probeMaxDrop)) {
            if (attemptHorizontalMove(targetX, targetZ, fromY, dirX, dirZ)) {
                return targetX to targetZ
            }
        }

        for (feetY in feetOrder) {
            if (feetY > fromY + LivingEntity.STEP_HEIGHT + LivingEntity.STEP_TOLERANCE) continue
            if (feetY < fromY - LivingEntity.STEP_DOWN_HEIGHT - 0.01f) continue
            if (attemptHorizontalMove(targetX, targetZ, feetY, dirX, dirZ)) {
                if (feetY != fromY) {
                    PlayerPhysicsDebug.logForce(
                        "台阶移动 y ${fmt(fromY)} -> ${fmt(feetY)} pos=(${fmt(targetX)},${fmt(targetZ)})",
                    )
                }
                return targetX to targetZ
            }
        }

        y = fromY
        if (logOnFail) {
            PlayerPhysicsDebug.logThrottled(
                "移动 blocked target=(${fmt(targetX)},${fmt(targetZ)}) from=(${fmt(fromX)},${fmt(fromY)},${fmt(fromZ)}) " +
                    "stepUp=$stepUpFeet stepDown=$stepDownFeet",
            )
        }
        return fromX to fromZ
    }

    private fun buildFeetTryOrder(
        fromX: Float,
        fromZ: Float,
        fromY: Float,
        probeBelowY: Float,
        dirX: Float,
        dirZ: Float,
        probeMaxDrop: Float,
        stepUpFeet: Float?,
        stepDownFeet: Float?,
        canAutoStep: Boolean,
    ): List<Float> {
        if (!canAutoStep) return listOf(fromY)

        val maxAhead = if (dirX != 0f || dirZ != 0f) {
            collision.findMaxGroundAhead(fromX, fromZ, probeBelowY, dirX, dirZ, probeMaxDrop)
        } else {
            null
        }

        val heights = linkedSetOf(fromY)
        stepUpFeet?.let { heights.add(it) }
        stepDownFeet?.let { heights.add(it) }
        if (maxAhead != null && maxAhead > fromY + 0.01f) {
            heights.add(maxAhead)
        }
        // 规则：仅当探测失败时才用 ±1 硬兜底；盲目 -1 会在上坡时误试低脚位导致 blocked
        if (stepUpFeet == null && stepDownFeet == null) {
            heights.add(fromY + LivingEntity.STEP_HEIGHT)
            heights.add(fromY - LivingEntity.STEP_HEIGHT)
        }

        val maxUp = fromY + LivingEntity.STEP_HEIGHT + LivingEntity.STEP_TOLERANCE + 0.05f
        val maxDown = fromY - LivingEntity.STEP_DOWN_HEIGHT - 0.05f

        return heights
            .filter { it in maxDown..maxUp }
            .sortedWith(
                compareBy(
                    { feet ->
                        when {
                            stepDownFeet != null && kotlin.math.abs(feet - stepDownFeet) < 0.01f -> 0
                            stepUpFeet != null && kotlin.math.abs(feet - stepUpFeet) < 0.01f -> 0
                            maxAhead != null && kotlin.math.abs(feet - maxAhead) < 0.01f && feet > fromY -> 0
                            kotlin.math.abs(feet - fromY) < 0.01f -> 1
                            else -> 2
                        }
                    },
                    { feet -> kotlin.math.abs(feet - fromY) },
                ),
            )
    }

    /** 前方地面比脚位低 ≥ CLIFF_DROP_THRESHOLD（规则 §3.4 悬崖） */
    private fun isFacingCliff(
        fromX: Float,
        fromZ: Float,
        feetY: Float,
        probeBelowY: Float,
        dirX: Float,
        dirZ: Float,
        probeMaxDrop: Float,
    ): Boolean {
        if (dirX == 0f && dirZ == 0f) return false
        val minAhead = collision.findMinGroundAhead(fromX, fromZ, probeBelowY, dirX, dirZ, probeMaxDrop)
            ?: return false
        return feetY - minAhead >= LivingEntity.CLIFF_DROP_THRESHOLD - 0.01f
    }

    /** 在指定脚位尝试水平移动到目标格 */
    private fun attemptHorizontalMove(
        targetX: Float,
        targetZ: Float,
        feetY: Float,
        dirX: Float,
        dirZ: Float,
    ): Boolean {
        val ledgeCutoff = LivingEntity.stepLedgeIgnoreY(feetY)

        if (collision.findAabbCollision(
                px = targetX,
                feetY = feetY,
                pz = targetZ,
                halfWidth = LivingEntity.HORIZONTAL_HALF_WIDTH,
                bodyInset = 0f,
                filter = CollisionFilter(
                    ignoreGroundBlock = true,
                    ignoreLedgeBelowY = ledgeCutoff,
                    ignoreLedgeFacesFully = true,
                    ignoreBlocksBelowFeetY = feetY,
                    moveDirX = dirX,
                    moveDirZ = dirZ,
                    entity = player,
                ),
            ) != null
        ) {
            return false
        }

        x = targetX
        z = targetZ
        y = feetY
        onGround = true
        velocityY = 0f
        return true
    }

    private fun resolvePenetration() {
        when {
            !onGround || velocityY > 0f -> resolveCeilingCollisions()
            else -> resolveGroundSink()
        }
    }

    /** 空中仅处理天花板，绝不传送到方块顶面 */
    private fun resolveCeilingCollisions() {
        repeat(6) {
            val hit = collision.findLowestCeilingBlock(
                x, y, z,
                filter = CollisionFilter(entity = player),
            ) ?: return
            val blockBottom = hit.blockY.toFloat()
            val headY = y + PlayerEntity.HEIGHT
            if (blockBottom < headY + 0.05f) {
                y = blockBottom - PlayerEntity.HEIGHT - 0.001f
                velocityY = kotlin.math.min(velocityY, 0f)
                PlayerPhysicsDebug.logThrottled(
                    "天花板碰撞 ${PlayerPhysicsDebug.formatCollision(hit)} -> y=${fmt(y)}",
                )
            } else {
                return
            }
        }
    }

    /** 地面仅修正轻微下陷，不吸附到侧面方块顶 */
    private fun resolveGroundSink() {
        val support = collision.findStandingHeight(x, z, y + PlayerEntity.HEIGHT, y)
        if (y < support - LivingEntity.GROUND_SNAP) {
            y = support
            velocityY = 0f
        }
    }

    private fun tickHealthSystem(deltaSeconds: Float, input: GameInput) {
        val regen = player.health.tick(deltaSeconds)
        if (regen > 0) notifyHeal(regen)

        if (damageFlashSec > 0f) {
            damageFlashSec = (damageFlashSec - deltaSeconds).coerceAtLeast(0f)
        }

        input.publishPlayerState(
            health = player.healthPoints,
            maxHealth = player.maxHealth,
            damageFlashAlpha = (damageFlashSec / DAMAGE_FLASH_DURATION_SEC).coerceIn(0f, 1f),
            healthDelta = pendingHealthDelta,
            invulnerable = player.health.isInvulnerable,
        )
        pendingHealthDelta = 0
    }

    private fun notifyDamage(amount: Int) {
        pendingHealthDelta = -amount
        damageFlashSec = DAMAGE_FLASH_DURATION_SEC
    }

    private fun notifyHeal(amount: Int) {
        pendingHealthDelta = amount
    }

    private fun invulnerableTimerReset() {
        damageFlashSec = 0f
        pendingHealthDelta = 0
    }

    companion object {
        const val HALF_WIDTH = PlayerEntity.HALF_WIDTH
        const val HEIGHT = PlayerEntity.HEIGHT
        const val EYE_HEIGHT = PlayerEntity.EYE_HEIGHT

        private const val DAMAGE_FLASH_DURATION_SEC = 0.25f

        private fun fmt(v: Float): String = String.format("%.2f", v)
    }
}
