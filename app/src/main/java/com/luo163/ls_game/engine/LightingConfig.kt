package com.luo163.ls_game.engine

/**
 * 天气与光照参数（与 [DayNightCycle] 配合）。
 * 数值说明见 docs/天气与阴影方案.md
 */
object LightingConfig {
    /** 阴影区最低亮度（1=无阴影；0.65≈阴影仅暗 35%） */
    const val DAY_SHADOW_MIN_LIGHT = 0.68f
    const val TWILIGHT_SHADOW_MIN_LIGHT = 0.52f
    const val NIGHT_SHADOW_MIN_LIGHT = 0.28f

    /** 环境光：基底 + 日光强度 * 系数 */
    const val AMBIENT_BASE = 0.20f
    const val AMBIENT_SUN_SCALE = 0.38f
    const val AMBIENT_NIGHT_BASE = 0.06f
    const val AMBIENT_NIGHT_MOON_SCALE = 0.14f

    /** 漫反射强度乘子 */
    const val DIFFUSE_SCALE = 0.92f

    /** 阴影贴图深度偏移，减轻彼得潘效应 */
    const val SHADOW_BIAS = 0.0025f
}
