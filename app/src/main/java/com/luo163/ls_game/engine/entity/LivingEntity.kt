package com.luo163.ls_game.engine.entity

import com.luo163.ls_game.engine.combat.DamageCalculator
import com.luo163.ls_game.engine.combat.HealthComponent
import com.luo163.ls_game.engine.combat.HealthConfig

abstract class LivingEntity : Entity() {
    var velocityY: Float = 0f
    var onGround: Boolean = true

    companion object {
        const val BODY_INSET = 0.02f
        const val GRAVITY = 32f
        const val TERMINAL_VELOCITY = 55f
        /** MC 式行走速度（≈4.32 格/秒） */
        const val WALK_SPEED = 4.2f
        /** 可自动走上的最大台阶高度（≤1 格） */
        const val STEP_HEIGHT = 1.0f
        /** 台阶高度容差（浮点/探针误差） */
        const val STEP_TOLERANCE = 0.25f
        /** 可步走下坡的最大落差（< 3 格算下坡，≥ 3 格算坠落） */
        const val STEP_DOWN_HEIGHT = 3.0f
        /** 跳跃可登上的最大高度（>1 格需跳，>3 格不可跳上） */
        const val JUMP_UP_MAX_HEIGHT = 3.0f
        /** 落差 ≥ 此值时脱离走下坡，进入坠落 */
        const val CLIFF_DROP_THRESHOLD = 3.0f
        const val GROUND_SNAP = 0.08f
        /** findStandingHeight 贴地探针容差（GROUND_SNAP + 0.08） */
        const val STANDING_SNAP_TOLERANCE = GROUND_SNAP + 0.08f
        /** 水平移动碰撞略窄，减少贴边误挡（规则 §3.4） */
        const val HORIZONTAL_HALF_WIDTH = 0.24f
        /** 台阶移动时忽略不高于「脚位 + 此值」的立面（= STEP_HEIGHT + 1.0 = 2.0） */
        const val LEDGE_IGNORE_OFFSET = STEP_HEIGHT + 1.0f

        /** 台阶/贴边时忽略不高于此 Y 的立面（规则：脚位 + 2.0） */
        fun stepLedgeIgnoreY(feetY: Float): Float = feetY + LEDGE_IGNORE_OFFSET

        /** 世界边界 margin（HALF_WIDTH + 1.5 = 1.8） */
        fun worldBorderMargin(halfWidth: Float): Float = halfWidth + 1.5f

        val MAX_HEALTH: Int get() = HealthConfig.MAX_HEALTH

        /** 使跳跃最高点约可达 JUMP_UP_MAX_HEIGHT 格 */
        val JUMP_VELOCITY: Float
            get() = kotlin.math.sqrt(2f * GRAVITY * JUMP_UP_MAX_HEIGHT)
    }
}

class PlayerEntity : LivingEntity() {
    override val halfWidth: Float = HALF_WIDTH
    override val height: Float = HEIGHT
    override val collisionLayer: CollisionLayer = CollisionLayer.PLAYER

    val health = HealthComponent(HealthConfig.MAX_HEALTH)

    val healthPoints: Int get() = health.current
    val maxHealth: Int get() = health.max

    fun applyFallDamage(fallHeightBlocks: Float): Int {
        val event = DamageCalculator.fallDamageEvent(fallHeightBlocks) ?: return 0
        return health.applyDamage(event).applied
    }

    fun isDead(): Boolean = health.state().isDead

    companion object {
        const val HALF_WIDTH = 0.30f
        const val HEIGHT = 1.75f
        const val EYE_HEIGHT = 1.55f
    }
}
