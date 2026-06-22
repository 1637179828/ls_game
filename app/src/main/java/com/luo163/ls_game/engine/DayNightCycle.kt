package com.luo163.ls_game.engine

import kotlin.math.cos
import kotlin.math.sin

/**
 * 昼夜循环：1 真实分钟 = 2.4 游戏小时，10 真实分钟 = 24 游戏小时。
 * timeOfDay 0~1 对应 00:00~24:00；0.25=06:00，0.5=12:00，0.75=18:00。
 */
class DayNightCycle {
    /** 0~1 一天进度，0.30 ≈ 07:12 早晨 */
    var timeOfDay = 0.30f

    /** 每秒推进的 timeOfDay 增量：1 / 600 */
    var speed = 1f / DAY_LENGTH_SECONDS

    private val sunDirection = FloatArray(3)
    private val moonDirection = FloatArray(3)
    private val skyZenith = FloatArray(3)
    private val skyHorizon = FloatArray(3)

    fun update(deltaSeconds: Float) {
        timeOfDay = (timeOfDay + deltaSeconds * speed) % 1f
        refresh()
    }

    fun sunDir(): FloatArray {
        refresh()
        return sunDirection
    }

    fun moonDir(): FloatArray {
        refresh()
        return moonDirection
    }

    fun zenithColor(): FloatArray = skyZenith

    fun horizonColor(): FloatArray = skyHorizon

    /** 阴影与地形光照用的主光源方向（太阳或月亮，取仰角更高者） */
    fun lightDir(): FloatArray {
        refresh()
        return if (sunDirection[1] >= moonDirection[1]) sunDirection else moonDirection
    }

    fun lightStrength(): Float {
        refresh()
        val sun = sunDirection[1].coerceAtLeast(0f)
        val moon = moonDirection[1].coerceAtLeast(0f)
        return (sun + moon * 0.38f).coerceIn(0.06f, 1f)
    }

    fun ambientLevel(): Float {
        refresh()
        val sun = sunDirection[1].coerceAtLeast(0f)
        val moon = moonDirection[1].coerceAtLeast(0f)
        return if (isNight()) {
            LightingConfig.AMBIENT_NIGHT_BASE + moon * LightingConfig.AMBIENT_NIGHT_MOON_SCALE
        } else {
            LightingConfig.AMBIENT_BASE + sun * LightingConfig.AMBIENT_SUN_SCALE
        }
    }

    /** 阴影区最低亮度：白天更亮、夜晚更深 */
    fun shadowMinLight(): Float {
        refresh()
        val sun = sunDirection[1]
        if (sun < 0.02f && moonDirection[1] > 0.02f) {
            return LightingConfig.NIGHT_SHADOW_MIN_LIGHT
        }
        val twilight = (1f - kotlin.math.abs(sun) / 0.22f).coerceIn(0f, 1f)
        return lerp(LightingConfig.DAY_SHADOW_MIN_LIGHT, LightingConfig.TWILIGHT_SHADOW_MIN_LIGHT, twilight)
    }

    fun isNight(): Boolean =
        sunDirection[1] < 0.02f && moonDirection[1] > 0.02f

    /** 24 小时制 "HH:mm" */
    fun formatClock(): String {
        val totalMinutes = (timeOfDay * 24f * 60f).toInt() % (24 * 60)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return "%02d:%02d".format(hours, minutes)
    }

    private fun refresh() {
        // 0.25→06:00 日出地平线；0.5→正午；0.75→18:00 日落
        val angle = (timeOfDay - 0.25f) * 2f * Math.PI.toFloat()
        sunDirection[0] = cos(angle)
        sunDirection[1] = sin(angle)
        sunDirection[2] = sin(angle * 0.45f) * 0.18f
        normalize(sunDirection)

        // 月亮与太阳相对，夜晚时月亮在地平线以上
        moonDirection[0] = -sunDirection[0]
        moonDirection[1] = -sunDirection[1]
        moonDirection[2] = -sunDirection[2]
        normalize(moonDirection)

        val sunHeight = sunDirection[1]
        val moonHeight = moonDirection[1]
        val nightBlend = smoothstep(0.08f, -0.12f, sunHeight)

        val dayZenith = floatArrayOf(
            lerp(0.35f, 0.42f, sunHeight.coerceIn(0f, 1f)),
            lerp(0.65f, 0.72f, sunHeight.coerceIn(0f, 1f)),
            lerp(0.95f, 1.0f, sunHeight.coerceIn(0f, 1f)),
        )
        val dayHorizon = floatArrayOf(
            lerp(0.55f, 0.72f, sunHeight.coerceIn(0f, 1f)),
            lerp(0.78f, 0.85f, sunHeight.coerceIn(0f, 1f)),
            lerp(0.92f, 0.98f, sunHeight.coerceIn(0f, 1f)),
        )
        val nightZenith = floatArrayOf(0.02f, 0.03f, 0.08f)
        val nightHorizon = floatArrayOf(0.04f, 0.05f, 0.12f)

        // 日出/日落暖色
        val twilight = (1f - kotlin.math.abs(sunHeight) / 0.18f).coerceIn(0f, 1f)
        dayHorizon[0] = lerp(dayHorizon[0], 0.95f, twilight * 0.55f)
        dayHorizon[1] = lerp(dayHorizon[1], 0.45f, twilight * 0.45f)
        dayHorizon[2] = lerp(dayHorizon[2], 0.20f, twilight * 0.35f)

        for (i in 0..2) {
            skyZenith[i] = lerp(dayZenith[i], nightZenith[i], nightBlend)
            skyHorizon[i] = lerp(dayHorizon[i], nightHorizon[i], nightBlend)
        }

        // 月夜略提亮地平线
        if (sunDirection[1] < 0.02f && moonDirection[1] > 0.02f) {
            val moonGlow = moonHeight.coerceIn(0f, 1f) * 0.15f
            skyHorizon[0] += moonGlow * 0.4f
            skyHorizon[1] += moonGlow * 0.45f
            skyHorizon[2] += moonGlow * 0.55f
        }
    }

    private fun normalize(v: FloatArray) {
        val len = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (len > 0.0001f) {
            v[0] /= len
            v[1] /= len
            v[2] /= len
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        /** 10 真实分钟 = 1 游戏日（24 小时） */
        const val DAY_LENGTH_SECONDS = 600f
    }
}
