package com.luo163.ls_game.engine.combat

data class DamageEvent(
    val amount: Int,
    val type: DamageType,
    val sourceId: String? = null,
)

data class DamageResult(
    val requested: Int,
    val applied: Int,
    val blocked: Boolean = false,
)
