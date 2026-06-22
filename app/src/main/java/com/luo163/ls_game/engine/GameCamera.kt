package com.luo163.ls_game.engine

import com.luo163.ls_game.engine.combat.HealthConfig
import kotlin.math.cos
import kotlin.math.sin

class GameCamera {
    var yaw = 0f
    var pitch = 0f

    /** 眼睛世界坐标（第一人称） */
    var targetX = 0f
    var targetY = 0f
    var targetZ = 0f

    fun eyePosition(): FloatArray = floatArrayOf(targetX, targetY, targetZ)

    /** 视线焦点 = 眼睛 + 朝向向量 */
    fun lookAtPoint(): FloatArray {
        val dir = viewDirection()
        return floatArrayOf(
            targetX + dir[0],
            targetY + dir[1],
            targetZ + dir[2],
        )
    }

    /** 含俯仰的完整视线方向（单位向量） */
    fun viewDirection(): FloatArray {
        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        val pitchRad = Math.toRadians(pitch.toDouble()).toFloat()
        val cosPitch = cos(pitchRad)
        return floatArrayOf(
            sin(yawRad) * cosPitch,
            sin(pitchRad),
            cos(yawRad) * cosPitch,
        )
    }

    /** 移动用的水平前向（不受 pitch 影响） */
    fun forward(): FloatArray {
        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        return floatArrayOf(sin(yawRad), 0f, cos(yawRad))
    }

    fun right(): FloatArray {
        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        return floatArrayOf(cos(yawRad), 0f, -sin(yawRad))
    }

    fun addLookDelta(deltaX: Float, deltaY: Float) {
        yaw = normalizeYaw(yaw - deltaX * LOOK_SENSITIVITY)
        pitch = (pitch - deltaY * LOOK_SENSITIVITY).coerceIn(MIN_PITCH, MAX_PITCH)
    }

    fun rotateYaw(degrees: Float) {
        yaw = normalizeYaw(yaw + degrees)
    }

    private fun normalizeYaw(value: Float): Float {
        var result = value % 360f
        if (result < 0f) result += 360f
        return result
    }

    companion object {
        private const val LOOK_SENSITIVITY = 0.18f
        private const val MIN_PITCH = -85f
        private const val MAX_PITCH = 85f
    }
}

class GameInput {
    @Volatile var moveForward = 0f
        private set
    @Volatile var moveRight = 0f
        private set
    @Volatile var lookDeltaX = 0f
    @Volatile var lookDeltaY = 0f
    @Volatile var rotateLeft = false
    @Volatile var rotateRight = false

    @Volatile private var jumpPending = false

    /** 游戏内 24 小时制时间，由渲染线程更新 */
    @Volatile var gameTimeText: String = "07:00"
        private set

    @Volatile var isNight: Boolean = false
        private set

    fun publishPlayerState(
        health: Int,
        maxHealth: Int,
        damageFlashAlpha: Float = 0f,
        healthDelta: Int = 0,
        invulnerable: Boolean = false,
    ) {
        playerHealth = health
        playerMaxHealth = maxHealth
        this.damageFlashAlpha = damageFlashAlpha
        this.healthDelta = healthDelta
        this.isInvulnerable = invulnerable
    }

    @Volatile var playerHealth: Int = HealthConfig.MAX_HEALTH
        private set

    @Volatile var playerMaxHealth: Int = HealthConfig.MAX_HEALTH
        private set

    /** 受伤闪屏强度 0~1 */
    @Volatile var damageFlashAlpha: Float = 0f
        private set

    /** 本帧血量变化（负=受伤，正=回血） */
    @Volatile var healthDelta: Int = 0
        private set

    @Volatile var isInvulnerable: Boolean = false
        private set

    fun publishWorldTime(clock: String, night: Boolean) {
        gameTimeText = clock
        isNight = night
    }

    fun setMove(forward: Float, right: Float) {
        val wasActive = moveForward != 0f || moveRight != 0f
        moveForward = forward
        moveRight = right
        val active = forward != 0f || right != 0f
        when {
            active && !wasActive ->
                PlayerPhysicsDebug.logForce("UI 开始移动 forward=${fmt(forward)} right=${fmt(right)}")
            !active && wasActive ->
                PlayerPhysicsDebug.logForce("UI 停止移动")
            active ->
                PlayerPhysicsDebug.logThrottled("UI 移动中 forward=${fmt(forward)} right=${fmt(right)}")
        }
    }

    fun addLookDelta(deltaX: Float, deltaY: Float) {
        if (deltaX == 0f && deltaY == 0f) return
        lookDeltaX += deltaX
        lookDeltaY += deltaY
    }

    fun requestJump() {
        jumpPending = true
        PlayerPhysicsDebug.logForce("UI 请求跳跃")
    }

    fun consumeJump(): Boolean {
        if (!jumpPending) return false
        jumpPending = false
        return true
    }

    fun consumeLookDelta(): Pair<Float, Float> {
        val x = lookDeltaX
        val y = lookDeltaY
        lookDeltaX = 0f
        lookDeltaY = 0f
        return x to y
    }

    private fun fmt(v: Float): String = String.format("%.2f", v)
}
