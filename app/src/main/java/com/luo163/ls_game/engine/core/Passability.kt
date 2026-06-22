package com.luo163.ls_game.engine.core

enum class Passability {
    /** 完全不可穿过（石头、泥土） */
    IMPASSABLE,

    /** 可自由穿过（空气）；装饰植物见 PassablePlantBlockDefinition */
    PASSABLE,

    /** 可穿过但减速（预留：蛛网、高草） */
    SLOWING,

    /** 可穿过且不参与任何阻挡判定 */
    FREE,
    ;

    fun blocksMovement(): Boolean = this == IMPASSABLE
}

interface PassabilityProvider {
    fun passability(): Passability
}
