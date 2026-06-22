package com.luo163.ls_game.engine.combat

object HealthConfig {
    const val MAX_HEALTH = 20
    const val FALL_DAMAGE_MIN_BLOCKS = 3.0f

    /** 受伤后无敌时间（秒） */
    const val INVULNERABLE_AFTER_DAMAGE_SEC = 0.5f

    /** 重生后无敌时间（秒） */
    const val INVULNERABLE_AFTER_SPAWN_SEC = 2.0f

    /** 脱离战斗后可自然回复（秒） */
    const val COMBAT_COOLDOWN_SEC = 5.0f

    /** 自然回复间隔（秒） */
    const val NATURAL_REGEN_INTERVAL_SEC = 2.0f

    /** 每次自然回复量 */
    const val NATURAL_REGEN_AMOUNT = 1

    /** 低血量阈值比例 */
    const val CRITICAL_HEALTH_RATIO = 0.25f
}
