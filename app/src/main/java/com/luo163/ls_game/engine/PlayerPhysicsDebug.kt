package com.luo163.ls_game.engine

import android.util.Log
import com.luo163.ls_game.engine.BlockType

/**
 * 玩家物理调试日志（Logcat 过滤 tag: PlayerPhysics）
 */
object PlayerPhysicsDebug {
    private const val TAG = "PlayerPhysics"
    @JvmField
    var enabled = true

    @Volatile
    private var cooldownSec = 0f

    fun tick(deltaSeconds: Float) {
        cooldownSec = (cooldownSec - deltaSeconds).coerceAtLeast(0f)
    }

    fun logForce(message: String) {
        if (!enabled) return
        Log.i(TAG, message)
    }

    fun logThrottled(message: String) {
        if (!enabled || cooldownSec > 0f) return
        cooldownSec = 0.4f
        Log.i(TAG, message)
    }

    data class CollisionInfo(
        val blockX: Int,
        val blockY: Int,
        val blockZ: Int,
        val blockType: BlockType,
        val groundY: Float,
        val feetY: Float,
        val minBodyY: Int,
        val maxBodyY: Int,
    )

    fun formatCollision(info: CollisionInfo): String =
        "碰撞方块=(${info.blockX},${info.blockY},${info.blockZ}) type=${info.blockType.name} " +
            "groundY=${fmt(info.groundY)} feetY=${fmt(info.feetY)} bodyY=[${info.minBodyY},${info.maxBodyY}]"

    private fun fmt(v: Float): String = String.format("%.2f", v)
}
