package com.luo163.ls_game.engine.core

data class RenderProfile(
    /** 是否生成 mesh 面 */
    val hasMesh: Boolean,
    /** 不透明：邻接同类型 opaque 时隐藏共享面 */
    val opaque: Boolean,
    /** 树叶类：仅邻接 opaque 时隐藏面 */
    val foliage: Boolean = false,
    /** 十字面植物（矮草、花） */
    val plant: Boolean = false,
    val castsShadow: Boolean = true,
) {
    companion object {
        val NONE = RenderProfile(hasMesh = false, opaque = false, castsShadow = false)
        val SOLID = RenderProfile(hasMesh = true, opaque = true)
        val FOLIAGE = RenderProfile(hasMesh = true, opaque = false, foliage = true, castsShadow = false)
        val PLANT = RenderProfile(hasMesh = true, opaque = false, foliage = true, plant = true, castsShadow = false)
    }
}
