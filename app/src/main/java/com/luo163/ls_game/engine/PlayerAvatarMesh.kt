package com.luo163.ls_game.engine

import com.luo163.ls_game.model.PlayerGender

object PlayerAvatarMesh {

    data class AvatarColors(
        val skin: Rgb,
        val shirt: Rgb,
        val pants: Rgb,
        val hair: Rgb,
    )

    fun colorsFor(gender: PlayerGender): AvatarColors {
        return when (gender) {
            PlayerGender.MALE -> AvatarColors(
                skin = Rgb(0.86f, 0.67f, 0.49f),
                shirt = Rgb(0.18f, 0.38f, 0.72f),
                pants = Rgb(0.22f, 0.24f, 0.35f),
                hair = Rgb(0.15f, 0.10f, 0.08f),
            )
            PlayerGender.FEMALE -> AvatarColors(
                skin = Rgb(0.92f, 0.74f, 0.62f),
                shirt = Rgb(0.72f, 0.22f, 0.38f),
                pants = Rgb(0.28f, 0.18f, 0.30f),
                hair = Rgb(0.35f, 0.18f, 0.10f),
            )
        }
    }

    fun build(gender: PlayerGender): FloatArray {
        val colors = colorsFor(gender)
        val parts = ArrayList<Float>(512)

        fun addPart(
            ox: Float, oy: Float, oz: Float,
            w: Float, h: Float, d: Float,
            color: Rgb,
        ) {
            parts.addAll(MeshBuilder.buildBox(ox - w / 2f, oy, oz - d / 2f, w, h, d, color).toList())
        }

        // 头（与身体略微重叠，避免缝隙）
        addPart(0f, 1.42f, 0f, 0.45f, 0.45f, 0.45f, colors.skin)
        addPart(0f, 1.70f, 0f, 0.48f, 0.18f, 0.48f, colors.hair)
        addPart(0f, 0.82f, 0f, 0.55f, 0.68f, 0.30f, colors.shirt)
        addPart(-0.38f, 0.85f, 0f, 0.18f, 0.55f, 0.18f, colors.skin)
        addPart(0.38f, 0.85f, 0f, 0.18f, 0.55f, 0.18f, colors.skin)
        addPart(-0.14f, 0.0f, 0f, 0.22f, 0.78f, 0.22f, colors.pants)
        addPart(0.14f, 0.0f, 0f, 0.22f, 0.78f, 0.22f, colors.pants)

        return parts.toFloatArray()
    }
}
