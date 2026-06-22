package com.luo163.ls_game.engine.spatial

import com.luo163.ls_game.engine.entity.CollisionLayer
import com.luo163.ls_game.engine.entity.Entity

data class CollisionFilter(
    val ignoreGroundBlock: Boolean = false,
    val ignoreGroundOnly: Boolean = false,
    /** 下坡/走出台阶时，忽略顶面不高于此高度的侧面方块（台沿立面） */
    val ignoreLedgeBelowY: Float? = null,
    /** 下坡时忽略所有不高于台沿的立面（含正前方台沿） */
    val ignoreLedgeFacesFully: Boolean = false,
    /** 台阶移动：忽略顶面低于此脚位的方块（侧面台沿），脚面所在方块仍由 ignoreGroundBlock 处理 */
    val ignoreBlocksBelowFeetY: Float? = null,
    /** 移动方向，用于区分正面墙与侧面台沿 */
    val moveDirX: Float = 0f,
    val moveDirZ: Float = 0f,
    val layer: CollisionLayer = CollisionLayer.PLAYER,
    val entity: Entity? = null,
) {
    companion object {
        val DEFAULT = CollisionFilter()
    }
}
