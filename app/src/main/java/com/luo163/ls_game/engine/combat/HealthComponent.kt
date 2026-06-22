package com.luo163.ls_game.engine.combat

data class HealthState(
    val current: Int,
    val max: Int,
) {
    val ratio: Float get() = if (max <= 0) 0f else current.toFloat() / max
    val isDead: Boolean get() = current <= 0
    val isCritical: Boolean get() = ratio <= HealthConfig.CRITICAL_HEALTH_RATIO
}

class HealthComponent(
    val max: Int = HealthConfig.MAX_HEALTH,
) {
    var current: Int = max
        private set

    var invulnerableTimerSec: Float = 0f
        private set

    var secondsSinceLastDamage: Float = HealthConfig.COMBAT_COOLDOWN_SEC
        private set

    var naturalRegenTimerSec: Float = 0f
        private set

    val isInvulnerable: Boolean get() = invulnerableTimerSec > 0f

    fun state(): HealthState = HealthState(current = current, max = max)

    fun applyDamage(event: DamageEvent, armor: Int = 0): DamageResult {
        if (isInvulnerable || current <= 0) {
            return DamageResult(requested = event.amount, applied = 0, blocked = true)
        }
        val final = DamageCalculator.compute(event, armor)
        if (final <= 0) {
            return DamageResult(requested = event.amount, applied = 0)
        }
        current = (current - final).coerceAtLeast(0)
        secondsSinceLastDamage = 0f
        naturalRegenTimerSec = 0f
        invulnerableTimerSec = HealthConfig.INVULNERABLE_AFTER_DAMAGE_SEC
        return DamageResult(requested = event.amount, applied = final)
    }

    fun applyHeal(event: HealEvent): HealResult {
        if (current <= 0) return HealResult(requested = event.amount, applied = 0)
        val final = HealCalculator.compute(event)
        if (final <= 0) return HealResult(requested = event.amount, applied = 0)
        val before = current
        current = (current + final).coerceAtMost(max)
        return HealResult(requested = event.amount, applied = current - before)
    }

    /** 每帧更新：无敌计时、自然回复 */
    fun tick(deltaSec: Float): Int {
        if (invulnerableTimerSec > 0f) {
            invulnerableTimerSec = (invulnerableTimerSec - deltaSec).coerceAtLeast(0f)
        }
        if (current <= 0 || current >= max) return 0

        secondsSinceLastDamage += deltaSec
        if (secondsSinceLastDamage < HealthConfig.COMBAT_COOLDOWN_SEC) return 0

        naturalRegenTimerSec += deltaSec
        if (naturalRegenTimerSec < HealthConfig.NATURAL_REGEN_INTERVAL_SEC) return 0

        naturalRegenTimerSec = 0f
        return applyHeal(
            HealEvent(HealthConfig.NATURAL_REGEN_AMOUNT, HealType.NATURAL),
        ).applied
    }

    fun reset(fullHeal: Boolean = true) {
        if (fullHeal) current = max
        invulnerableTimerSec = HealthConfig.INVULNERABLE_AFTER_SPAWN_SEC
        secondsSinceLastDamage = HealthConfig.COMBAT_COOLDOWN_SEC
        naturalRegenTimerSec = 0f
    }
}
