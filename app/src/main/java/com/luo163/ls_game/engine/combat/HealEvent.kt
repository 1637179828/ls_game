package com.luo163.ls_game.engine.combat

data class HealEvent(
    val amount: Int,
    val type: HealType,
)

data class HealResult(
    val requested: Int,
    val applied: Int,
)
