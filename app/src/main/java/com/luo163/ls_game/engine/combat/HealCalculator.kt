package com.luo163.ls_game.engine.combat

object HealCalculator {

    fun compute(event: HealEvent): Int = event.amount.coerceAtLeast(0)
}
