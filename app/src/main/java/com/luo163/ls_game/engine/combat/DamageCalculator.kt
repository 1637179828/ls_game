package com.luo163.ls_game.engine.combat

import kotlin.math.sqrt

object DamageCalculator {

    fun compute(event: DamageEvent, armor: Int = 0): Int = when (event.type) {
        DamageType.FALL -> event.amount
        else -> (event.amount - armor).coerceAtLeast(1)
    }

    /** 摔落高度（格）→ 伤害；≤3 格为 0 */
    fun fallDamage(fallHeightBlocks: Float): Int {
        if (fallHeightBlocks <= HealthConfig.FALL_DAMAGE_MIN_BLOCKS) return 0
        val excess = fallHeightBlocks - HealthConfig.FALL_DAMAGE_MIN_BLOCKS
        return (excess + sqrt(excess.toDouble()).toFloat() * 0.6f)
            .toInt()
            .coerceAtLeast(1)
    }

    fun fallDamageEvent(fallHeightBlocks: Float): DamageEvent? {
        val amount = fallDamage(fallHeightBlocks)
        if (amount <= 0) return null
        return DamageEvent(amount = amount, type = DamageType.FALL)
    }
}
